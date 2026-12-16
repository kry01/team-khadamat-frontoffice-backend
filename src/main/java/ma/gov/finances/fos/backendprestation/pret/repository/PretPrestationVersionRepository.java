package ma.gov.finances.fos.backendprestation.pret.repository;

import ma.gov.finances.fos.backendprestation.pret.model.PretPrestationVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PretPrestationVersionRepository extends JpaRepository<PretPrestationVersion, Long> {
    List<PretPrestationVersion> findByPrestationIdAndStatusOrderByIdDesc(Long prestationId, String status);
    List<PretPrestationVersion> findByPrestationIdOrderByIdDesc(Long prestationId);
    Optional<PretPrestationVersion> findByIdAndStatus(Long id, String status);
}
