package ma.gov.finances.fos.backendprestation.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;

@Entity
@Data
@Table(name = "dossier_estivage_ete")
public class DossierEstivageEte {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column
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
    private Date dateCreation;
    private int annee;
    private String dernierStatut;
    private String motif;
    private Date dateValidation;
    private String adherentId;
    private Integer nbEnfants;
    private double anciennete;
    private LocalDate dateRef;
    private double score;
    private LocalDate dateNaissance;
    private double age;
    private LocalDate dateRecrutement;
    private int nbBenefice;
    private Integer anneeDernierBenefice;
    private String actifRetraite;
    private String telephone;
    private String email;
    private String rib;
    @Column(columnDefinition = "NVARCHAR(MAX)")
    private String adresse;
    @Column(name = "email_resultat_envoye")
    private Boolean emailResultatEnvoye = false;

    @Column(name = "date_email_resultat")
    private LocalDateTime dateEmailResultat;

    @ManyToOne
    private EstivagePrestation estivagePrestation;

    @OneToMany(mappedBy = "dossier", cascade = CascadeType.ALL)
    @JsonIgnoreProperties("dossier") // Ignorer la relation inverse
    private List<ChoixEstivageEte> choix;

    private String refOv;
    private String scanFacturesDocument;
    private String justifPaiement;
    @Column(nullable = false)
    private boolean extourne = false;
    private String extourneRefOv;
    private String extourneRib;
    private Double montantVire;
    @OneToMany(mappedBy = "dossier", cascade = CascadeType.ALL)
    @JsonIgnoreProperties("dossier") // Ignorer la relation inverse
    private List<HistoriqueDossierEstivageEte> historique;
    @PrePersist
    public void prePersist() {
        dateCreation = new Date();
        dernierStatut = "ENVOYE";
    }
}