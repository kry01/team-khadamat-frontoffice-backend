package ma.gov.finances.fos.backendprestation.dto;

import lombok.Data;
import java.util.Date;

@Data
public class ReservationHorsEteRequestDTO {
    private Long dossierId;
    private Long appartementId;
    private Date dateEntree;
    private Date dateDepart;
    private Integer nbPlaces;
    private Boolean serviceNettoyage;
    private Double montantServiceNettoyage;
    private Double montantTotal;
    private String statut;
    private Date dateReservation;
}