package ma.gov.finances.fos.backendprestation.repository;

import ma.gov.finances.fos.backendprestation.model.ParametrageSubventionPc;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ParametrageSubventionPcRepository
        extends JpaRepository<ParametrageSubventionPc, Long> {

    /** Paramétrage d'un exercice donné. Utilisé par parametrageCourant(). */
    Optional<ParametrageSubventionPc> findByAnnee(Integer annee);

    /** Exercices ouverts, du plus récent au plus ancien. */
    List<ParametrageSubventionPc> findByActiveTrueOrderByAnneeDesc();
}