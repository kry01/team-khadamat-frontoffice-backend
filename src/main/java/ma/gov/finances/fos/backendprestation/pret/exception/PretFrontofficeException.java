package ma.gov.finances.fos.backendprestation.pret.exception;

import org.springframework.http.HttpStatus;

public class PretFrontofficeException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public PretFrontofficeException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
