package ma.gov.finances.fos.backendprestation.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/**
 * Reconstruit à partir de son usage dans ScanDocumentEstivageServiceImpl et dans le payload frontend.
 * Si votre DTO existant utilise Lombok (@Data/@Getter/@Setter), remplacez les accesseurs manuels
 * ci-dessous par les annotations correspondantes — seuls les champs montantParNuitee -> montantTotal
 * et l'ajout de "devise" changent réellement.
 */
@Setter
@Getter
public class FactureEstivageScanDTO {

    private Long id;
    private LocalDate dateEntree;
    private LocalDate dateDepart;
    private double montantTotal; // montant TOTAL de la facture, saisi par l'adhérent
    private String devise;       // code devise, ex: MAD, EUR, USD
    private boolean valide;
    private Double montantParNuitee; // = montantTotal / nbNuits, dans la devise d'origine
    private Double tauxChange; // taux devise -> MAD, figé au moment de la soumission (historisation)
    private Double montantRembourse;
    private Long nbJoursRembourse;

    /**
     * Le nombre de nuitées et le montant/nuitée ne sont plus saisis : ils sont dérivés
     * du montant total déclaré et des dates du séjour.
     */
    public long getNbNuits() {
        if (dateEntree == null || dateDepart == null) return 0;
        long nuits = java.time.temporal.ChronoUnit.DAYS.between(dateEntree, dateDepart);
        return Math.max(nuits, 0);
    }

    public double getMontantParNuitee() {
        long nbNuits = getNbNuits();
        return nbNuits > 0 ? montantTotal / nbNuits : 0.0;
    }

    public boolean estValide() {
        return dateEntree != null
                && dateDepart != null
                && dateDepart.isAfter(dateEntree)
                && montantTotal > 0
                && devise != null && !devise.isBlank();
    }
}
