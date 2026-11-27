package ma.gov.finances.fos.backendprestation.config;


import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

@Getter
@Configuration
public class AuthServiceConfig {

    // Getters
    @Value("${auth.service.url}")
    private String authServiceUrl;

    @Value("${auth.service.endpoint.validate:/hors/auth/validateToken}")
    private String validateEndpoint;

    @Value("${auth.service.endpoint.user-info:/hors/auth/compte}")
    private String userInfoEndpoint;

    @Value("${auth.service.endpoint.login:/hors/auth/login}")
    private String loginEndpoint;

    @Value("${auth.service.endpoint.test-login:/hors/auth/test-login}")
    private String testLoginEndpoint;

    @Value("${auth.service.connection-timeout:5000}")
    private int connectionTimeout;

    @Value("${auth.service.read-timeout:5000}")
    private int readTimeout;

    @Value("${auth.test.mode.enabled:false}")
    private boolean testModeEnabled;

    public String getFullValidateUrl() {
        return authServiceUrl + validateEndpoint;
    }

    public String getFullUserInfoUrl() {
        return authServiceUrl + userInfoEndpoint;
    }

    public String getFullLoginUrl() {
        return authServiceUrl + loginEndpoint;
    }

    public String getFullTestLoginUrl() {
        return authServiceUrl + testLoginEndpoint;
    }
}