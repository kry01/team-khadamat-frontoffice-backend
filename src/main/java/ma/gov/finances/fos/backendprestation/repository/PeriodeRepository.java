package ma.gov.finances.fos.backendprestation.repository;

import ma.gov.finances.fos.backendprestation.model.Periode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PeriodeRepository extends JpaRepository<Periode,Long> {

    @Query("SELECT p FROM Periode p " +
            "WHERE p.typeLogement = :typeLogement " +
            "AND YEAR(p.dateEntree) = :annee")
    List<Periode> findPeriodesByTypeLogementAndDateEntree(
            @Param("typeLogement") String typeLogement,
            @Param("annee") Integer annee);}
