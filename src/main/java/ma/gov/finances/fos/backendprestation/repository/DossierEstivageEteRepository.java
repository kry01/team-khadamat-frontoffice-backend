package ma.gov.finances.fos.backendprestation.repository;

import ma.gov.finances.fos.backendprestation.model.DossierEstivageEte;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DossierEstivageEteRepository extends JpaRepository<DossierEstivageEte,Long> {

    List<DossierEstivageEte> findDossierEstivageEtesByMatricule(Integer matricule);

    boolean existsByNumeroDossier(String numeroDossier);

    List<DossierEstivageEte> findByAnneeAndDernierStatutIn(int annee,List<String> statuts);

    @Query("SELECT DISTINCT d FROM DossierEstivageEte d " +
            "JOIN d.choix c " +
            "WHERE d.annee = :annee " +
            "AND c.centre.id = :centreId " +
            "AND c.statut = 'SELECTIONNE' " +
            "ORDER BY d.score DESC")
    List<DossierEstivageEte> findByAnneeAndCentreSelectionne(@Param("annee") int annee, @Param("centreId") Long centreId);

    @Query("SELECT d FROM DossierEstivageEte d JOIN d.choix c WHERE c.facture.id = :factureId AND d.annee = :annee AND c.statut = 'SELECTIONNE' ORDER BY d.score DESC")
    List<DossierEstivageEte> findByAnneeAndFactureId(@Param("annee") int annee, @Param("factureId") Long factureId);

    List<DossierEstivageEte> findByAnneeAndIdNotInAndDernierStatutIn(int annee, List<Long> idsTraites, List<String> list);

    List<DossierEstivageEte> findByAnneeAndIdNotInAndDernierStatutNotIn(int annee, List<Long> idsTraites, List<String> list);


    List<DossierEstivageEte> findByRefOv(String ref);

    DossierEstivageEte findDossierEstivageEteByNumeroDossier(String numero);

    @Query("SELECT d FROM DossierEstivageEte d LEFT JOIN FETCH d.choix c LEFT JOIN FETCH c.centre LEFT JOIN FETCH c.facture WHERE d.id = :id")
    Optional<DossierEstivageEte> findByIdWithChoix(@Param("id") Long id);


        @Query("SELECT d FROM DossierEstivageEte d WHERE d.dernierStatut IN :statuts " +
                "AND (d.emailResultatEnvoye = false OR d.emailResultatEnvoye IS NULL)")
        List<DossierEstivageEte> findDossiersAEnvoyer(@Param("statuts") List<String> statuts);

}
