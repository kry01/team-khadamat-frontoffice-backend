package ma.gov.finances.fos.backendprestation.repository;

import ma.gov.finances.fos.backendprestation.model.ReservationHorsEte;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;
import java.util.Date;
import java.util.List;
import java.util.Optional;

@Repository
public interface ReservationHorsEteRepository extends JpaRepository<ReservationHorsEte, Long> {

    // Récupérer les réservations par dossier
    List<ReservationHorsEte> findByDossierId(Long dossierId);

    // Récupérer les réservations par appartement
    List<ReservationHorsEte> findByAppartementId(Long appartementId);

    // Vérifier la disponibilité pour des dates données
    @Query("SELECT COUNT(r) FROM ReservationHorsEte r " +
            "WHERE r.appartementId = :appartementId " +
            "AND r.statut IN ('EN_ATTENTE', 'EN_COURS', 'PAYEE', 'BLOQUEE') " +
            "AND r.dateEntree < :dateDepart AND r.dateDepart > :dateEntree")
    Long countReservationsOverlapping(
            @Param("appartementId") Long appartementId,
            @Param("dateEntree") Date dateEntree,
            @Param("dateDepart") Date dateDepart
    );

    // Récupérer avec verrou pour mise à jour
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ReservationHorsEte r WHERE r.id = :id")
    Optional<ReservationHorsEte> findByIdWithLock(@Param("id") Long id);

    // Récupérer les réservations payées par centre
    @Query("SELECT r FROM ReservationHorsEte r " +
            "JOIN DossierEstivageHorsEte d ON r.dossierId = d.id " +
            "WHERE d.centreId = :centreId AND r.statut = 'PAYEE'")
    List<ReservationHorsEte> findPayeesByCentreId(@Param("centreId") Long centreId);

    // Récupérer les réservations par statut
    List<ReservationHorsEte> findByStatut(ReservationHorsEte.StatutReservation statut);

    // Vérifier si un appartement est disponible
    default boolean isAppartementDisponible(Long appartementId, Date dateEntree, Date dateDepart) {
        Long count = countReservationsOverlapping(appartementId, dateEntree, dateDepart);
        return count == 0;
    }
}