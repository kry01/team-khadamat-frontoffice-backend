package ma.gov.finances.fos.backendprestation.controller;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import ma.gov.finances.fos.backendprestation.config.CmiConfig;
import ma.gov.finances.fos.backendprestation.exception.CantProceedException;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.repository.TransactionRepository;
import ma.gov.finances.fos.backendprestation.service.CmiService;
import ma.gov.finances.fos.backendprestation.service.InternalTokenService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;


import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/paiement")
@Slf4j
public class PaiementController {

    private final CmiService cmiService;
    private final CmiConfig cmiConfig;
    private final TransactionRepository transactionRepository;
private final InternalTokenService tokenService;
    public PaiementController(CmiService cmiService,
                              CmiConfig cmiConfig,
                              TransactionRepository transactionRepository, InternalTokenService tokenService) {
        this.cmiService = cmiService;
        this.cmiConfig = cmiConfig;
        this.transactionRepository = transactionRepository;
        this.tokenService = tokenService;
    }

    // ===== INITIER PAIEMENT =====
    @PostMapping("/initier")
    public ResponseEntity<?> initierPaiement(@RequestBody Map<String, String> body,
                                             HttpServletRequest request) {
        Integer matriculeConnecte = getMatriculeFromToken(request); // 401 si token absent

        String reservationId = body.getOrDefault("reservationId", "");
        String typeReservation = body.getOrDefault("typeReservation", "ETE");

        if (!reservationId.matches("^[0-9]{1,18}$")) {
            return ResponseEntity.badRequest().body(Map.of("erreur", "reservationId invalide."));
        }
        if (!List.of("ETE", "HORS_ETE").contains(typeReservation)) {
            return ResponseEntity.badRequest().body(Map.of("erreur", "Type de réservation invalide."));
        }

        try {
            Map<String, String> params =
                    cmiService.preparerPaiement(matriculeConnecte, reservationId, typeReservation);
            return ResponseEntity.ok(Map.of("gatewayUrl", cmiService.getGatewayUrl(), "params", params));

        } catch (ResponseStatusException e) {
            throw e;                                   // garde le 403 / 401
        } catch (ElementNotFoundException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("erreur", "Réservation introuvable."));
        } catch (CantProceedException e) {
            return ResponseEntity.badRequest().body(Map.of("erreur", e.getMessage()));
        } catch (Exception e) {
            log.error("Erreur initiation paiement", e);
            return ResponseEntity.internalServerError().body(Map.of("erreur", "Erreur lors de l'initialisation du paiement."));
        }
    }


    // ===== CALLBACK CMI =====
    @PostMapping("/callback")
    public ResponseEntity<String> callback(@RequestParam Map<String, String> data) {
        boolean succes = cmiService.traiterCallback(data);
        return succes
                ? ResponseEntity.ok("ACTION=POSTAUTH")
                : ResponseEntity.ok("FAILURE");
    }

    @PostMapping("/success")
    public void success(HttpServletRequest request, HttpServletResponse response)
            throws IOException {

        System.out.println("=== SUCCESS PAIEMENT ===");
        System.out.println("Méthode HTTP: " + request.getMethod());

        // Log tous les paramètres
        System.out.println("Paramètres reçus:");
        request.getParameterMap().forEach((key, value) ->
                System.out.println("  " + key + " = " + String.join(",", value)));

        // Récupération des paramètres (attention à la casse!)
        String oid = getParam(request, "oid");
        String amount = getParam(request, "amount");
        String authCode = getParam(request, "AuthCode");
        String tranId = getParam(request, "TransId");
        String typeReservation = transactionRepository.findByIdCommande(oid).get().getTypeReservation();
        // Essayez aussi avec d'autres noms possibles
        if (authCode == null || authCode.isEmpty()) {
            authCode = getParam(request, "authCode");
        }
        if (tranId == null || tranId.isEmpty()) {
            tranId = getParam(request, "tranId");
        }
        if (typeReservation == null || typeReservation.isEmpty()) {
            typeReservation = getParam(request, "typeReservation");
        }

        System.out.println("Paramètres extraits:");
        System.out.println("  oid: " + oid);
        System.out.println("  amount: " + amount);
        System.out.println("  authCode: " + authCode);
        System.out.println("  tranId: " + tranId);
        System.out.println("  typeReservation: " + typeReservation);

        // Construction de l'URL de redirection vers le frontend
        String url = String.format(
                "%s?oid=%s&amount=%s&authCode=%s&tranId=%s&typeReservation=%s",
                cmiConfig.getFrontendSuccessUrl(),
                URLEncoder.encode(oid != null ? oid : "", StandardCharsets.UTF_8),
                URLEncoder.encode(amount != null ? amount : "", StandardCharsets.UTF_8),
                URLEncoder.encode(authCode != null ? authCode : "", StandardCharsets.UTF_8),
                URLEncoder.encode(tranId != null ? tranId : "", StandardCharsets.UTF_8),
                URLEncoder.encode(typeReservation != null ? typeReservation : "", StandardCharsets.UTF_8)
                );
        System.out.println("Redirection vers frontend: " + url);
        response.sendRedirect(url);  // Utilisez sendRedirect au lieu de setHeader
    }

    // ===== ÉCHEC PAIEMENT =====
    @PostMapping("/fail")
    public void failPost(HttpServletRequest request, HttpServletResponse response)
            throws ElementNotFoundException, CantProceedException {
        System.out.println(" Paiement failed");

        String oid = getParam(request, "oid");
        String procCode = getParam(request, "ProcReturnCode");
        String errMsg = getParam(request, "ErrMsg");
        String typeReservation = transactionRepository.findByIdCommande(oid).get().getTypeReservation();

        cmiService.annulerReservationEtPaiement(request);
        String url = String.format(
                "%s?oid=%s&procCode=%s&errMsg=%s&typeReservation=%s",
                cmiConfig.getFrontendFailUrl(),
                URLEncoder.encode(oid, StandardCharsets.UTF_8),
                URLEncoder.encode(procCode, StandardCharsets.UTF_8),
                URLEncoder.encode(errMsg, StandardCharsets.UTF_8),
                URLEncoder.encode(typeReservation, StandardCharsets.UTF_8)

        );
        response.setStatus(HttpServletResponse.SC_SEE_OTHER);
        response.setHeader("Location", url);
    }

    // ===== ANNULATION PAIEMENT =====
    @RequestMapping(value = "/cancel", method = {RequestMethod.GET, RequestMethod.POST})
    public void cancelPost(HttpServletRequest request, HttpServletResponse response) {

        //response.setHeader("ngrok-skip-browser-warning", "true");

        System.out.println("=== CMI CANCEL ===");
        String oid = getParam(request, "oid");
        System.out.println("oid param CMI: '" + oid + "'");

        // CMI ne transmet pas l'oid → chercher dans la Map pendingOids
        if (oid == null || oid.isBlank()) {
            oid = cmiService.popLatestPendingOid(); // sans matricule
            System.out.println("oid depuis Map: " + oid);
        }

        if (oid == null) oid = "";

        if (!oid.isBlank()) {
            cmiService.cancelPaiement(oid);
        }

        String url = oid.isBlank()
                ? cmiConfig.getFrontendCancelUrl()
                : cmiConfig.getFrontendCancelUrl() + "?oid=" + URLEncoder.encode(oid, StandardCharsets.UTF_8)+"&typeReservation="+transactionRepository.findByIdCommande(oid).get().getTypeReservation();

        response.setStatus(HttpServletResponse.SC_SEE_OTHER);
        response.setHeader("Location", url);
    }

    private Integer getMatriculeFromToken(HttpServletRequest request) {
        String matriculeStr = (String) request.getAttribute("matricule");
        if (matriculeStr == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token invalide");
        }
        try {
            return Integer.parseInt(matriculeStr);
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Matricule invalide dans le token");
        }
    }

    private String extractMatriculeFromCookie(HttpServletRequest request) {
        if (request.getCookies() == null) return null;
        for (Cookie cookie : request.getCookies()) {
            if ("token".equals(cookie.getName()) || "internal_token".equals(cookie.getName())||"jwt_token".equals(cookie.getName())) {
                try {
                    // Utilise ton JwtUtil existant
                    return tokenService.extractMatriculeFromInternalToken(cookie.getValue());
                } catch (Exception e) {
                    System.out.println("JWT cookie invalide: " + e.getMessage());
                }
            }
        }
        return null;
    }

    // ===== STATUT LOCAL (accessible sans authentification) =====
    @GetMapping("/statut/{idCommande}")
    public ResponseEntity<?> getStatut(@PathVariable String idCommande) {
        System.out.println("=== VÉRIFICATION STATUT ===");
        System.out.println("ID Commande: " + idCommande);

        return transactionRepository.findByIdCommande(idCommande)
                .map(t -> {
                    System.out.println("Transaction trouvée - Statut: " + t.getStatut());
                    return ResponseEntity.ok(Map.of(
                            "idCommande", t.getIdCommande(),
                            "statut", t.getStatut(),
                            "montant", t.getMontant(),
                            "authCode", t.getAuthCode() != null ? t.getAuthCode() : "",
                            "responseCode", t.getResponseCode() != null ? t.getResponseCode() : "",
                            "dateCreation", t.getDateCreation() != null ? t.getDateCreation().toString() : "",
                            "numero_dossier", t.getNumeroDossier() != null ? t.getNumeroDossier() : "",
                            "typeReservation", t.getTypeReservation()!=null ? t.getTypeReservation():""
                    ));
                })
                .orElseGet(() -> {
                    System.out.println("Transaction non trouvée: " + idCommande);
                    return ResponseEntity.notFound().build();
                });
    }

    private String getParam(HttpServletRequest request, String name) {
        String val = request.getParameter(name);
        return val != null ? val : "";
    }
}
