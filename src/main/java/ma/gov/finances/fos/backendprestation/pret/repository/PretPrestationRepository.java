package ma.gov.finances.fos.backendprestation.pret.repository;

import ma.gov.finances.fos.backendprestation.pret.model.PretPrestation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PretPrestationRepository extends JpaRepository<PretPrestation, Long> {
    List<PretPrestation> findByActiveTrueOrderByDisplayOrderAscIdAsc();
    List<PretPrestation> findAllByOrderByDisplayOrderAscIdAsc();
}
