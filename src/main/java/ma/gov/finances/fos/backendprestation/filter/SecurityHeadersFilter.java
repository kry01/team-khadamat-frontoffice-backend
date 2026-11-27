package ma.gov.finances.fos.backendprestation.filter;


import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SecurityHeadersFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        HttpServletResponse httpResponse = (HttpServletResponse) response;

        // 🛡️ Anti-Clickjacking : interdit l'intégration dans un iframe
        httpResponse.setHeader("X-Frame-Options", "DENY");

        // 🛡️ Anti-MIME-sniffing : force le Content-Type déclaré
        httpResponse.setHeader("X-Content-Type-Options", "nosniff");

        // 🛡️ Force HTTPS pendant 1 an, sous-domaines inclus
        httpResponse.setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains; preload");

        // 🛡️ Limite les sources de contenu autorisées (anti-XSS, anti-injection)
        httpResponse.setHeader("Content-Security-Policy",
                "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'");

        // 🛡️ Active le filtre XSS du navigateur (anciens navigateurs)
        httpResponse.setHeader("X-XSS-Protection", "1; mode=block");

        // 🛡️ Contrôle les infos envoyées dans le header Referer
        httpResponse.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");

        // 🛡️ Interdit l'accès aux APIs du navigateur non nécessaires
        httpResponse.setHeader("Permissions-Policy", "geolocation=(), microphone=(), camera=()");

        chain.doFilter(request, response);
    }
}