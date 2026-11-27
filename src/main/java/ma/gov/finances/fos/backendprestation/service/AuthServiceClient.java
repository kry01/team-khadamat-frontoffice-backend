package ma.gov.finances.fos.backendprestation.service;

import lombok.RequiredArgsConstructor;
import ma.gov.finances.fos.backendprestation.dto.ValidationResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class AuthServiceClient {

    private final RestTemplate restTemplate;

    @Value("${auth.service.url}")
    private String authServiceUrl;

    private final Map<String, CachedUserInfo> tokenCache = new ConcurrentHashMap<>();
    private static final long CACHE_DURATION = 5 * 60 * 1000;

    // ─── Stockage des codes SSO temporaires ───────────────────────────────────
    // En production : remplacer par Redis
    private final Map<String, SsoCodeEntry> pendingSsoCodes = new ConcurrentHashMap<>();
    private static final long SSO_CODE_DURATION = 30_000; // 30 secondes

    // ─── Méthode existante ────────────────────────────────────────────────────
    public ValidationResult validateAndGetMatricule(String jwtToken) {
        CachedUserInfo cached = tokenCache.get(jwtToken);
        if (cached != null && !cached.isExpired()) {
            return ValidationResult.success(cached.matricule, cached.email);
        }

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("Authorization", "Bearer " + jwtToken);
            HttpEntity<?> entity = new HttpEntity<>(headers);

            ResponseEntity<Map> response = restTemplate.exchange(
                    authServiceUrl + "/hors/auth/validateToken",
                    HttpMethod.GET,
                    entity,
                    Map.class
            );

            if (response.getStatusCode() == HttpStatus.OK) {
                Map body = response.getBody();
                String matricule = (String) body.get("matricule");
                String email    = (String) body.get("email");

                tokenCache.put(jwtToken, new CachedUserInfo(matricule, email));
                return ValidationResult.success(matricule, email);
            }
        } catch (Exception e) {
            System.err.println("Erreur validation token: " + e.getMessage());
        }

        return ValidationResult.failure("Token invalide ou expiré");
    }

    // ─── Nouvelles méthodes SSO ───────────────────────────────────────────────

    /**
     * Appelé par AuthController.exchangeSsoCode()
     * Consomme le code (usage unique) et retourne les infos utilisateur.
     */
    public ValidationResult validateSsoCode(String code) {
        SsoCodeEntry entry = pendingSsoCodes.remove(code); // suppression immédiate = usage unique

        if (entry == null) {
            return ValidationResult.failure("Code SSO inconnu");
        }

        if (System.currentTimeMillis() > entry.expiresAt()) {
            return ValidationResult.failure("Code SSO expiré");
        }

        return ValidationResult.success(entry.matricule(), entry.email());
    }

    /**
     * Appelé par le projet 1 (via son SsoController) pour déposer un code.
     * Le projet 1 POST sur /api/auth/register-sso-code avec le code qu'il vient de générer.

     * Alternative : si vous ne voulez pas que le projet 1 appelle le projet 2,
     * exposez cet endpoint en interne seulement (réseau privé / firewall).
     */
    public void registerSsoCode(String code, String matricule, String email) {
        long expiresAt = System.currentTimeMillis() + SSO_CODE_DURATION;
        pendingSsoCodes.put(code, new SsoCodeEntry(matricule, email, expiresAt));
    }

    // ─── Inner classes ────────────────────────────────────────────────────────

    private record SsoCodeEntry(String matricule, String email, long expiresAt) {}

    private static class CachedUserInfo {
        String matricule;
        String email;
        long timestamp;

        CachedUserInfo(String matricule, String email) {
            this.matricule = matricule;
            this.email     = email;
            this.timestamp = System.currentTimeMillis();
        }

        boolean isExpired() {
            return System.currentTimeMillis() - timestamp > CACHE_DURATION;
        }
    }
}