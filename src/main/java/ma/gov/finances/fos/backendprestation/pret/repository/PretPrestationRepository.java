package ma.gov.finances.fos.backendprestation.pret.repository;

import jakarta.persistence.LockModeType;
import ma.gov.finances.fos.backendprestation.pret.model.PretPrestation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PretPrestationRepository extends JpaRepository<PretPrestation, Long> {
    List<PretPrestation> findByActiveTrueOrderByDisplayOrderAscIdAsc();
    List<PretPrestation> findAllByOrderByDisplayOrderAscIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PretPrestation p WHERE p.id = :id")
    Optional<PretPrestation> findByIdForUpdate(@Param("id") Long id);
}
