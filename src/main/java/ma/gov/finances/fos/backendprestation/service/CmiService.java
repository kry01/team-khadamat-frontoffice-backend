package ma.gov.finances.fos.backendprestation.service;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import ma.gov.finances.fos.backendprestation.config.CmiConfig;
import ma.gov.finances.fos.backendprestation.dto.ReservationDTO;
import ma.gov.finances.fos.backendprestation.exception.CantProceedException;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.DossierEstivageEte;
import ma.gov.finances.fos.backendprestation.model.DossierEstivageHorsEte;
import ma.gov.finances.fos.backendprestation.model.ReservationHorsEte;
import ma.gov.finances.fos.backendprestation.model.Transaction;
import ma.gov.finances.fos.backendprestation.repository.TransactionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.RoundingMode;
import java.net.URI;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.io.StringReader;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

@Service
@Transactional
@Slf4j
public class CmiService {

    private final CmiConfig config;
    private final TransactionRepository transactionRepository;
    private final ReservationServiceImpl reservationService;
    private final ReservationHorsEteServiceImpl reservationHorsEteService;
    private final DossierEstivageHorsEteServiceImpl dossierEstivageHorsEteService;
    private final DossierEstivageEteServiceImpl dossierEstivageEteService;

    private final ConcurrentHashMap<String, String> pendingOidsByMatricule = new ConcurrentHashMap<>();

    private static final Pattern NOM_INTERDIT = Pattern.compile("[^a-zA-ZÀ-ÖØ-öø-ÿ\\s\\-_]");

    private String nettoyerNomPourCmi(String nom) {
        if (nom == null) return "Adherent";
        String propre = NOM_INTERDIT.matcher(nom).replaceAll("")   // supprime les caractères interdits
                .replaceAll("\\s+", " ")                           // espaces multiples → un seul
                .trim();
        if (propre.length() > 50) propre = propre.substring(0, 50).trim();
        return propre.isEmpty() ? "Adherent" : propre;
    }

    public CmiService(CmiConfig config, TransactionRepository transactionRepository, ReservationServiceImpl reservationService, ReservationHorsEteServiceImpl reservationHorsEteService, DossierEstivageHorsEteServiceImpl dossierEstivageHorsEteService, DossierEstivageEteServiceImpl dossierEstivageEteService) {
        this.config = config;
        this.transactionRepository = transactionRepository;
        this.reservationService = reservationService;
        this.reservationHorsEteService = reservationHorsEteService;

        this.dossierEstivageHorsEteService = dossierEstivageHorsEteService;
        this.dossierEstivageEteService = dossierEstivageEteService;
    }

    // ===== INITIER UN PAIEMENT =====
    public Map<String, String> preparerPaiement(Integer matriculeConnecte, String reservationId,
                                                String typeReservation) throws Exception {
        Long resId = Long.valueOf(reservationId);
        Double montantBrut;
        String email, nomPrenom, numeroDossier;

        if ("HORS_ETE".equals(typeReservation)) {
            ReservationHorsEte r = reservationHorsEteService.getReservationById(resId);
            DossierEstivageHorsEte d = dossierEstivageHorsEteService.getDossierEstivageHorsEteById(r.getDossierId());

            if (!matriculeConnecte.equals(d.getMatricule())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé");
            }
            if (r.getStatut() != ReservationHorsEte.StatutReservation.EN_COURS) {
                throw new CantProceedException("Cette réservation n'est plus payable.");
            }
            if (!Objects.equals(r.getMontantTotal(), d.getMontantTotal())) {
                throw new CantProceedException("Le montant du dossier est différent de celui de la réservation.");
            }
            montantBrut = r.getMontantTotal();
            email = d.getEmail();
            nomPrenom = d.getNomPrenom();
            numeroDossier = d.getNumeroDossier();
        } else {
            ReservationDTO r = reservationService.getReservationById(resId);
            // À ADAPTER : récupérer le matricule du propriétaire (réservation → dossier ETE)
            DossierEstivageEte d = dossierEstivageEteService.getDossierEstivageEteById(r.getDossierId());
            if (!matriculeConnecte.equals(d.getMatricule())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé");
            }
            if (!r.getStatut().equals("EN_COURS")) {
                throw new CantProceedException("Cette réservation n'est plus payable.");
            }
            montantBrut = r.getMontantTotal();
            email = d.getEmail();
            nomPrenom = d.getNomPrenom();
            numeroDossier = d.getNumeroDossier();
        }


        if (montantBrut == null) throw new CantProceedException("Montant de réservation invalide.");
        BigDecimal montant = BigDecimal.valueOf(montantBrut).setScale(2, RoundingMode.HALF_UP);
        if (montant.signum() <= 0) throw new CantProceedException("Montant invalide.");

        // Pas de double paiement sur la même réservation
        if (transactionRepository.existsByReservationIdAndTypeReservationAndStatut(
                reservationId, typeReservation, "payée")) {
            throw new CantProceedException("Cette réservation est déjà payée.");
        }

        String matricule = String.valueOf(matriculeConnecte);
        String idCommande = "CMD-" + matricule + "-" + UUID.randomUUID().toString().substring(0, 8);

        Map<String, String> params = new LinkedHashMap<>();
        params.put("clientid", config.getClientId());
        params.put("storetype", config.getStoreType());
        params.put("TranType", config.getTranType());
        params.put("currency", config.getCurrency());
        params.put("lang", config.getLang());
        params.put("hashAlgorithm", config.getHashAlgorithm());
        params.put("AutoRedirect", config.getAutoRedirect());
        params.put("okUrl", config.getOkUrl());
        params.put("failUrl", config.getFailUrl());
        params.put("CallbackURL", config.getCallbackUrl());
        params.put("shopurl", config.getShopUrl());
        params.put("amount", String.valueOf(montant));
        params.put("oid", idCommande);
        params.put("email", email);
        String nomCmi = nettoyerNomPourCmi(nomPrenom);
        params.put("BillToName", nomCmi);
        params.put("rnd", String.valueOf(System.currentTimeMillis()));
        params.put("TypeReservation", typeReservation); // Ajout du type

        String hash = genererHashV3(params);
        params.put("hash", hash);

        Transaction transaction = new Transaction();
        transaction.setIdCommande(idCommande);
        transaction.setMontant(montant);
        transaction.setEmail(email);
        transaction.setNomPrenom(nomCmi);
        transaction.setMatricule(matricule);
        transaction.setNumeroDossier(numeroDossier);
        transaction.setReservationId(reservationId);
        transaction.setTypeReservation(typeReservation);
        transaction.setStatut("En cours");
        transaction.setHash(hash);
        transactionRepository.save(transaction);
        System.out.println("PAIAMENT SAVED");

        return params;
    }
//    public Map<String, String> preparerPaiement(String montant, String idCommande,
//                                                String email, String nomPrenom,
//                                                String matricule, String numeroDossier,
//                                                String reservationId, String typeReservation) throws Exception {
//        System.out.println("JE SUIS DANS PREPAPREPAIEMENT");
//        Double montantReservation= 0.0;
//        Double montantDossier= 0.0;
//        if(typeReservation.equalsIgnoreCase("ETE")){
//            ReservationDTO reservation=reservationService.getReservationById(Long.valueOf(reservationId));
//            montantReservation=reservation.getMontantTotal();
//        }
//        if(typeReservation.equalsIgnoreCase("HORS_ETE")){
//            ReservationHorsEte reservation=reservationHorsEteService.getReservationById(Long.valueOf(reservationId));
//            montantReservation=reservation.getMontantTotal();
//            DossierEstivageHorsEte dossierEstivageHorsEte=dossierEstivageHorsEteService.getDossierEstivageHorsEteById(reservation.getDossierId());
//            montantDossier=dossierEstivageHorsEte.getMontantTotal();
//            if(!Objects.equals(montantDossier, montantReservation)){
//                throw new CantProceedException(
//                        "Le montant du dossier est différent de celui de la réservation."
//                );
//            }
//        }
//        double montantDemandePaiement = Double.parseDouble(montant);
//        if (Double.compare(montantDemandePaiement, montantReservation) != 0) {
//            throw new CantProceedException(
//                    "Le montant de paiement est différent de celui de la réservation."
//            );
//        }
//        Map<String, String> params = new LinkedHashMap<>();
//        params.put("clientid", config.getClientId());
//        params.put("storetype", config.getStoreType());
//        params.put("TranType", config.getTranType());
//        params.put("currency", config.getCurrency());
//        params.put("lang", config.getLang());
//        params.put("hashAlgorithm", config.getHashAlgorithm());
//        params.put("AutoRedirect", config.getAutoRedirect());
//        params.put("okUrl", config.getOkUrl());
//        params.put("failUrl", config.getFailUrl());
//        params.put("CallbackURL", config.getCallbackUrl());
//        params.put("shopurl", config.getShopUrl());
//        params.put("amount", montant);
//        params.put("oid", idCommande);
//        params.put("email", email);
//        params.put("BillToName", nomPrenom);
//        params.put("rnd", String.valueOf(System.currentTimeMillis()));
//        params.put("TypeReservation", typeReservation); // Ajout du type
//
//        String hash = genererHashV3(params);
//        params.put("hash", hash);
//
//        Transaction transaction = new Transaction();
//        transaction.setIdCommande(idCommande);
//        transaction.setMontant(new BigDecimal(montant));
//        transaction.setEmail(email);
//        transaction.setNomPrenom(nomPrenom);
//        transaction.setMatricule(matricule);
//        transaction.setNumeroDossier(numeroDossier);
//        transaction.setReservationId(reservationId);
//        transaction.setTypeReservation(typeReservation);
//        transaction.setStatut("En cours");
//        transaction.setHash(hash);
//        transactionRepository.save(transaction);
//        System.out.println("PAIAMENT SAVED");
//
//        if (!matricule.isBlank()) {
//            registerPendingOid(matricule, idCommande);
//        }
//
//        return params;
//    }

    public void registerPendingOid(String matricule, String idCommande) {
        pendingOidsByMatricule.put(
                matricule.isBlank() ? "ANONYMOUS_" + idCommande : matricule,
                idCommande
        );
    }

    // Avec matricule (si disponible)
    public String popPendingOidByMatricule(String matricule) {
        return pendingOidsByMatricule.remove(matricule);
    }

    // Sans matricule — prend le plus récent (fallback)
    public String popLatestPendingOid() {
        if (pendingOidsByMatricule.isEmpty()) return "";

        // Prendre n'importe quelle entrée (la seule en pratique)
        String key = pendingOidsByMatricule.keys().nextElement();
        return pendingOidsByMatricule.remove(key);
    }

    // ===== TRAITER LE CALLBACK CMI =====
    public boolean traiterCallback(Map<String, String> data) {
        System.out.println("Callback appelé");
        String idCommande = data.get("oid") != null ? data.get("oid").trim() : null;
        String hashReceived = data.get("HASH");
        String responseCode = data.get("ProcReturnCode");
        String repCmi = data.get("Response");
        String montantRecuStr = data.get("amount") != null ? data.get("amount").trim() : null;

        System.out.println("=== Retour CMI ===");
        data.forEach((k, v) -> System.out.println(k + " = " + v));

        if (idCommande == null || hashReceived == null || montantRecuStr == null) {
            System.err.println("Données manquantes dans le callback");
            return false;
        }

        if (!verifierSignatureCallbackCMI(data, hashReceived)) {
            System.err.println("Signature invalide pour la commande : " + idCommande);
            return false;
        }

        Optional<Transaction> optTransaction = transactionRepository.findByIdCommande(idCommande);
        if (optTransaction.isEmpty()) {
            System.err.println("Commande introuvable en base : " + idCommande);
            return false;
        }

        Transaction t = optTransaction.get();
        String typeReservation = t.getTypeReservation();
        if ("payée".equals(t.getStatut())) {
            System.out.println("Callback ignoré — transaction déjà traitée : " + idCommande);
            return true;
        }
        try {
            // 3. Vérification numérique du montant
            BigDecimal montantRecu = new BigDecimal(montantRecuStr);
            BigDecimal montantEnvoye = t.getMontant();

            if (montantRecu.compareTo(montantEnvoye) != 0) {
                System.err.println("Montant ne correspond pas : reçu=" + montantRecu
                        + " | envoye=" + montantEnvoye);
                return false;
            }

            // 4. Récupérer reservationId depuis la transaction (pas depuis le callback)
            String reservationIdStr = t.getReservationId(); // ← Récupérer depuis la transaction

            if (reservationIdStr == null || reservationIdStr.isEmpty()) {
                System.err.println("reservationId non trouvé dans la transaction pour la commande: " + idCommande);
                return false;
            }

            Long reservationId = Long.parseLong(reservationIdStr);

            // 5. Mise à jour du statut selon le code retour CMI
            if ("00".equals(responseCode)) {
                t.setStatut("payée");

                try {
                    if ("ETE".equals(typeReservation))
                        reservationService.marquerPayee(reservationId);
                    else reservationHorsEteService.marquerPayee(reservationId, idCommande);

                    log.info("Réservation {} marquée comme PAYEE", reservationId);
                } catch (Exception e) {
                    log.error("Erreur mise à jour réservation: {}", e.getMessage());
                }


            } else {
                t.setStatut("échoué");
                System.err.println("Paiement refusé pour la commande : " + idCommande + " | code=" + responseCode);

                // Marquer réservation comme NON_PAYEE
                try {
                    if ("ETE".equals(typeReservation))
                        reservationService.marquerNonPayee(reservationId, "Code erreur CMI: " + responseCode);
                    else reservationHorsEteService.marquerNonPayee(reservationId, "Code erreur CMI: " + responseCode);
                    System.out.println(" Réservation " + reservationId + " marquée comme NON_PAYEE");
                } catch (Exception e) {
                    System.err.println("Erreur mise à jour réservation: " + e.getMessage());
                    e.printStackTrace();
                }
            }

            // 6. Enregistrement des détails techniques
            t.setResponseCode(responseCode);
            t.setAuthCode(data.get("AuthCode"));
            transactionRepository.save(t);

            return "00".equals(responseCode);

        } catch (NumberFormatException e) {
            System.err.println("Erreur de format: " + e.getMessage());
            e.printStackTrace();
            return false;
        } catch (Exception e) {
            System.err.println("Erreur générale: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }


    // ===== CONSULTER STATUT COMMANDE =====
    public String consulterStatutCommande(String orderId) throws Exception {
        String xmlRequest = String.format("""
                        <?xml version="1.0" encoding="UTF-8"?>
                        <CC5Request>
                            <Name>%s</Name>
                            <Password>%s</Password>
                            <ClientId>%s</ClientId>
                            <OrderId>%s</OrderId>
                            <Type>Query</Type>
                            <Extra>
                                <ORDERSTATUS>QUERY</ORDERSTATUS>
                            </Extra>
                        </CC5Request>
                        """,
                config.getApiName(),
                config.getApiPassword(),
                config.getClientId(),
                orderId
        );

        System.out.println("[CmiService] consulterStatutCommande → " + xmlRequest);
        return envoyerRequeteCmi(xmlRequest);
    }

    // ===== POST-AUTORISATION (CAPTURE) =====
    public Map<String, String> effectuerPostAuth(String orderId) throws Exception {
        String xmlRequest = String.format("""
                        <?xml version="1.0" encoding="UTF-8"?>
                        <CC5Request>
                            <Name>%s</Name>
                            <Password>%s</Password>
                            <ClientId>%s</ClientId>
                            <Type>PostAuth</Type>
                            <OrderId>%s</OrderId>
                        </CC5Request>
                        """,
                config.getApiName(),
                config.getApiPassword(),
                config.getClientId(),
                orderId
        );

        System.out.println("[CmiService] effectuerPostAuth → " + xmlRequest);
        String xmlResponse = envoyerRequeteCmi(xmlRequest);
        System.out.println("[CmiService] PostAuth réponse → " + xmlResponse);
        return parserReponseStatut(xmlResponse);
    }

    // ===== ENVOI REQUÊTE HTTP vers CMI =====
    private String envoyerRequeteCmi(String xmlRequest) throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(config.getQueryUrl()))
                .header("Content-Type", "text/xml; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(xmlRequest, StandardCharsets.UTF_8))
                .timeout(Duration.ofSeconds(10))
                .build();

        HttpResponse<String> response = client.send(request,
                HttpResponse.BodyHandlers.ofString());
        return response.body();
    }

    // ===== PARSER LA RÉPONSE XML =====
    public Map<String, String> parserReponseStatut(String xmlResponse) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        DocumentBuilder builder = factory.newDocumentBuilder();
        Document doc = builder.parse(new InputSource(new StringReader(xmlResponse)));

        Map<String, String> result = new HashMap<>();
        String[] champs = {"OrderId", "Response", "AuthCode",
                "ProcReturnCode", "TransId", "TRANS_STAT", "CHARGE_TYPE_CD"};

        for (String champ : champs) {
            NodeList nodes = doc.getElementsByTagName(champ);
            if (nodes.getLength() > 0) {
                result.put(champ, nodes.item(0).getTextContent().trim());
            }
        }
        return result;
    }

    // ===== GÉNÉRATION HASH SHA-512 (ver3) =====
    private String genererHashV3(Map<String, String> params) throws Exception {
        TreeMap<String, String> sortedMap = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        params.forEach((k, v) -> {
            if (!k.equalsIgnoreCase("hash") && v != null) {
                sortedMap.put(k, v.trim());
            }
        });

        StringBuilder hashChain = new StringBuilder();
        for (Map.Entry<String, String> entry : sortedMap.entrySet()) {
            String value = entry.getValue()
                    .replace("\\", "\\\\")
                    .replace("|", "\\|");
            hashChain.append(value).append("|");
        }
        hashChain.append(config.getStoreKey());

        MessageDigest md = MessageDigest.getInstance("SHA-512");
        byte[] digest = md.digest(hashChain.toString().getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(digest);
    }

    // ===== VÉRIFICATION SIGNATURE CALLBACK =====
    private boolean verifierSignatureCallbackCMI(Map<String, String> data, String hashReceived) {
        try {
            Map<String, String> dataToSign = new HashMap<>(data);
            dataToSign.keySet().removeIf(key ->
                    key.equalsIgnoreCase("HASH") || key.equalsIgnoreCase("encoding"));
            String hashCalcule = genererHashV3(dataToSign);

            System.out.println("Hash Reçu    : " + hashReceived);
            System.out.println("Hash Calculé : " + hashCalcule);

            return MessageDigest.isEqual(
                    hashCalcule.getBytes(StandardCharsets.UTF_8),
                    hashReceived.getBytes(StandardCharsets.UTF_8)
            );
        } catch (Exception e) {
            System.err.println("Erreur vérification signature : " + e.getMessage());
            return false;
        }
    }

    public String getGatewayUrl() {
        return config.getGatewayUrl();
    }


    public void annulerReservationEtPaiement(HttpServletRequest request) throws ElementNotFoundException, CantProceedException {
        Transaction transaction = transactionRepository.findByIdCommande(getParam(request, "oid")).get();
        if (!transaction.getStatut().equals("en cours")) {
            throw new CantProceedException("La transaction n'est pas annulable");
        }
        transaction.setStatut("échouée");
        transaction.setResponseCode(getParam(request, "ProcReturnCode"));
        transactionRepository.save(transaction);
        System.out.println("Transaction échouée");
        if ("ETE".equals(transaction.getTypeReservation())) {
            ReservationDTO reservation = reservationService.getReservationById(Long.valueOf(transaction.getReservationId()));
            reservationService.marquerNonPayee(reservation.getId(), "Carte refusée");
        } else {
            ReservationHorsEte reservationHorsEte = reservationHorsEteService.getReservationById(Long.valueOf(transaction.getReservationId()));
            reservationHorsEteService.marquerNonPayee(reservationHorsEte.getId(), "Carte refusée");
        }

    }

    public void cancelPaiement(String oid) {
        transactionRepository.findByIdCommande(oid)
                .filter(t -> "En cours".equals(t.getStatut()))
                .ifPresent(t -> {
                    t.setStatut("annulée");
                    transactionRepository.save(t);
                    System.out.println("Transaction " + oid + " mise à jour : annulée");
                    try {
                        if ("ETE".equals(t.getTypeReservation())) {
                            ReservationDTO reservation = reservationService.getReservationById(Long.valueOf(t.getReservationId()));
                            reservationService.marquerNonPayee(reservation.getId(), "Annulé");
                        } else {
                            ReservationHorsEte reservationHorsEte = reservationHorsEteService.getReservationById(Long.valueOf(t.getReservationId()));
                            reservationHorsEteService.marquerNonPayee(reservationHorsEte.getId(), "Annulé");
                        }
                    } catch (ElementNotFoundException | CantProceedException e) {
                        throw new RuntimeException(e);
                    }

                });
        System.out.println("Transaction annulée");
    }

    private String getParam(HttpServletRequest request, String name) {
        String val = request.getParameter(name);
        return val != null ? val : "";
    }
}
