package ma.gov.finances.fos.backendprestation.controller;

import lombok.RequiredArgsConstructor;
import ma.gov.finances.fos.backendprestation.dto.ValidationResult;
import ma.gov.finances.fos.backendprestation.service.AuthServiceClient;
import ma.gov.finances.fos.backendprestation.service.InternalTokenService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
public class AuthController {

    @Value("${internal.secret}")
    private String internalSecret;

    private final AuthServiceClient authServiceClient;

    private final InternalTokenService internalTokenService;

    private final Map<String, Long> tokenBlacklist = new ConcurrentHashMap<>();

    @PostMapping("/exchange-sso")
    public ResponseEntity<?> exchangeSsoCode(@RequestBody Map<String, String> body) {

        String code = body.get("code");
        if (code == null || code.isBlank()) {
            return ResponseEntity.status(400).body(Map.of("error", "Code manquant"));
        }

        // Appeler Projet 1 pour valider le code (pas le JWT !)
        ValidationResult result = authServiceClient.validateSsoCode(code);

        if (!result.isValid()) {
            return ResponseEntity.status(401).body(Map.of("error", "Code invalide ou expiré"));
        }

        String internalToken = internalTokenService.generateInternalToken(
                result.getMatricule(),
                result.getEmail(),
                null // plus besoin du JWT externe
        );

        return ResponseEntity.ok(Map.of(
                "token", internalToken,
                "matricule", result.getMatricule(),
                "email", result.getEmail(),
                "expiresInMinutes", "120"
        ));
    }

    @PostMapping("/exchange")
    public ResponseEntity<Map<String, String>> exchangeToken(
            @RequestHeader("Authorization") String authHeader) {

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.status(401).build();
        }

        String externalJwt = authHeader.substring(7);

        // Valider via le projet 1
        ValidationResult result = authServiceClient.validateAndGetMatricule(externalJwt);

        if (!result.isValid()) {
            return ResponseEntity.status(401).body(Map.of("error", "Token invalide"));
        }

        // Générer votre token interne avec la MÊME durée de vie
        String internalToken = internalTokenService.generateInternalToken(
                result.getMatricule(),
                result.getEmail(),
                externalJwt
        );

        // Calculer la durée de vie pour l'information
        long remainingLifetime = internalTokenService.getRemainingLifetime(externalJwt);
        long remainingMinutes = remainingLifetime / 60000;

        Map<String, String> response = new HashMap<>();
        response.put("token", internalToken);
        response.put("matricule", result.getMatricule());
        response.put("email", result.getEmail());
        response.put("expiresInMinutes", String.valueOf(remainingMinutes));

        return ResponseEntity.ok(response);
    }

    /**
     * Vérifie si VOTRE token interne est valide
     */
    @GetMapping("/verify")
    public ResponseEntity<Map<String, Object>> verifyInternalToken(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {

        String token = extractToken(authHeader);

        if (token == null) {
            return ResponseEntity.status(401).body(Map.of("valid", false, "error", "Token manquant"));
        }

        // Vérifier blacklist
        if (isBlacklisted(token)) {
            return ResponseEntity.status(401).body(Map.of("valid", false, "error", "Token révoqué"));
        }

        if (!internalTokenService.validateInternalToken(token)) {
            return ResponseEntity.status(401).body(Map.of("valid", false, "error", "Token invalide"));
        }

        if (internalTokenService.isInternalTokenExpired(token)) {
            return ResponseEntity.status(401).body(Map.of("valid", false, "error", "Token expiré"));
        }

        String matricule = internalTokenService.extractMatriculeFromInternalToken(token);

        return ResponseEntity.ok(Map.of(
                "valid", true,
                "matricule", matricule
        ));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        String token = extractToken(authHeader);
        if (token != null) {
            // Blacklister le token jusqu'à son expiration naturelle
            if (!internalTokenService.isInternalTokenExpired(token)) {
                tokenBlacklist.put(token, System.currentTimeMillis());
            }
        }
        System.out.println("Déconnecté avec succès");
        return ResponseEntity.ok(Map.of("message", "Déconnecté avec succès"));
    }

    private String extractToken(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return null;
        }
        return authHeader.substring(7);
    }

    private boolean isBlacklisted(String token) {
        return tokenBlacklist.containsKey(token);
    }

    /**
     * Appelé par le backend du projet 1 (server-to-server, pas depuis le browser).
     * Enregistre le code SSO temporaire pour que le frontend du projet 2 puisse l'échanger.
     */
    @PostMapping("/register-sso-code")
    public ResponseEntity<?> registerSsoCode(@RequestBody Map<String, String> body,
                                             @RequestHeader("X-Internal-Secret") String secret) {

        // Vérifier que l'appel vient bien du projet 1 (shared secret dans application.properties)
        if (!secret.equals(internalSecret)) {
            return ResponseEntity.status(403).body(Map.of("error", "Accès refusé"));
        }

        String code = body.get("code");
        String matricule = body.get("matricule");
        String email = body.get("email");

        if (code == null || matricule == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Paramètres manquants"));
        }

        authServiceClient.registerSsoCode(code, matricule, email);

        return ResponseEntity.ok(Map.of("registered", true));
    }
}