package ma.gov.finances.fos.backendprestation.scheduler;

import ma.gov.finances.fos.backendprestation.config.CmiConfig;
import ma.gov.finances.fos.backendprestation.model.Transaction;
import ma.gov.finances.fos.backendprestation.repository.TransactionRepository;
import ma.gov.finances.fos.backendprestation.service.CmiService;
import ma.gov.finances.fos.backendprestation.service.ReservationHorsEteServiceImpl;
import ma.gov.finances.fos.backendprestation.service.ReservationService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Component
public class TransactionScheduler {

    private final TransactionRepository transactionRepository;
    private final CmiService cmiService;
    private final ReservationService reservationService;
    private final CmiConfig config;
    private final ReservationHorsEteServiceImpl reservationHorsEteService;


    public TransactionScheduler(TransactionRepository transactionRepository,
                                CmiService cmiService, ReservationService reservationService, CmiConfig config, ReservationHorsEteServiceImpl reservationHorsEteService) {
        this.transactionRepository = transactionRepository;
        this.cmiService = cmiService;
        this.reservationService = reservationService;
        this.config = config;
        this.reservationHorsEteService = reservationHorsEteService;
    }

    // ===== TOUTES LES 5 MINUTES =====
    @Scheduled(fixedDelay = 5 * 60 * 1000)
    public void verifierTransactionsEnAttente() {

        LocalDateTime limite = LocalDateTime.now().minusMinutes(config.getExpirationMinutes());
        List<Transaction> enAttente =
                transactionRepository.findByStatutAndDateCreationBefore("En cours", limite);

        if (enAttente.isEmpty()) {
            System.out.println("[Scheduler] Aucune transaction en attente.");
            return;
        }

        System.out.println("[Scheduler] " + enAttente.size() + " transaction(s) à vérifier.");
        for (Transaction t : enAttente) {
            verifierUneTransaction(t);
        }
    }

    // ===== VÉRIFICATION D'UNE TRANSACTION =====
    private void verifierUneTransaction(Transaction t) {
        try {
            System.out.println("[Scheduler] Interrogation CMI → " + t.getIdCommande());

            String xmlResponse = cmiService.consulterStatutCommande(t.getIdCommande());
            System.out.println("[Scheduler] xmlResponse → " + xmlResponse);

            Map<String, String> statut = cmiService.parserReponseStatut(xmlResponse);
            System.out.println("[Scheduler] statut parsé → " + statut);

            String transStat = statut.get("TRANS_STAT");
            String procCode = statut.get("ProcReturnCode");
            String authCode = statut.get("AuthCode");
            String chargeTypeCd = statut.get("CHARGE_TYPE_CD");
            System.out.println("[Scheduler] CHARGE_TYPE_CD  " + chargeTypeCd);

            System.out.println("[Scheduler] TRANS_STAT=" + transStat
                    + " | commande=" + t.getIdCommande());

            switch (transStat != null ? transStat : "") {

                //  Déjà réussie
                case "C" -> {
                    if ("S".equals(chargeTypeCd)) {
                        t.setStatut("payée");
                        if ("ETE".equals(t.getTypeReservation()))
                            reservationService.marquerPayee(Long.valueOf(t.getReservationId()));
                        else reservationHorsEteService.marquerPayee(Long.valueOf(t.getReservationId()),t.getIdCommande());
                    }
                }
                // Refusé
                case "D" -> {
                    if ("S".equals(chargeTypeCd)) {
                        t.setStatut("échouée");
                        if ("ETE".equals(t.getTypeReservation()))
                            reservationService.marquerNonPayee(Long.valueOf(t.getReservationId()), "Paiement échoué");
                        else reservationHorsEteService.marquerNonPayee(Long.valueOf(t.getReservationId()),"Paiement échoué");


                    }
                }
                //  Annulé
                case "V" -> {
                    if ("S".equals(chargeTypeCd)) {
                        t.setStatut("annulée");
                        if ("ETE".equals(t.getTypeReservation()))
                            reservationService.marquerNonPayee(Long.valueOf(t.getReservationId()), "Paiement annulé");
                        else reservationHorsEteService.marquerNonPayee(Long.valueOf(t.getReservationId()),"Paiement annulé");

                    }
                }
                //  Annulé
                case "CNCL" -> {
                    if ("S".equals(chargeTypeCd) || "C".equals(chargeTypeCd)) {
                        t.setStatut("annulée");
                        if ("ETE".equals(t.getTypeReservation()))
                            reservationService.marquerNonPayee(Long.valueOf(t.getReservationId()), "Paiement annulé");
                        else reservationHorsEteService.marquerNonPayee(Long.valueOf(t.getReservationId()),"Paiement annulé");

                    }
                }
                //  Erreur récurrente
                case "ERR" -> {
                    if ("S".equals(chargeTypeCd) || "C".equals(chargeTypeCd)) {
                        t.setStatut("erreur");
                        if ("ETE".equals(t.getTypeReservation()))
                            reservationService.marquerNonPayee(Long.valueOf(t.getReservationId()), "Erreur lors du paiement");
                        else reservationHorsEteService.marquerNonPayee(Long.valueOf(t.getReservationId()),"Erreur lors du paiement");

                    }
                }
                //  Reversal
                case "R" -> {
                    if ("S".equals(chargeTypeCd)) {
                        t.setStatut("reversal");
                        // MARQUER PAYEE OU NON PAYEE
                    }
                }
                // Pré-auth approuvée → lancer PostAuth (Capture)
                case "A" -> {
                    System.out.println("[Scheduler] Pré-auth détectée → PostAuth pour "
                            + t.getIdCommande());
                    if ("S".equals(chargeTypeCd)) {
                        try {
                            Map<String, String> postAuthResult =
                                    cmiService.effectuerPostAuth(t.getIdCommande());


                            String postResponse = postAuthResult.get("Response");
                            String postProcCode = postAuthResult.get("ProcReturnCode");
                            String postAuthCode = postAuthResult.get("AuthCode");

                            System.out.println("[Scheduler] PostAuth → Response=" + postResponse
                                    + " | ProcReturnCode=" + postProcCode
                                    + " | AuthCode=" + postAuthCode);

                            if ("Approved".equalsIgnoreCase(postResponse)
                                    && "00".equals(postProcCode)) {
                                if (postAuthCode != null && !postAuthCode.isBlank())
                                    t.setAuthCode(postAuthCode);
                                else {
                                    System.out.println("[Scheduler] PostAuthCode Vide");
                                    return;
                                }
                                if (postProcCode != null && !postProcCode.isBlank())
                                    t.setResponseCode(postProcCode);
                                else {
                                    System.out.println("[Scheduler] PostProcCode Vide");
                                    return;
                                }
                                t.setStatut("payée");

                                if ("ETE".equals(t.getTypeReservation()))
                                    reservationService.marquerPayee(Long.valueOf(t.getReservationId()));
                                else reservationHorsEteService.marquerPayee(Long.valueOf(t.getReservationId()),t.getIdCommande());

                                System.out.println("[Scheduler] ✔ PostAuth réussie → "
                                        + t.getIdCommande());
                            } else {
//                                t.setStatut("refusé");
//                                reservationService.marquerNonPayee(Long.valueOf(t.getReservationId()), "PostAuth refusé");
                                System.err.println("[Scheduler] ✘ PostAuth refusée → Response="
                                        + postResponse + " | ProcCode=" + postProcCode);
                            }

                            // Sauvegarde immédiate après PostAuth
                            transactionRepository.save(t);
                            System.out.println("[Scheduler] ✔ Transaction " + t.getIdCommande()
                                    + " sauvegardée → " + t.getStatut());
                            return; // Sortie anticipée, déjà sauvegardé

                        } catch (Exception e) {
                            System.err.println("[Scheduler] ✘ Erreur PostAuth pour "
                                    + t.getIdCommande() + " : " + e.getMessage());
                            return; // Pas de sauvegarde → retry au prochain cycle
                        }
                    }
                }

                // États transitoires → on attend le prochain cycle
                case "PN", "NW" -> {
                    if ("S".equals(chargeTypeCd) || "C".equals(chargeTypeCd)) {
                        System.out.println("[Scheduler] Statut transitoire ("
                                + transStat + ") → retry dans 5 min.");
                        return;
                    }
                }
                default -> {
                    if (transStat == null || transStat.isEmpty()) {
                        t.setStatut("échouée");
                        if ("ETE".equals(t.getTypeReservation()))
                            reservationService.marquerNonPayee(Long.valueOf(t.getReservationId()), "Paiement échoué");
                        else reservationHorsEteService.marquerNonPayee(Long.valueOf(t.getReservationId()),"Paiement échoué");

                        System.err.println("[Scheduler] Statut inconnu (" + transStat
                                + ") → clôture forcée.");
                    } else {
                        // Code inconnu
                        System.err.println("[Scheduler] Statut inconnu (" + transStat + ") ");
                    }
                }
            }

            // Sauvegarde pour tous les autres cas (hors "A", "PN", "NW")
            if (authCode != null && !authCode.isBlank()) t.setAuthCode(authCode);
            if (procCode != null && !procCode.isBlank()) t.setResponseCode(procCode);
            transactionRepository.save(t);

            System.out.println("[Scheduler] ✔ Transaction " + t.getIdCommande()
                    + " sauvegardée → " + t.getStatut());

        } catch (Exception e) {
            System.err.println("[Scheduler] ✘ Erreur pour "
                    + t.getIdCommande() + " : " + e.getMessage());
        }
    }
}