package ma.gov.finances.fos.backendprestation.service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.Key;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

@Service
public class InternalTokenService {

    @Value("${internal.jwt.secret}")
    private String internalSecret;

    private static final long DEFAULT_EXPIRATION = 1800000;

    private Key getSigningKey() {
        return Keys.hmacShaKeyFor(internalSecret.getBytes());
    }

    /**
     * Extrait la date d'expiration du token JWT externe (projet 1)
     */
    public Date extractExternalTokenExpiration(String externalToken) {
        try {
            String[] parts = externalToken.split("\\.");
            if (parts.length >= 2) {
                String payload = new String(Base64.getUrlDecoder().decode(parts[1]));
                // Chercher le champ "exp"
                int expIndex = payload.indexOf("\"exp\":");
                if (expIndex != -1) {
                    int start = expIndex + 6;
                    int end = payload.indexOf(",", start);
                    if (end == -1) {
                        end = payload.indexOf("}", start);
                    }
                    long expTimestamp = Long.parseLong(payload.substring(start, end));
                    return new Date(expTimestamp * 1000);
                }
            }
        } catch (Exception e) {
            System.err.println("Erreur extraction expiration: " + e.getMessage());
        }
        return null;
    }

    /**
     * Calcule la durée restante du token externe
     */
    public long getRemainingLifetime(String externalToken) {
        Date expiration = extractExternalTokenExpiration(externalToken);
        if (expiration != null) {
            long remaining = expiration.getTime() - System.currentTimeMillis();
            return Math.max(remaining, 60000); // Minimum 1 minute
        }
        return DEFAULT_EXPIRATION;
    }

    /**
     * Génère un token interne avec la MÊME durée que le token externe
     */
    public String generateInternalToken(String matricule, String email, String externalToken) {
        long remainingLifetime;

        // ✅ Vérifier si externalToken existe avant de l'utiliser
        if (externalToken != null && !externalToken.isBlank()) {
            remainingLifetime = getRemainingLifetime(externalToken);
        } else {
            // Flux SSO : pas de token externe, utiliser la durée par défaut
            remainingLifetime = DEFAULT_EXPIRATION;
        }

        Map<String, Object> claims = new HashMap<>();
        claims.put("matricule", matricule);
        claims.put("email", email);
        claims.put("type", "INTERNAL");

        // ✅ Ne pas mettre le hash si pas de token externe
        if (externalToken != null && !externalToken.isBlank()) {
            claims.put("externalTokenHash", externalToken.hashCode());
        }

        return Jwts.builder()
                .setClaims(claims)
                .setSubject(matricule)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + remainingLifetime))
                .signWith(getSigningKey())
                .compact();
    }
//    public String generateInternalToken(String matricule, String email, String externalToken) {
//        long remainingLifetime = getRemainingLifetime(externalToken);
//
//        Map<String, Object> claims = new HashMap<>();
//        claims.put("matricule", matricule);
//        claims.put("email", email);
//        claims.put("type", "INTERNAL");
//        claims.put("externalTokenHash", externalToken.hashCode()); // Lien avec token externe
//
//        return Jwts.builder()
//                .setClaims(claims)
//                .setSubject(matricule)
//                .setIssuedAt(new Date())
//                .setExpiration(new Date(System.currentTimeMillis() + remainingLifetime))
//                .signWith(getSigningKey())
//                .compact();
//    }

    /**
     * Valide VOTRE token interne
     */
    public boolean validateInternalToken(String token) {
        try {
            Jwts.parserBuilder()
                    .setSigningKey(getSigningKey())
                    .build()
                    .parseClaimsJws(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Vérifie si le token interne est expiré
     */
    public boolean isInternalTokenExpired(String token) {
        try {
            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(getSigningKey())
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
            return claims.getExpiration().before(new Date());
        } catch (Exception e) {
            return true;
        }
    }

    public String extractMatriculeFromInternalToken(String token) {
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(getSigningKey())
                .build()
                .parseClaimsJws(token)
                .getBody();
        return claims.get("matricule", String.class);
    }

    public String extractEmailFromInternalToken(String token) {
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(getSigningKey())
                .build()
                .parseClaimsJws(token)
                .getBody();
        return claims.get("email", String.class);
    }
}