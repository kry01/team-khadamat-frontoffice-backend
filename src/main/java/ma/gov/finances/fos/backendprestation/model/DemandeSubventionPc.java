package ma.gov.finances.fos.backendprestation.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDate;
import java.util.Date;
import java.util.List;

/**
 * Demande de subvention pour l'achat d'un PC ou d'une tablette.
 * Champs dénormalisés au dépôt, comme DossierEstivageEte, pour figer
 * la situation de l'adhérent (annexe 4 : champs à exporter).
 */
@Entity
@Data
@Table(name = "demande_subvention_pc")
public class DemandeSubventionPc {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column
    private String numeroDossier;

    @Column
    private Integer matricule;

    private Date dateCreation;
    private int annee;
    private String dernierStatut;
    private String motif;
    private Date dateValidation;

    /* --- Adhérent, figé au dépôt --- */
    private String nomAdherent;
    private String prenomAdherent;
    private String actifRetraite;
    private LocalDate dateNaissance;
    private LocalDate dateRecrutement;
    private String situationFamille;
    private String genre;
    private Integer echelle;
    private String direction;
    private String lieuTravail;
    private String region;
    private String telephone;
    private String email;
    private String rib;

    @Column(columnDefinition = "NVARCHAR(MAX)")
    private String adresse;

    /* --- Enfant bénéficiaire --- */
    private Long enfantId;
    private String nomEnfant;
    private String prenomEnfant;
    private LocalDate dateNaissanceEnfant;
    private Integer ageEnfant;
    private String codeMassar;

    /* --- Prestation --- */
    private Double montant;
    private LocalDate dateRef;

    /* --- Pièces scannées --- */
    private String scanFacture;
    private String scanAttestationScolarite;

    /* --- Virement --- */
    private String refOv;
    private Double montantVire;

    @OneToMany(mappedBy = "demande", cascade = CascadeType.ALL)
    @JsonIgnoreProperties("demande")
    private List<HistoriqueDemandeSubventionPc> historique;

    @PrePersist
    public void prePersist() {
        dateCreation = new Date();
        dernierStatut = StatutSubventionPc.ENVOYE;
    }
}