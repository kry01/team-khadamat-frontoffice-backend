package ma.gov.finances.fos.backendprestation.model;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDate;
import java.time.Period;

/**
 * Enfant rattaché à un adhérent.
 * ATTENTION : cette entité n'existait pas dans le projet. Si les enfants sont
 * déjà gérés par auth-service, supprimer cette classe et alimenter
 * EnfantSubventionDTO via AuthServiceClient à la place.
 */
@Entity
@Data
@Table(name = "enfant")
public class Enfant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Matricule de l'adhérent parent (même clé fonctionnelle que Adherent.matricule). */
    @Column
    private Integer matricule;

    private String nom;
    private String prenom;
    private LocalDate dateNaissance;
    private String genre;

    /** Âge révolu à la date de référence de la prestation. */
    @Transient
    public int ageA(LocalDate reference) {
        if (dateNaissance == null || reference == null) return 0;
        return Period.between(dateNaissance, reference).getYears();
    }
}