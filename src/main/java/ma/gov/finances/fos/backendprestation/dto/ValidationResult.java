package ma.gov.finances.fos.backendprestation.dto;


import lombok.Getter;

@Getter
public class ValidationResult {

    // Getters
    private boolean valid;
    private String matricule;
    private String email;
    private String errorMessage;

    // Constructeur pour succès
    public ValidationResult(boolean valid, String matricule, String email) {
        this.valid = valid;
        this.matricule = matricule;
        this.email = email;
        this.errorMessage = null;
    }

    // Constructeur pour échec
    public ValidationResult(boolean valid, String errorMessage) {
        this.valid = valid;
        this.errorMessage = errorMessage;
        this.matricule = null;
        this.email = null;
    }

    // Méthodes statiques pour une création plus lisible
    public static ValidationResult success(String matricule, String email) {
        return new ValidationResult(true, matricule, email);
    }

    public static ValidationResult failure(String errorMessage) {
        return new ValidationResult(false, errorMessage);
    }

    @Override
    public String toString() {
        return "ValidationResult{" +
                "valid=" + valid +
                ", matricule='" + matricule + '\'' +
                ", email='" + email + '\'' +
                ", errorMessage='" + errorMessage + '\'' +
                '}';
    }
}
