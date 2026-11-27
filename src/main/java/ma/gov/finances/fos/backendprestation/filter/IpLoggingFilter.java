package ma.gov.finances.fos.backendprestation.filter;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@Order(1)
public class IpLoggingFilter implements Filter {

    // Logger dédié → écrit dans access-YYYY-MM-DD.log
    private static final Logger accessLogger = LoggerFactory.getLogger("ACCESS_LOG");

    @Override
    public void doFilter(ServletRequest request, ServletResponse response,
                         FilterChain chain) throws IOException, ServletException {

        HttpServletRequest  httpRequest  = (HttpServletRequest)  request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        long startTime = System.currentTimeMillis();

        chain.doFilter(request, response);

        long duration = System.currentTimeMillis() - startTime;

        String ip     = getClientIp(httpRequest);
        String method = httpRequest.getMethod();
        String uri    = httpRequest.getRequestURI();
        String query  = httpRequest.getQueryString();
        int    status = httpResponse.getStatus();
        String user   = httpRequest.getHeader("X-User-Matricule"); // optionnel

        String fullUri = query != null ? uri + "?" + query : uri;

        accessLogger.info("IP={} | METHOD={} | URI={} | STATUS={} | DURATION={}ms | USER={}",
                ip, method, fullUri, status, duration,
                user != null ? user : "anonyme");
    }

    /**
     * Gère les proxies (X-Forwarded-For, etc.)
     */
    private String getClientIp(HttpServletRequest request) {
        String[] headers = {
                "X-Forwarded-For",
                "Proxy-Client-IP",
                "WL-Proxy-Client-IP",
                "HTTP_X_FORWARDED_FOR",
                "HTTP_CLIENT_IP"
        };

        for (String header : headers) {
            String ip = request.getHeader(header);
            if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
                // X-Forwarded-For peut contenir plusieurs IPs : prendre la première
                return ip.split(",")[0].trim();
            }
        }

        return request.getRemoteAddr();
    }
}