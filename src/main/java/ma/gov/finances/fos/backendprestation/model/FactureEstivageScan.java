package ma.gov.finances.fos.backendprestation.model;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDate;

@Entity
@Data
@Table(name = "facture_estivage_scan")
public class FactureEstivageScan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dossier_id", nullable = false)
    private DossierEstivageEte dossier;

    private LocalDate dateEntree;
    private LocalDate dateDepart;

    private double montantTotal; // montant TOTAL de la facture, dans sa devise d'origine
    private String devise;       // code devise, ex: MAD, EUR, USD

    @Column(name = "taux_change", nullable = false)
    private Double tauxChange; // taux devise -> MAD, figé au moment de la soumission (historisation)

    @Column(name = "montant_par_nuitee", nullable = false)
    private Double montantParNuitee; // = montantTotal / nbNuits, dans la devise d'origine

    private int ordre;

    private Double montantRembourse; // montant/nuitée retenu pour le remboursement — TOUJOURS en DH
    private Long nbJoursRembourse;
    private Double totalRembourse; // montant total retenu pour le remboursement — TOUJOURS en DH

    private boolean valide = true;

    protected FactureEstivageScan() {
    }

    public FactureEstivageScan(DossierEstivageEte dossier, LocalDate dateEntree, LocalDate dateDepart,
                               double montantTotal, String devise, double tauxChange, double montantParNuitee,
                               int ordre) {
        this.dossier = dossier;
        this.dateEntree = dateEntree;
        this.dateDepart = dateDepart;
        this.montantTotal = montantTotal;
        this.devise = devise;
        this.tauxChange = tauxChange;
        this.montantParNuitee = montantParNuitee;
        this.ordre = ordre;
    }
}