package ma.gov.finances.fos.backendprestation.pret.repository;

import ma.gov.finances.fos.backendprestation.pret.model.PretParametrePrestation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PretParametrePrestationRepository extends JpaRepository<PretParametrePrestation, Long> {
    List<PretParametrePrestation> findByVersionIdAndActiveTrueOrderByDisplayOrderAscIdAsc(Long versionId);
}
