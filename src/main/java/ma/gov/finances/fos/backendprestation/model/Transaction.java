package ma.gov.finances.fos.backendprestation.model;

import jakarta.persistence.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Data
@Table(name = "paiement_transaction")
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String idCommande;

    private String matricule;
    private String numeroDossier;
    private String reservationId;
    private String nomPrenom;
    private String email;

    @Column(nullable = false)
    private BigDecimal montant;

    @Column(length = 1024)
    private String hash;

    // ===== RÉSULTAT PAIEMENT =====
    @Column(nullable = false)
    private String statut = "En cours";
    private String responseCode;
    private String authCode;

    @Column(name = "date_creation", updatable = false)
    private LocalDateTime dateCreation;
    @Column
    private String typeReservation = "ETE"; // ETE, HORS_ETE
    @Column(name = "date_maj_statut_retour_cmi")
    private LocalDateTime dateMajStatutRetourCMI;

    @PrePersist
    protected void onCreate() {
        this.dateCreation = LocalDateTime.now();
        this.dateMajStatutRetourCMI = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.dateMajStatutRetourCMI = LocalDateTime.now();
    }



}