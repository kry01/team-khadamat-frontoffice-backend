package ma.gov.finances.fos.backendprestation.model;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDate;

/**
 * Paramétrage de la prestation "Subvention achat PC/Tablette", par exercice.
 * Toutes les règles chiffrées de la spec (montant, budget, plafond de demandes,
 * période de dépôt, tranche d'âge) sont modifiables ici sans redéploiement.
 */
@Entity
@Data
@Table(name = "parametrage_subvention_pc")
public class ParametrageSubventionPc {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Exercice concerné, par exemple 2026. */
    @Column(unique = true)
    private Integer annee;

    private String libelle;

    /** Montant du don, en dirhams. */
    private Double montant;

   /* *//** Enveloppe budgétaire totale, en dirhams. *//*
    private Double budget;*/

    /** Nombre maximal de demandes acceptées pour l'exercice. */
    private Integer nbMaxDemandes;

    /** Nombre maximal de demandes par adhérent et par exercice. */
    private Integer nbMaxParAdherent;

    /** Période de dépôt. Une borne nulle signifie "pas de limite de ce côté". */
    private LocalDate dateDebut;
    private LocalDate dateFin;

    /** Tranche d'âge des enfants bénéficiaires, bornes incluses. */
    private Integer ageMin;
    private Integer ageMax;

    /** Date à laquelle l'âge des enfants est calculé. Si nulle, la date du jour. */
    private LocalDate dateReferenceCalcul;

    private String prefixe;
    private Long prochainNumero;

    /** Permet de fermer la prestation sans supprimer son paramétrage. */
    private boolean active = true;

    /** La période de dépôt est-elle ouverte à la date donnée ? */
    @Transient
    public boolean estOuverte(LocalDate jour) {
        if (!active) return false;
        if (dateDebut != null && jour.isBefore(dateDebut)) return false;
        return dateFin == null || !jour.isAfter(dateFin);
    }

    /** Date servant au calcul de l'âge des enfants. */
    @Transient
    public LocalDate dateCalculAge() {
        return dateReferenceCalcul != null ? dateReferenceCalcul : LocalDate.now();
    }
}