package ma.gov.finances.fos.backendprestation.repository;

import ma.gov.finances.fos.backendprestation.model.DemandeSubventionPc;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface DemandeSubventionPcRepository extends JpaRepository<DemandeSubventionPc, Long> {

    /** Suivi des demandes de l'adhérent (étape 9 du parcours). */
    List<DemandeSubventionPc> findByMatricule(Integer matricule);

    /** Contrôle du nombre de demandes par adhérent et par exercice. */
    List<DemandeSubventionPc> findByMatriculeAndAnnee(Integer matricule, int annee);

    /** Sert aux drapeaux "déjà bénéficiaire" et "demande en cours". */
    List<DemandeSubventionPc> findByEnfantId(Long enfantId);

    Optional<DemandeSubventionPc> findByNumeroDossier(String numeroDossier);

    /** Compteur du plafond de demandes : les demandes rejetées ne comptent pas. */
    long countByAnneeAndDernierStatutNot(int annee, String statut);

    long countByAnnee(int annee);

    /** Consultation back-office par statut (annexe 2). */
    List<DemandeSubventionPc> findByAnneeAndDernierStatut(int annee, String dernierStatut);

    /** Recherche multicritères simplifiée pour le back-office. */
    @Query("""
            select d from DemandeSubventionPc d
            where d.annee = :annee
              and (:statut is null or d.dernierStatut = :statut)
              and (:matricule is null or d.matricule = :matricule)
            order by d.dateCreation desc
            """)
    List<DemandeSubventionPc> rechercher(int annee, String statut, Integer matricule);

    boolean existsByNumeroDossier(String numeroDossier);
}