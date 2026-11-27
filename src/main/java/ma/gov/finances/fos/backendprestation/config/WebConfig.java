package ma.gov.finances.fos.backendprestation.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
@Configuration
@RequiredArgsConstructor

public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {

        // Endpoints CMI — appelés serveur-à-serveur, pas de credentials nécessaires
        registry.addMapping("/api/paiement/callback")
                .allowedOriginPatterns("*")
                .allowedMethods("POST")
                .allowCredentials(false);
//        registry.addMapping("/api/paiement/initier")
//                .allowedOriginPatterns("*")
//                .allowedMethods("POST")
//                .allowCredentials(false);

        registry.addMapping("/api/paiement/success")
                .allowedOriginPatterns("*")
                .allowedMethods("POST")
                .allowCredentials(false);

        registry.addMapping("/api/paiement/fail")
                .allowedOriginPatterns("*")
                .allowedMethods("POST")
                .allowCredentials(false);

        registry.addMapping("/api/paiement/cancel")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST")
                .allowCredentials(false);

        registry.addMapping("/cmi/callback")
                .allowedOriginPatterns("*")
                .allowedMethods("POST")
                .allowCredentials(false);

        registry.addMapping("/cmi/success")
                .allowedOriginPatterns("*")
                .allowedMethods("POST")
                .allowCredentials(false);

        registry.addMapping("/cmi/fail")
                .allowedOriginPatterns("*")
                .allowedMethods("POST")
                .allowCredentials(false);

        registry.addMapping("/cmi/cancel")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST")
                .allowCredentials(false);

        // Reste de l'app — avec credentials
        registry.addMapping("/**")
                .allowedOriginPatterns(
                        "http://localhost:5173",
                        "http://localhost:3000",
                        "https://hwa-unmicroscopic-waffly.ngrok-free.dev",
                        "https://fos.finances.gov.ma",
                        "https://fosservices.finances.gov.ma"
                )
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH")
                .allowedHeaders("*")
                .exposedHeaders("Authorization", "Content-Type")
                .allowCredentials(true)
                .maxAge(3600);
    }
//    @Override
//    public void addCorsMappings(CorsRegistry registry) {
//        registry.addMapping("/**")
//                .allowedOriginPatterns(
//                        "http://localhost:5173",  // Port exact de Vite
//                        "http://localhost:3000",
//                        "http://fos.finances.gov.ma:443",
//                        "http://fosservices.finances.gov.ma:443",
//                        "https://hwa-unmicroscopic-waffly.ngrok-free.dev",
//                        "https://hwa-unmicroscopic-waffly.ngrok-free.dev/api/paiement/success",
//                        "https://testpayment.cmi.co.ma",
//                        "https://payment.cmi.co.ma"
//                )
//                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH")
//                .allowedHeaders("*")
//                .exposedHeaders("Authorization", "Content-Type")
//                .allowCredentials(true)
//                .maxAge(3600);
//    }
}