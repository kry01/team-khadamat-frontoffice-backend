package ma.gov.finances.fos.backendprestation.config;

import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@Data
@ConfigurationProperties(prefix = "cmi")
public class CmiConfig {

    private String clientId;
    private String storeKey;
    private String gatewayUrl;
    private String storeType;
    private String tranType;
    private String currency;
    private String lang;
    private String encoding;
    private String hashAlgorithm;
    private String autoRedirect;

    // URLs vers la passerelle CMI
    private String okUrl;
    private String failUrl;
    private String callbackUrl;
    private String shopUrl;

    private String frontendSuccessUrl;
    private String frontendFailUrl;
    private String frontendCancelUrl;
    private long expirationMinutes;

    @Value("${cmi.api.name}")
    private String apiName;

    @Value("${cmi.api.password}")
    private String apiPassword;

    @Value("${cmi.query.url}")
    private String queryUrl;

}


//package ma.gov.finances.fos.backendprestation.config;
//
//import org.springframework.boot.context.properties.ConfigurationProperties;
//import org.springframework.stereotype.Component;
//
//@Component
//@ConfigurationProperties(prefix = "cmi")
//public class CmiConfig {
//
//    private String clientId;
//    private String storeKey;
//    private String gatewayUrl;
//    private String storeType;
//    private String tranType;
//    private String currency;
//    private String lang;
//    private String encoding;
//    private String hashAlgorithm;
//    private String autoRedirect;
//
//    // URLs vers la passerelle CMI
//    private String okUrl;
//    private String failUrl;
//    private String callbackUrl;
//    private String shopUrl;
//
//    private String frontendSuccessUrl;
//    private String frontendFailUrl;
//
//    public String getClientId() { return clientId; }
//    public void setClientId(String clientId) { this.clientId = clientId; }
//
//    public String getStoreKey() { return storeKey; }
//    public void setStoreKey(String storeKey) { this.storeKey = storeKey; }
//
//    public String getGatewayUrl() { return gatewayUrl; }
//    public void setGatewayUrl(String gatewayUrl) { this.gatewayUrl = gatewayUrl; }
//
//    public String getStoreType() { return storeType; }
//    public void setStoreType(String storeType) { this.storeType = storeType; }
//
//    public String getTranType() { return tranType; }
//    public void setTranType(String tranType) { this.tranType = tranType; }
//
//    public String getCurrency() { return currency; }
//    public void setCurrency(String currency) { this.currency = currency; }
//
//    public String getLang() { return lang; }
//    public void setLang(String lang) { this.lang = lang; }
//
//    public String getEncoding() { return encoding; }
//    public void setEncoding(String encoding) { this.encoding = encoding; }
//
//    public String getHashAlgorithm() { return hashAlgorithm; }
//    public void setHashAlgorithm(String hashAlgorithm) { this.hashAlgorithm = hashAlgorithm; }
//
//    public String getAutoRedirect() { return autoRedirect; }
//    public void setAutoRedirect(String autoRedirect) { this.autoRedirect = autoRedirect; }
//
//    public String getOkUrl() { return okUrl; }
//    public void setOkUrl(String okUrl) { this.okUrl = okUrl; }
//
//    public String getFailUrl() { return failUrl; }
//    public void setFailUrl(String failUrl) { this.failUrl = failUrl; }
//
//    public String getCallbackUrl() { return callbackUrl; }
//    public void setCallbackUrl(String callbackUrl) { this.callbackUrl = callbackUrl; }
//
//    public String getShopUrl() { return shopUrl; }
//    public void setShopUrl(String shopUrl) { this.shopUrl = shopUrl; }
//
//    public String getFrontendSuccessUrl() { return frontendSuccessUrl; }
//    public void setFrontendSuccessUrl(String frontendSuccessUrl) { this.frontendSuccessUrl = frontendSuccessUrl; }
//
//    public String getFrontendFailUrl() { return frontendFailUrl; }
//    public void setFrontendFailUrl(String frontendFailUrl) { this.frontendFailUrl = frontendFailUrl; }
//}