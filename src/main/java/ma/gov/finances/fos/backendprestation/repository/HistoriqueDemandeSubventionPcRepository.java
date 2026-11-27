package ma.gov.finances.fos.backendprestation.repository;

import ma.gov.finances.fos.backendprestation.model.HistoriqueDemandeSubventionPc;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HistoriqueDemandeSubventionPcRepository
        extends JpaRepository<HistoriqueDemandeSubventionPc, Long> {

    List<HistoriqueDemandeSubventionPc> findByDemandeIdOrderByDateActionDesc(Long demandeId);
}