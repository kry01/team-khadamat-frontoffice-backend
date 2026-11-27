package ma.gov.finances.fos.backendprestation.repository;

import ma.gov.finances.fos.backendprestation.model.HistoriqueDossierEstivageHorsEte;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface HistoriqueDossierEstivageHorsEteRepository extends JpaRepository<HistoriqueDossierEstivageHorsEte,Long> {
}
