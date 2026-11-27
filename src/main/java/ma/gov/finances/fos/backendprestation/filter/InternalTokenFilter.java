package ma.gov.finances.fos.backendprestation.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import ma.gov.finances.fos.backendprestation.service.InternalTokenService;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

@Component
@RequiredArgsConstructor
@Order(Ordered.HIGHEST_PRECEDENCE+2)

public class InternalTokenFilter extends OncePerRequestFilter {

    private final InternalTokenService internalTokenService;

    // Endpoints publics qui ne nécessitent pas d'authentification
    private static final List<String> PUBLIC_ENDPOINTS = Arrays.asList(
            "/api/auth/exchange",
            "/api/auth/verify",

            "/api/paiement/success",
            "/api/paiement/fail",
            "/api/paiement/cancel",
            "/api/paiement/retour",
            "/api/paiement/callback",
            "/api/paiement/statut",
            "/api/auth/exchange-sso",
            "/api/auth/register-sso-code",
            "/api/gestionnaires/login",
            "/cmi/success",
            "/cmi/fail",
            "/cmi/retour",
            "/cmi/callback",
            "/cmi/statut",
            "/cmi/initier",
            "/cmi/cancel"
            ,"/api/admin/emails-resultat/tous",
            "/api/admin/emails-resultat/envoyer-email-numerotations",
            "/api/admin/emails-resultat/preview"
    );

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return PUBLIC_ENDPOINTS.stream().anyMatch(path::startsWith);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        // Ignorer les requêtes OPTIONS (preflight CORS)
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = extractToken(request);

        if (token == null) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\": \"Token manquant\"}");
            return;
        }

        // Valider VOTRE token
        if (!internalTokenService.validateInternalToken(token)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\": \"Token invalide\"}");
            return;
        }

        // Vérifier expiration
        if (internalTokenService.isInternalTokenExpired(token)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\": \"Token expiré\"}");
            return;
        }

        // Extraire le matricule
        String matricule = internalTokenService.extractMatriculeFromInternalToken(token);
        String email = internalTokenService.extractEmailFromInternalToken(token);

        // Stocker dans la requête
        request.setAttribute("matricule", matricule);
        request.setAttribute("userEmail", email);

        filterChain.doFilter(request, response);
    }

    private String extractToken(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7);
        }
        return null;
    }
}