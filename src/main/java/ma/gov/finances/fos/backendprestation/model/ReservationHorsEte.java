package ma.gov.finances.fos.backendprestation.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.util.Date;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "reservation_hors_ete")
public class ReservationHorsEte {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long dossierId;

    @Column(nullable = false)
    private Long appartementId;

    @Column(nullable = false)
    @Temporal(TemporalType.DATE)
    private Date dateEntree;

    @Column(nullable = false)
    @Temporal(TemporalType.DATE)
    private Date dateDepart;

    @Column(nullable = false)
    private Integer nbPlaces;

    private Double prixNuitee;

    @Column(nullable = false)
    private Boolean serviceNettoyage = false;

    @Column
    private Double montantServiceNettoyage = 0.0;

    @Column(nullable = false)
    private Double montantTotal;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private StatutReservation statut = StatutReservation.EN_ATTENTE;

    @Column(nullable = false)
    @Temporal(TemporalType.TIMESTAMP)
    private Date dateReservation;

    @Column
    private String referencePaiement;

    @Column
    @Temporal(TemporalType.TIMESTAMP)
    private Date datePaiement;

    @Column
    private String commentaire;

    public enum StatutReservation {
        EN_ATTENTE,
        EN_COURS,
        PAYEE,
        ANNULEE,
        NON_PAYEE,
        BLOQUEE
    }
}