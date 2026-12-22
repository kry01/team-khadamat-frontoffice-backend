package ma.gov.finances.fos.backendprestation.pret.repository;

import ma.gov.finances.fos.backendprestation.pret.model.PretDemandeMotifRejet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PretDemandeMotifRejetRepository extends JpaRepository<PretDemandeMotifRejet, Long> {
    List<PretDemandeMotifRejet> findByRequestIdOrderByRecordedAtUtcDescIdDesc(Long requestId);
}
