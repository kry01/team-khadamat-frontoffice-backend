package ma.gov.finances.fos.backendprestation.dto;


import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class NumerotationCheckDTO {
    private Long reservationId;
    private String numeroDossier;
    private boolean dossierPaye;
    private boolean reservationPayee;
    private boolean centreTypeLocation;
    private boolean descriptionPresente;
    private boolean emailDejaEnvoye;
    private String email;

    public boolean isEligible() {
        return dossierPaye && reservationPayee && centreTypeLocation
                && descriptionPresente && !emailDejaEnvoye
                && email != null && !email.isBlank();
    }
}