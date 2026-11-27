package ma.gov.finances.fos.backendprestation.repository;

import ma.gov.finances.fos.backendprestation.model.Vacance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface VacanceRepository extends JpaRepository<Vacance, Long> {
    List<Vacance> findByDateFinGreaterThanEqual(LocalDate date); // pour ne récupérer que les périodes utiles
}