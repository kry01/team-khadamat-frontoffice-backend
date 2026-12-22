package ma.gov.finances.fos.backendprestation.pret.service;

import ma.gov.finances.fos.backendprestation.model.Adherent;
import ma.gov.finances.fos.backendprestation.model.PositionAdherent;
import ma.gov.finances.fos.backendprestation.model.SituationAdherent;
import ma.gov.finances.fos.backendprestation.pret.model.PretPrestationVersion;
import ma.gov.finances.fos.backendprestation.repository.SituationAdherentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;

/**
 * Moteur de contrôle et de mise à jour de la Quotité Cessible (QC) de la prime
 * (basé directement sur SituationAdherent.quotiteCessible + règles RG_BiMen_01 à RG_BiMen_06 & Tableau 2).
 */
@Service
public class PretQuotiteService {

    /** Tableau 2 : Codes Position ouvrant droit au précompte sur prime (Direction <> DOUANES). */
    private static final Set<Long> PRIME_POSITIONS_ALL_SERVICES = Set.of(101L, 105L, 110L, 111L, 602L, 609L, 613L);
    /** Tableau 2 : Codes Position ouvrant droit au précompte sur prime uniquement si Direction <> DOUANES et service IN (FOS, FOSMEF). */
    private static final Set<Long> PRIME_POSITIONS_FOS_ONLY = Set.of(204L, 610L, 612L);
    private static final Set<String> FOS_SERVICES = Set.of("FOS", "FOSMEF");

    /** Statuts de demande qui libèrent la QC (Section 4 du document QC). */
    public static final Set<String> QC_RELEASING_STATUSES = Set.of(
            "BROUILLON", "REJETE", "REJETE_METIER", "CONFIRMATION_REJETEE",
            "DESISTE", "ANNULE", "SOLDE", "REMBOURSE_ANTICIPE"
    );

    public record QuotiteSnapshot(
            boolean eligiblePrecomptePrime,
            boolean quotiteAvailable,
            BigDecimal quotiteCessible
    ) {}

    private final SituationAdherentRepository situationRepo;

    public PretQuotiteService(SituationAdherentRepository situationRepo) {
        this.situationRepo = situationRepo;
    }

    /**
     * Tableau 2 : détermine si l'adhérent actif est soumis au précompte sur prime.
     * Utilise la table existante position_adherent (pos + prcteprime) et adherent (direction, service).
     */
    public boolean isEligiblePrecomptePrime(Adherent a, String population) {
        if (a == null || !"ACTIVE".equalsIgnoreCase(population)) {
            return false;
        }
        String dir = a.getDirection() != null ? a.getDirection().trim().toUpperCase(Locale.ROOT) : "";
        if ("DOUANES".equals(dir) || dir.contains("DOUANE")) {
            return false;
        }
        PositionAdherent pos = a.getPosition();
        if (pos == null) {
            // Adhérent actif sans position rattachée (ex. compte de test local) : soumis par défaut
            return true;
        }
        if (Boolean.FALSE.equals(pos.getPrcteprime())) {
            return false;
        }
        Long codePos = pos.getPos();
        if (codePos != null) {
            if (PRIME_POSITIONS_ALL_SERVICES.contains(codePos)) {
                return true;
            }
            if (PRIME_POSITIONS_FOS_ONLY.contains(codePos)) {
                String srv = a.getService() != null ? a.getService().trim().toUpperCase(Locale.ROOT) : "";
                return FOS_SERVICES.contains(srv);
            }
            return Boolean.TRUE.equals(pos.getPrcteprime());
        }
        return Boolean.TRUE.equals(pos.getPrcteprime());
    }

    /**
     * Lit la Quotité Cessible (QC) directement depuis SituationAdherent.quotiteCessible.
     */
    public QuotiteSnapshot computeQuotite(Adherent adherent, String population) {
        boolean eligiblePrime = isEligiblePrecomptePrime(adherent, population);
        if (!eligiblePrime) {
            return new QuotiteSnapshot(false, false, BigDecimal.ZERO);
        }

        SituationAdherent situation = (adherent != null && adherent.getMatricule() != null)
                ? situationRepo.findSituationAdherentByMatricule(adherent.getMatricule())
                : null;

        if (situation == null || situation.getQuotiteCessible() == null) {
            return new QuotiteSnapshot(true, false, BigDecimal.ZERO);
        }

        BigDecimal qc = BigDecimal.valueOf(situation.getQuotiteCessible()).setScale(2, RoundingMode.HALF_UP);
        return new QuotiteSnapshot(true, true, qc);
    }

    /**
     * Section 4 : Création de la demande de prêt sur prime -> QC = QC - Montant de l'échéance.
     */
    @Transactional
    public void deductQuotiteForRequest(
            Adherent adherent,
            String population,
            String repaymentMode,
            BigDecimal instalmentAmount
    ) {
        adjustQuotite(adherent, population, repaymentMode, instalmentAmount, true);
    }

    /**
     * Section 4 : Annulation / désistement / rejet / solde -> QC = QC + Montant de l'échéance.
     */
    @Transactional
    public void restoreQuotiteForRequest(
            Adherent adherent,
            String population,
            String repaymentMode,
            BigDecimal instalmentAmount
    ) {
        adjustQuotite(adherent, population, repaymentMode, instalmentAmount, false);
    }

    private void adjustQuotite(
            Adherent adherent,
            String population,
            String repaymentMode,
            BigDecimal instalmentAmount,
            boolean deduct
    ) {
        if (!isEligiblePrecomptePrime(adherent, population)) {
            return;
        }
        if (!"PRIME".equalsIgnoreCase(repaymentMode) || instalmentAmount == null || instalmentAmount.signum() <= 0) {
            return;
        }
        if (adherent == null || adherent.getMatricule() == null) {
            return;
        }
        SituationAdherent situation = situationRepo.findSituationAdherentByMatricule(adherent.getMatricule());
        if (situation == null || situation.getQuotiteCessible() == null) {
            return;
        }
        BigDecimal current = BigDecimal.valueOf(situation.getQuotiteCessible());
        BigDecimal updated = (deduct ? current.subtract(instalmentAmount) : current.add(instalmentAmount))
                .setScale(2, RoundingMode.HALF_UP);
        situation.setQuotiteCessible(updated.doubleValue());
        situationRepo.save(situation);
    }

    /**
     * RG_BiMen_01, RG_BiMen_02, RG_BiMen_03, RG_BiMen_04 :
     * Calcule la date de la 1ère échéance bimestrielle sur prime selon la coupure du 21 du mois,
     * puis applique le décalage configurable n (primeFirstDueShift) si le mode de traitement est MANUAL.
     */
    public static LocalDate computeFirstPrimeDueDate(LocalDate requestDate, PretPrestationVersion version) {
        int shift = 0;
        if (version != null) {
            String procMode = version.getProcessingMode() != null
                    ? version.getProcessingMode().trim().toUpperCase(Locale.ROOT)
                    : "MANUAL";
            if (!"AUTOMATIC".equals(procMode) && version.getPrimeFirstDueShift() != null && version.getPrimeFirstDueShift() > 0) {
                shift = version.getPrimeFirstDueShift();
            }
        }
        return computeFirstPrimeDueDate(requestDate, shift);
    }

    public static LocalDate computeFirstPrimeDueDate(LocalDate requestDate, int manualShift) {
        int y = requestDate.getYear();
        int m = requestDate.getMonthValue();
        int d = requestDate.getDayOfMonth();
        LocalDate base;
        if (m == 1 && d <= 21) {
            base = LocalDate.of(y, 2, 1);
        } else if ((m == 1 && d >= 22) || m == 2 || (m == 3 && d <= 21)) {
            base = LocalDate.of(y, 4, 1);
        } else if ((m == 3 && d >= 22) || m == 4 || (m == 5 && d <= 21)) {
            base = LocalDate.of(y, 6, 1);
        } else if ((m == 5 && d >= 22) || m == 6 || (m == 7 && d <= 21)) {
            base = LocalDate.of(y, 8, 1);
        } else if ((m == 7 && d >= 22) || m == 8 || (m == 9 && d <= 21)) {
            base = LocalDate.of(y, 10, 1);
        } else if ((m == 9 && d >= 22) || m == 10 || (m == 11 && d <= 21)) {
            base = LocalDate.of(y, 12, 1);
        } else {
            // 22 novembre au 31 décembre -> Février année suivante
            base = LocalDate.of(y + 1, 2, 1);
        }
        int shift = Math.max(0, manualShift);
        if (shift > 0) {
            base = base.plusMonths(shift * 2L);
        }
        return base.withDayOfMonth(base.lengthOfMonth());
    }

    /**
     * RG_BiMen_05 & RG_BiMen_06 :
     * Calcule le nombre maximal d'échéances bimestrielles sur prime autorisées avant la date_retraite.
     * La dernière prime bimestrielle précédant date_retraite n'est PAS comptabilisée.
     */
    public static Integer computeMaxPrimeInstalmentsBeforeRetirement(LocalDate firstDueDate, LocalDate dateRetraite) {
        if (firstDueDate == null || dateRetraite == null) {
            return null;
        }
        int countBefore = 0;
        LocalDate cur = firstDueDate;
        while (cur.isBefore(dateRetraite) && countBefore < 600) {
            countBefore++;
            cur = cur.plusMonths(2);
            cur = cur.withDayOfMonth(cur.lengthOfMonth());
        }
        // Exclure la dernière prime précédant la date de retraite
        return Math.max(0, countBefore - 1);
    }

    public static String normalizeTwoDigit(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String clean = raw.trim().toUpperCase(Locale.ROOT);
        if (clean.contains("HE") || clean.contains("HC") || clean.contains("HORS")) {
            return "12";
        }
        String digits = clean.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            return fallback;
        }
        return digits.length() == 1 ? "0" + digits : digits;
    }
}
