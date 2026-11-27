package ma.gov.finances.fos.backendprestation.model;

import jakarta.persistence.*;
import lombok.Data;

import java.util.Date;

@Entity
@Data
@Table(name = "dossier_estivage_hors_ete")
public class DossierEstivageHorsEte {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true)
    private String numeroDossier;

    @Column
    private Integer matricule;

    @Column
    private String nomPrenom;

    @Column
    private String nom;

    @Column
    private String prenom;

    @Column
    @Temporal(TemporalType.TIMESTAMP)
    private Date dateCreation;

    @Column
    private int annee;

    @Column
    private String dernierStatut;

    @Column
    private String motif;

    @Column
    private String adherentId;

    @Column
    private String actifRetraite;

    @Column
    private String telephone;

    @Column
    private String email;

    @ManyToOne
    private EstivagePrestation estivagePrestation;

    // Champs pour la réservation
    @Column
    private Long centreId;

    @Column
    private Long appartementId;

    @Column
    @Temporal(TemporalType.DATE)
    private Date dateEntree;

    @Column
    @Temporal(TemporalType.DATE)
    private Date dateDepart;

    @Column
    private Integer nbPersonnes;

    @Column
    private Boolean serviceNettoyage;

    @Column
    private Double montantTotal;

    private String direction;
    private Integer echelle;
    private Integer echelon;
    private Long position;
    private String region;

}