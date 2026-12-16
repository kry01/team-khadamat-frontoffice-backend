package ma.gov.finances.fos.backendprestation.pret.service;

import ma.gov.finances.fos.backendprestation.model.Adherent;
import ma.gov.finances.fos.backendprestation.model.PositionAdherent;
import ma.gov.finances.fos.backendprestation.model.SituationAdherent;
import ma.gov.finances.fos.backendprestation.pret.dto.PretFrontofficeDtos.*;
import ma.gov.finances.fos.backendprestation.pret.exception.PretFrontofficeException;
import ma.gov.finances.fos.backendprestation.pret.model.*;
import ma.gov.finances.fos.backendprestation.repository.AdherentRepository;
import ma.gov.finances.fos.backendprestation.repository.SituationAdherentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.util.*;

/**
 * Dynamic eligibility & formula resolution engine for Front-Office Prêts & Dons.
 * Strictly read-only on Adherent / PositionAdherent / SituationAdherent tables.
 */
@Service
public class PretEligibilityService {

    private static final ZoneId CASABLANCA = ZoneId.of("Africa/Casablanca");
    private static final Set<String> NON_COUNTING_STATUSES = Set.of(
            "BROUILLON", "REJETE", "REJETE_METIER", "CONFIRMATION_REJETEE", "DESISTE", "ANNULE"
    );

    private final AdherentRepository adherentRepository;
    private final SituationAdherentRepository situationRepository;

    public PretEligibilityService(
            AdherentRepository adherentRepository,
            SituationAdherentRepository situationRepository
    ) {
        this.adherentRepository = adherentRepository;
        this.situationRepository = situationRepository;
    }

    public record MemberContext(
            Adherent adherent,
            SituationAdherent situation,
            String population,   // ACTIVE | RETIRED
            Integer grade,       // 1..12 (12 = HE)
            boolean hasImpayes,
            MemberProfileDto profileDto
    ) {}

    public MemberContext loadMemberContext(Integer matricule) {
        if (matricule == null) {
            throw new PretFrontofficeException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Session adhérent introuvable.");
        }
        Adherent adherent = adherentRepository.findAdherentByMatricule(matricule);
        if (adherent == null) {
            throw new PretFrontofficeException(HttpStatus.NOT_FOUND, "ADHERENT_NOT_FOUND",
                    "Aucun profil adhérent trouvé pour le matricule " + matricule + ".");
        }
        SituationAdherent situation = situationRepository.findSituationAdherentByMatricule(matricule);

        String population = resolvePopulation(adherent);
        Integer grade = parseGrade(adherent.getEchelle());
        boolean hasImpayes = computeHasImpayes(situation);

        String fullName = buildFullName(adherent);
        String fullNameAr = buildFullNameAr(adherent);
        String gradeLabel = grade == null
                ? (adherent.getEchelle() != null ? adherent.getEchelle() : "Non renseignée")
                : (grade >= 12 ? "Hors échelle (HE)" : "Échelle " + grade);

        MemberProfileDto profile = new MemberProfileDto(
                adherent.getId(),
                adherent.getMatricule(),
                fullName,
                fullNameAr,
                adherent.getCin(),
                adherent.getEmail(),
                adherent.getGsm(),
                adherent.getAdresse(),
                adherent.getRib(),
                adherent.getStatut_rib(),
                population,
                grade,
                adherent.getEchelle(),
                gradeLabel,
                adherent.getDirection(),
                adherent.getGenre(),
                adherent.getSituation_famille(),
                adherent.getDate_naissance(),
                adherent.getDate_adhesion(),
                adherent.getDate_retraite(),
                hasImpayes,
                situation != null ? situation.getNbrEnfants() : null
        );

        return new MemberContext(adherent, situation, population, grade, hasImpayes, profile);
    }

    public boolean matchesApplicability(String condition, String population, String benefitKind) {
        String c = condition == null || condition.isBlank() ? "ALL" : condition.trim().toUpperCase(Locale.ROOT);
        return switch (c) {
            case "ALL" -> true;
            case "ACTIVE" -> "ACTIVE".equalsIgnoreCase(population);
            case "RETIRED" -> "RETIRED".equalsIgnoreCase(population);
            case "PRET_ONLY" -> "PRET".equalsIgnoreCase(benefitKind);
            case "DON_ONLY" -> "DON".equalsIgnoreCase(benefitKind);
            default -> true;
        };
    }

    /**
     * Automatically resolves the applicable amount/benefit formula from the member's logged-in profile (population + grade).
     * Never relies on user-entered grade.
     */
    public ResolvedFormulaDto resolveFormula(
            PretPrestationVersion version,
            List<PretPlageMontant> ranges,
            MemberContext member
    ) {
        if (ranges == null || ranges.isEmpty()) {
            return null;
        }
        String versionNature = defaultUpper(version.getNature(), "PRET");
        PretPlageMontant matched = null;

        for (PretPlageMontant r : ranges) {
            String pop = defaultUpper(r.getBeneficiaryType(), "ALL");
            boolean popOk = "ALL".equals(pop) || pop.equalsIgnoreCase(member.population());
            if (!popOk) continue;

            boolean hasGradeBounds = r.getMinGrade() != null || r.getMaxGrade() != null;
            if (hasGradeBounds) {
                if (member.grade() == null) continue;
                if (r.getMinGrade() != null && member.grade() < r.getMinGrade()) continue;
                if (r.getMaxGrade() != null && member.grade() > r.getMaxGrade()) continue;
            }
            matched = r;
            break;
        }

        if (matched == null) {
            return null;
        }

        String benefitKind = "DON".equals(versionNature)
                ? "DON"
                : "PRET".equals(versionNature)
                ? "PRET"
                : defaultUpper(matched.getBenefitKind(), "PRET");

        String rawCalcMode = defaultUpper(matched.getCalculationMode(), "DON".equals(benefitKind) ? "FIXED" : "RANGE");
        String calcMode = ("DON".equals(benefitKind) && "RANGE".equals(rawCalcMode)) ? "FIXED" : rawCalcMode;

        return new ResolvedFormulaDto(
                matched.getId(),
                matched.getLabel(),
                matched.getLabelAr(),
                benefitKind,
                defaultUpper(matched.getBeneficiaryType(), "ALL"),
                calcMode,
                matched.getMinAmount(),
                matched.getMaxAmount(),
                matched.getStepAmount(),
                matched.getPercentageRate(),
                "DON".equals(benefitKind) ? null : matched.getMaxYears(),
                "DON".equals(benefitKind) ? null : matched.getMaxMonths(),
                matched.getAllocatedPlaces(),
                matched.getAllocatedBudget()
        );
    }

    public EligibilityResultDto evaluateEligibility(
            PretPrestationVersion version,
            List<PretPlageMontant> allRanges,
            ResolvedFormulaDto resolvedFormula,
            MemberContext member,
            List<PretRegleEligibilite> activeRules,
            List<PretDemande> memberRequestsForPrestation,
            List<PretDemande> allMemberRequests,
            Set<String> finalWorkflowStates,
            Integer requestedDurationYears
    ) {
        LocalDate today = LocalDate.now(CASABLANCA);
        List<EligibilityRuleEvalDto> evaluations = new ArrayList<>();
        List<String> blockingFr = new ArrayList<>();
        List<String> blockingAr = new ArrayList<>();

        // 1. Campaign date window check
        if (version.getStartDate() != null && today.isBefore(version.getStartDate())) {
            String fr = "La campagne ouvrira le " + version.getStartDate() + ".";
            String ar = "ستفتح الحملة بتاريخ " + version.getStartDate() + ".";
            blockingFr.add(fr);
            blockingAr.add(ar);
            evaluations.add(new EligibilityRuleEvalDto(
                    null, "CAMPAIGN_WINDOW", "CAMPAIGN_WINDOW",
                    "Période d’ouverture de la campagne", "فترة فتح الحملة",
                    false, "BLOQUANT", today.toString(), fr, ar
            ));
        } else if (version.getEndDate() != null && today.isAfter(version.getEndDate())) {
            String fr = "La campagne est clôturée depuis le " + version.getEndDate() + ".";
            String ar = "انتهت الحملة بتاريخ " + version.getEndDate() + ".";
            blockingFr.add(fr);
            blockingAr.add(ar);
            evaluations.add(new EligibilityRuleEvalDto(
                    null, "CAMPAIGN_WINDOW", "CAMPAIGN_WINDOW",
                    "Période d’ouverture de la campagne", "فترة فتح الحملة",
                    false, "BLOQUANT", today.toString(), fr, ar
            ));
        }

        // 2. Formula matching check (if formulas are defined but none matches member's grade/population)
        if (allRanges != null && !allRanges.isEmpty() && resolvedFormula == null) {
            String fr = "Aucune formule de cette prestation ne correspond à votre profil ("
                    + ("RETIRED".equals(member.population()) ? "Retraité" : "Actif")
                    + ", " + member.profileDto().gradeLabel() + ").";
            String ar = "لا توجد صيغة مطابقة لوضعيتكم الإدارية أو سلمكم الحالي.";
            blockingFr.add(fr);
            blockingAr.add(ar);
            evaluations.add(new EligibilityRuleEvalDto(
                    null, "FORMULA_MATCH", "FORMULA_MATCH",
                    "Correspondance échelle / statut", "مطابقة السلم والوضعية",
                    false, "BLOQUANT", member.profileDto().gradeLabel(), fr, ar
            ));
        }

        String benefitKind = resolvedFormula != null
                ? resolvedFormula.benefitKind()
                : defaultUpper(version.getNature(), "PRET");

        // 3. Evaluate all configured active eligibility rules matching population & benefitKind
        for (PretRegleEligibilite rule : activeRules) {
            if (!matchesApplicability(rule.getTargetPopulation(), member.population(), benefitKind)) {
                continue;
            }
            RuleCheck check = evaluateSingleRule(
                    rule, member, memberRequestsForPrestation, allMemberRequests,
                    finalWorkflowStates, requestedDurationYears, today
            );
            String effect = defaultUpper(rule.getEffect(), "BLOQUANT");
            String failFr = rule.getFailureMessage() != null && !rule.getFailureMessage().isBlank()
                    ? rule.getFailureMessage()
                    : rule.getLabel();
            String failAr = rule.getFailureMessageAr() != null && !rule.getFailureMessageAr().isBlank()
                    ? rule.getFailureMessageAr()
                    : (rule.getLabelAr() != null ? rule.getLabelAr() : failFr);

            evaluations.add(new EligibilityRuleEvalDto(
                    rule.getId(),
                    rule.getCode(),
                    rule.getRuleType(),
                    rule.getLabel(),
                    rule.getLabelAr(),
                    check.passed(),
                    effect,
                    check.examinedValue(),
                    check.passed() ? null : failFr,
                    check.passed() ? null : failAr
            ));

            if (!check.passed() && "BLOQUANT".equals(effect)) {
                blockingFr.add(failFr);
                blockingAr.add(failAr);
            }
        }

        return new EligibilityResultDto(
                blockingFr.isEmpty(),
                blockingFr,
                blockingAr,
                evaluations
        );
    }

    private record RuleCheck(boolean passed, String examinedValue) {}

    private RuleCheck evaluateSingleRule(
            PretRegleEligibilite rule,
            MemberContext member,
            List<PretDemande> samePrestationRequests,
            List<PretDemande> allMemberRequests,
            Set<String> finalWorkflowStates,
            Integer requestedDurationYears,
            LocalDate today
    ) {
        Adherent a = member.adherent();
        SituationAdherent sit = member.situation();
        String type = defaultUpper(rule.getRuleType(), "");
        String ref = rule.getReferenceValue() != null ? rule.getReferenceValue().trim() : "";

        return switch (type) {
            case "MEMBER_STATUS_REGULAR" -> {
                boolean notDouanes = a.getDirection() == null || !a.getDirection().trim().equalsIgnoreCase("Douanes");
                boolean hasAccess = a.getADroitAaccesAprestation() == null || Boolean.TRUE.equals(a.getADroitAaccesAprestation());
                boolean posDroit = a.getPosition() == null || a.getPosition().isDroit();
                boolean popMatches = true;
                if ("ACTIVE".equalsIgnoreCase(ref)) popMatches = "ACTIVE".equals(member.population());
                else if ("RETIRED".equalsIgnoreCase(ref)) popMatches = "RETIRED".equals(member.population());

                boolean ok = notDouanes && hasAccess && posDroit && popMatches;
                String val = "statut=" + member.population()
                        + (a.getDirection() != null ? ", dir=" + a.getDirection() : "");
                yield new RuleCheck(ok, val);
            }
            case "FINANCIAL_SITUATION_REGULAR" -> {
                Set<String> checks = new LinkedHashSet<>();
                if (ref.isEmpty() || "ALL".equalsIgnoreCase(ref)) {
                    checks.addAll(List.of(
                            "impayes_cotisation",
                            "impayes_prets_sur_prime",
                            "impayes_pret_sur_salaire",
                            "releve",
                            "reste_karia"
                    ));
                } else {
                    for (String token : ref.split(",")) {
                        String t = token.trim().toLowerCase(Locale.ROOT);
                        if (!t.isEmpty()) checks.add(t);
                    }
                }
                if (checks.isEmpty()) {
                    yield new RuleCheck(true, "Aucun contrôle d’impayé activé");
                }
                List<String> violations = new ArrayList<>();
                if (sit != null) {
                    if (checks.contains("impayes_cotisation") && sit.getImpayesCotisation() > 0.001) {
                        violations.add("impayes_cotisation=" + sit.getImpayesCotisation() + " DH");
                    }
                    if (checks.contains("impayes_prets_sur_prime") && sit.getImpayesPretsSurPrime() > 0.001) {
                        violations.add("impayes_prets_sur_prime=" + sit.getImpayesPretsSurPrime() + " DH");
                    }
                    if (checks.contains("impayes_pret_sur_salaire") && sit.getImpayesPretSurSalaire() > 0.001) {
                        violations.add("impayes_pret_sur_salaire=" + sit.getImpayesPretSurSalaire() + " DH");
                    }
                    if (checks.contains("releve") && sit.getReleve() > 0.001) {
                        violations.add("releve=" + sit.getReleve() + " DH");
                    }
                    if (checks.contains("reste_karia") && sit.getResteKaria() > 0.001) {
                        violations.add("reste_karia=" + sit.getResteKaria() + " DH");
                    }
                }
                boolean ok = violations.isEmpty();
                String val = ok
                        ? "Situation financière régulière (" + checks.size() + " contrôle(s) = 0)"
                        : "Impayés détectés : " + String.join(", ", violations);
                yield new RuleCheck(ok, val);
            }
            case "SENIORITY_MIN_YEARS" -> {
                int requiredYears = parseIntOr(ref, 0);
                LocalDate baseDate = a.getDate_adhesion() != null
                        ? a.getDate_adhesion()
                        : (a.getDate_recrutement() != null ? a.getDate_recrutement() : a.getDate_entree());
                if (baseDate == null) {
                    yield new RuleCheck(false, "Date d’adhésion non renseignée");
                }
                int years = Period.between(baseDate, today).getYears();
                yield new RuleCheck(years >= requiredYears, years + " ans (requis >= " + requiredYears + ")");
            }
            case "VERIFIED_RIB_REQUIRED" -> {
                if ("false".equalsIgnoreCase(ref)) yield new RuleCheck(true, "Optionnel");
                String rib = a.getRib() != null ? a.getRib().replaceAll("\\s+", "") : "";
                boolean ok = rib.length() >= 16;
                yield new RuleCheck(ok, ok ? "RIB renseigné" : "RIB manquant ou incomplet");
            }
            case "CONTACT_COMPLETE" -> {
                if ("false".equalsIgnoreCase(ref)) yield new RuleCheck(true, "Optionnel");
                boolean ok = notBlank(a.getEmail()) && notBlank(a.getGsm()) && notBlank(a.getAdresse());
                yield new RuleCheck(ok, ok ? "Coordonnées complètes" : "E-mail, GSM ou adresse manquant");
            }
            case "NO_ACTIVE_REQUEST" -> {
                if ("false".equalsIgnoreCase(ref)) yield new RuleCheck(true, "Autorisé");
                long openCount = samePrestationRequests.stream()
                        .filter(d -> !isFinalOrClosed(d.getStatus(), finalWorkflowStates))
                        .count();
                yield new RuleCheck(openCount == 0, openCount + " demande(s) en cours");
            }
            case "MAX_CAREER_BENEFITS" -> {
                int maxAllowed = parseIntOr(ref, 99);
                long used = samePrestationRequests.stream()
                        .filter(d -> !NON_COUNTING_STATUSES.contains(defaultUpper(d.getStatus(), "")))
                        .count();
                yield new RuleCheck(used < maxAllowed, used + " / " + maxAllowed + " bénéfice(s)");
            }
            case "COOLDOWN_YEARS" -> {
                int cooldownYears = parseIntOr(ref, 0);
                Optional<LocalDate> lastDate = samePrestationRequests.stream()
                        .filter(d -> !NON_COUNTING_STATUSES.contains(defaultUpper(d.getStatus(), "")))
                        .map(d -> d.getSubmittedDate() != null ? d.getSubmittedDate() : d.getCreatedDate())
                        .filter(Objects::nonNull)
                        .max(LocalDate::compareTo);
                if (lastDate.isEmpty() || cooldownYears <= 0) {
                    yield new RuleCheck(true, "Aucun bénéfice antérieur");
                }
                int elapsedMonths = Period.between(lastDate.get(), today).getYears() * 12
                        + Period.between(lastDate.get(), today).getMonths();
                boolean ok = elapsedMonths >= cooldownYears * 12;
                yield new RuleCheck(ok, elapsedMonths + " mois écoulés (requis >= " + (cooldownYears * 12) + ")");
            }
            case "MAX_AGE_AT_MATURITY" -> {
                int maxAge = parseIntOr(ref, 73);
                if (a.getDate_naissance() == null) {
                    yield new RuleCheck(true, "Date de naissance non renseignée");
                }
                int currentAge = Period.between(a.getDate_naissance(), today).getYears();
                int maturityAge = currentAge + (requestedDurationYears != null ? requestedDurationYears : 0);
                yield new RuleCheck(maturityAge <= maxAge, maturityAge + " ans (limite " + maxAge + " ans)");
            }
            case "NON_CUMUL_PRESTATIONS" -> {
                if ("LOGEMENT".equalsIgnoreCase(ref)) {
                    boolean alreadyLogement = sit != null && (
                            Boolean.TRUE.equals(sit.getBeneficiairePrestationLogement())
                                    || Boolean.TRUE.equals(sit.getBeneficiairePretLogement())
                                    || Boolean.TRUE.equals(sit.getBeneficiaireProjetLogement())
                                    || Boolean.TRUE.equals(sit.getBeneficiaireRistourne())
                    );
                    yield new RuleCheck(!alreadyLogement, alreadyLogement ? "Bénéficiaire logement antérieur" : "Aucun cumul logement");
                } else if ("TOUTES".equalsIgnoreCase(ref)) {
                    long otherActive = allMemberRequests.stream()
                            .filter(d -> !isFinalOrClosed(d.getStatus(), finalWorkflowStates))
                            .count();
                    yield new RuleCheck(otherActive == 0, otherActive + " autre(s) demande(s) active(s)");
                }
                yield new RuleCheck(true, "OK");
            }
            case "GENDER_REQUIRED" -> {
                String g = a.getGenre() != null ? a.getGenre().trim().toUpperCase(Locale.ROOT) : "";
                boolean ok = !ref.isEmpty() && g.startsWith(ref.toUpperCase(Locale.ROOT));
                yield new RuleCheck(ok, g.isEmpty() ? "Non renseigné" : g);
            }
            case "MARITAL_STATUS_REQUIRED" -> {
                String sf = a.getSituation_famille() != null ? a.getSituation_famille().trim().toUpperCase(Locale.ROOT) : "";
                boolean ok = !ref.isEmpty() && sf.startsWith(ref.toUpperCase(Locale.ROOT));
                yield new RuleCheck(ok, sf.isEmpty() ? "Non renseignée" : sf);
            }
            case "FAMILY_DATA_REQUIRED" -> {
                int enfants = sit != null && sit.getNbrEnfants() != null ? sit.getNbrEnfants() : 0;
                if ("ENFANTS_SCOLARISES".equalsIgnoreCase(ref)) {
                    yield new RuleCheck(enfants > 0, enfants + " enfant(s) enregistré(s)");
                }
                boolean hasFamily = enfants > 0 || (a.getSituation_famille() != null && a.getSituation_famille().trim().toUpperCase(Locale.ROOT).startsWith("M"));
                yield new RuleCheck(hasFamily, "Enfants=" + enfants);
            }
            case "BENEFIT_FREQUENCY" -> {
                long countThisYear = samePrestationRequests.stream()
                        .filter(d -> !NON_COUNTING_STATUSES.contains(defaultUpper(d.getStatus(), "")))
                        .filter(d -> {
                            LocalDate dt = d.getSubmittedDate() != null ? d.getSubmittedDate() : d.getCreatedDate();
                            return dt != null && dt.getYear() == today.getYear();
                        }).count();
                long countAll = samePrestationRequests.stream()
                        .filter(d -> !NON_COUNTING_STATUSES.contains(defaultUpper(d.getStatus(), "")))
                        .count();
                yield switch (ref.toUpperCase(Locale.ROOT)) {
                    case "PAR_CARRIERE" -> new RuleCheck(countAll < 1, countAll + " / 1 sur la carrière");
                    case "PAR_AN" -> new RuleCheck(countThisYear < 1, countThisYear + " / 1 cette année");
                    case "4_VOYAGES_PAR_AN" -> new RuleCheck(countThisYear < 4, countThisYear + " / 4 cette année");
                    default -> new RuleCheck(true, "OK (" + ref + ")");
                };
            }
            case "QUOTITE_MIN_REMAINING", "NOTARY_RIB_REQUIRED", "ELIGIBLE_PROVINCE" ->
                // Verified at simulation / step / submission level or external payroll feed
                    new RuleCheck(true, "Contrôlé lors de la demande");
            default -> new RuleCheck(true, "OK");
        };
    }

    private boolean isFinalOrClosed(String status, Set<String> finalWorkflowStates) {
        String s = defaultUpper(status, "");
        return NON_COUNTING_STATUSES.contains(s) || (finalWorkflowStates != null && finalWorkflowStates.contains(s));
    }

    private String resolvePopulation(Adherent a) {
        PositionAdherent pos = a.getPosition();
        if (pos != null) {
            String pt = pos.getType() != null ? pos.getType().toUpperCase(Locale.ROOT) : "";
            String pl = pos.getPosition() != null ? pos.getPosition().toUpperCase(Locale.ROOT) : "";
            if (pt.contains("RET") || pl.contains("RETRAIT")) {
                return "RETIRED";
            }
        }
        String cat = a.getCategorie_position() != null ? a.getCategorie_position().toUpperCase(Locale.ROOT) : "";
        if (cat.contains("RET")) return "RETIRED";
        if (a.getDate_retraite() != null && !a.getDate_retraite().isAfter(LocalDate.now(CASABLANCA))) {
            return "RETIRED";
        }
        return "ACTIVE";
    }

    public static Integer parseGrade(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String clean = raw.trim().toUpperCase(Locale.ROOT);
        if (clean.contains("HE") || clean.contains("HC") || clean.contains("HORS")) {
            return 12;
        }
        try {
            return Integer.parseInt(clean.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean computeHasImpayes(SituationAdherent s) {
        if (s == null) return false;
        return s.getImpayesCotisation() > 0.01
                || s.getImpayesPretsSurPrime() > 0.01
                || s.getImpayesPretSurSalaire() > 0.01
                || s.getReleve() > 0.01
                || s.getResteKaria() > 0.01;
    }

    private String buildFullName(Adherent a) {
        if (notBlank(a.getNom_prenom_adherent())) return a.getNom_prenom_adherent().trim();
        String p = a.getPrenom_adherent() != null ? a.getPrenom_adherent().trim() : "";
        String n = a.getNom_adherent() != null ? a.getNom_adherent().trim() : "";
        String combined = (p + " " + n).trim();
        return combined.isEmpty() ? "Adhérent #" + a.getMatricule() : combined;
    }

    private String buildFullNameAr(Adherent a) {
        String p = a.getPrenom_ar() != null ? a.getPrenom_ar().trim() : "";
        String n = a.getNom_ar() != null ? a.getNom_ar().trim() : "";
        String combined = (p + " " + n).trim();
        return combined.isEmpty() ? null : combined;
    }

    private static boolean notBlank(String v) {
        return v != null && !v.isBlank();
    }

    private static int parseIntOr(String v, int fallback) {
        try {
            return Integer.parseInt(v.replaceAll("[^0-9-]", ""));
        } catch (Exception e) {
            return fallback;
        }
    }

    private static String defaultUpper(String v, String fallback) {
        return v == null || v.isBlank() ? fallback : v.trim().toUpperCase(Locale.ROOT);
    }
}
