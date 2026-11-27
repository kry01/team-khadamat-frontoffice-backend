package ma.gov.finances.fos.backendprestation.repository;

import ma.gov.finances.fos.backendprestation.model.DossierEstivageHorsEte;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DossierEstivageHorsEteRepository extends JpaRepository<DossierEstivageHorsEte, Long> {
    DossierEstivageHorsEte findDossierEstivageHorsEteByNumeroDossier(String numero);


    List<DossierEstivageHorsEte> findDossierEstivageHorsEtesByMatricule(Integer matricule);
}
