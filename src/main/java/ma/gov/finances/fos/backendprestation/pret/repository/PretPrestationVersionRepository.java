package ma.gov.finances.fos.backendprestation.pret.repository;

import jakarta.persistence.LockModeType;
import ma.gov.finances.fos.backendprestation.pret.model.PretPrestationVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PretPrestationVersionRepository extends JpaRepository<PretPrestationVersion, Long> {
    List<PretPrestationVersion> findByPrestationIdAndStatusOrderByIdDesc(Long prestationId, String status);
    List<PretPrestationVersion> findByPrestationIdOrderByIdDesc(Long prestationId);
    Optional<PretPrestationVersion> findByIdAndStatus(Long id, String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM PretPrestationVersion v WHERE v.id = :id AND v.status = :status")
    Optional<PretPrestationVersion> findByIdAndStatusForUpdate(@Param("id") Long id, @Param("status") String status);
}
