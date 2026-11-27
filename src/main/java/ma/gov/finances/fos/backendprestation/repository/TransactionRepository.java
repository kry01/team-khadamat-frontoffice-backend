package ma.gov.finances.fos.backendprestation.repository;


import ma.gov.finances.fos.backendprestation.model.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    Optional<Transaction> findByIdCommande(String idCommande);

    boolean existsByIdCommande(String idCommande);
    List<Transaction> findByStatutAndDateCreationBefore(String enCours, LocalDateTime limite);
    Transaction findTransactionByReservationIdAndStatut(String reservationId, String statut);

    boolean existsByReservationIdAndTypeReservationAndStatut(String reservationId, String typeReservation, String payée);
}