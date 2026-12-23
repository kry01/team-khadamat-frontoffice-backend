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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Period;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Dynamic eligibility & formula resolution engine for Front-Office Prêts & Dons.
 * Strictly read-only on Adherent / PositionAdherent / SituationAdherent tables.
 */
@Service
public class PretEligibilityService {

    private static final ZoneId CASABLANCA = ZoneId.of("Africa/Casablanca");
    private static final DateTimeFormatter DATE_FR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATETIME_FR = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm");
    private static final Set<String> NON_COUNTING_STATUSES = Set.of(
            "BROUILLON", "REJETE", "REJETE_METIER", "CONFIRMATION_REJETEE", "DESISTE", "ANNULE"
    );

    private final AdherentRepository adherentRepository;
    private final SituationAdherentRepository situationRepository;
    private final PretQuotiteService quotiteService;

    public PretEligibilityService(
            AdherentRepository adherentRepository,
            SituationAdherentRepository situationRepository,
            PretQuotiteService quotiteService
    ) {
        this.adherentRepository = adherentRepository;
        this.situationRepository = situationRepository;
        this.quotiteService = quotiteService;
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
     * Returns ALL applicable formulas matching the logged-in member's population + grade.
     * Supports multiple formulas for the same grade (e.g. Échelle >= 12 having 100k–500k and 100k–800k).
     */
    public List<ResolvedFormulaDto> resolveAllMatchingFormulas(
            PretPrestationVersion version,
            List<PretPlageMontant> ranges,
            MemberContext member
    ) {
        if (ranges == null || ranges.isEmpty()) {
            return List.of();
        }
        String versionNature = defaultUpper(version.getNature(), "PRET");
        List<ResolvedFormulaDto> matches = new ArrayList<>();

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
            matches.add(toResolvedFormulaDto(r, versionNature));
        }
        return matches;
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
        List<ResolvedFormulaDto> all = resolveAllMatchingFormulas(version, ranges, member);
        return all.isEmpty() ? null : all.get(0);
    }

    public ResolvedFormulaDto resolveFormulaById(
            PretPrestationVersion version,
            List<PretPlageMontant> ranges,
            MemberContext member,
            Long requestedRangeId
    ) {
        List<ResolvedFormulaDto> all = resolveAllMatchingFormulas(version, ranges, member);
        if (all.isEmpty()) return null;
        if (requestedRangeId != null) {
            return all.stream()
                    .filter(f -> requestedRangeId.equals(f.rangeId()))
                    .findFirst()
                    .orElseThrow(() -> new PretFrontofficeException(HttpStatus.BAD_REQUEST, "FORMULA_NOT_ELIGIBLE",
                            "La formule sélectionnée ne correspond pas à votre échelle ou statut."));
        }
        return all.get(0);
    }

    private ResolvedFormulaDto toResolvedFormulaDto(PretPlageMontant matched, String versionNature) {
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
            Integer requestedDurationYears,
            List<PretDemande> versionRequests,
            BigDecimal requestedAmount
    ) {
        LocalDateTime now = LocalDateTime.now(CASABLANCA);
        LocalDate today = now.toLocalDate();
        List<EligibilityRuleEvalDto> evaluations = new ArrayList<>();
        List<String> blockingFr = new ArrayList<>();
        List<String> blockingAr = new ArrayList<>();

        // 1. Campaign date & time window check
        LocalDateTime openAt = version.getStartDate() != null
                ? LocalDateTime.of(version.getStartDate(), parseTimeOr(version.getStartTime(), LocalTime.MIN))
                : null;
        LocalDateTime closeAt = version.getEndDate() != null
                ? LocalDateTime.of(version.getEndDate(), parseTimeOr(version.getEndTime(), LocalTime.of(23, 59, 59)))
                : null;

        if (openAt != null && now.isBefore(openAt)) {
            String startFmt = formatCampaignMoment(version.getStartDate(), version.getStartTime());
            String fr = "La campagne ouvrira le " + startFmt + ".";
            String ar = "ستفتح الحملة بتاريخ " + startFmt + ".";
            blockingFr.add(fr);
            blockingAr.add(ar);
            evaluations.add(new EligibilityRuleEvalDto(
                    null, "CAMPAIGN_WINDOW", "CAMPAIGN_WINDOW",
                    "Période d’ouverture de la campagne", "فترة فتح الحملة",
                    false, "BLOQUANT", now.format(DATETIME_FR), fr, ar
            ));
        } else if (closeAt != null && !now.isBefore(closeAt)) {
            String endFmt = formatCampaignMoment(version.getEndDate(), version.getEndTime());
            String fr = "La campagne est clôturée depuis le " + endFmt + ".";
            String ar = "انتهت الحملة بتاريخ " + endFmt + ".";
            blockingFr.add(fr);
            blockingAr.add(ar);
            evaluations.add(new EligibilityRuleEvalDto(
                    null, "CAMPAIGN_WINDOW", "CAMPAIGN_WINDOW",
                    "Période d’ouverture de la campagne", "فترة فتح الحملة",
                    false, "BLOQUANT", now.format(DATETIME_FR), fr, ar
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

        // 2b. Availability check: Budget & Max Places (version-level or per-formula)
        evaluateQuotaAvailability(
                version, allRanges, resolvedFormula, benefitKind,
                versionRequests != null ? versionRequests : List.of(),
                requestedAmount,
                evaluations, blockingFr, blockingAr
        );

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
        String op = defaultUpper(rule.getOperator(), "GTE");
        String ref = rule.getReferenceValue() != null ? rule.getReferenceValue().trim() : "";
        String field = rule.getAdherentField() != null ? rule.getAdherentField().trim().toUpperCase(Locale.ROOT) : "";

        // Dynamic field-based rule (either explicit CUSTOM_ADHERENT_FIELD or any rule with champ_adherent configured)
        if ("CUSTOM_ADHERENT_FIELD".equals(type) || (!field.isEmpty() && !isBuiltInComputedRule(type))) {
            return evaluateDynamicFieldRule(field, op, ref, member, today);
        }

        return switch (type) {
            case "MEMBER_STATUS_REGULAR" -> {
                boolean notDouanes = a.getDirection() == null || !a.getDirection().trim().equalsIgnoreCase("Douanes");
                boolean posDroit = a.getPosition() == null || a.getPosition().isDroit();
                boolean popMatches = true;
                if ("ACTIVE".equalsIgnoreCase(ref)) popMatches = "ACTIVE".equals(member.population());
                else if ("RETIRED".equalsIgnoreCase(ref)) popMatches = "RETIRED".equals(member.population());
                if ("NEQ".equals(op)) popMatches = !popMatches;

                boolean ok = notDouanes && posDroit && popMatches;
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
                double requiredYears = parseDoubleOr(ref, 0);
                LocalDate baseDate = a.getDate_adhesion();
                if (baseDate == null) {
                    yield new RuleCheck(false, "Date d’adhésion non renseignée");
                }
                int years = Period.between(baseDate, today).getYears();
                String effectiveOp = isNumericOp(op) ? op : "GTE";
                boolean ok = compareNumbers(years, requiredYears, effectiveOp);
                yield new RuleCheck(ok, years + " ans (attendu " + operatorSymbol(effectiveOp) + " " + ref + ")");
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
                String effectiveOp = isNumericOp(op) ? op : "GTE";
                boolean ok = compareNumbers(elapsedMonths, cooldownYears * 12.0, effectiveOp);
                yield new RuleCheck(ok, elapsedMonths + " mois écoulés (attendu " + operatorSymbol(effectiveOp) + " " + (cooldownYears * 12) + ")");
            }
            case "MAX_AGE_AT_MATURITY" -> {
                double maxAge = parseDoubleOr(ref, 73);
                if (a.getDate_naissance() == null) {
                    yield new RuleCheck(true, "Date de naissance non renseignée");
                }
                int currentAge = Period.between(a.getDate_naissance(), today).getYears();
                int maturityAge = currentAge + (requestedDurationYears != null ? requestedDurationYears : 0);
                String effectiveOp = isNumericOp(op) ? op : "LTE";
                boolean ok = compareNumbers(maturityAge, maxAge, effectiveOp);
                yield new RuleCheck(ok, maturityAge + " ans (attendu " + operatorSymbol(effectiveOp) + " " + ref + " ans)");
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
                String effectiveOp = "NEQ".equals(op) || "IN".equals(op) || "NOT_IN".equals(op) ? op : "EQ";
                boolean ok = compareTextPrefixOrList(g, ref, effectiveOp);
                yield new RuleCheck(ok, (g.isEmpty() ? "Non renseigné" : g) + " (" + operatorSymbol(effectiveOp) + " " + ref + ")");
            }
            case "MARITAL_STATUS_REQUIRED" -> {
                String sf = a.getSituation_famille() != null ? a.getSituation_famille().trim().toUpperCase(Locale.ROOT) : "";
                String effectiveOp = "NEQ".equals(op) || "IN".equals(op) || "NOT_IN".equals(op) ? op : "EQ";
                boolean ok = compareTextPrefixOrList(sf, ref, effectiveOp);
                yield new RuleCheck(ok, (sf.isEmpty() ? "Non renseignée" : sf) + " (" + operatorSymbol(effectiveOp) + " " + ref + ")");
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
            case "QUOTITE_MIN_REMAINING" -> {
                PretQuotiteService.QuotiteSnapshot qcSnap = quotiteService.computeQuotite(a, member.population());
                if (!qcSnap.eligiblePrecomptePrime()) {
                    yield new RuleCheck(true, "Non soumis au précompte sur prime");
                }
                if (!qcSnap.quotiteAvailable()) {
                    yield new RuleCheck(false, "Quotité cessible non renseignée pour votre profil.");
                }
                double threshold = parseDoubleOr(ref, 1500.0);
                double qcVal = qcSnap.quotiteCessible().doubleValue();
                // Contrôle 3.1 : QC > seuil paramétré (strictement supérieur)
                boolean ok = qcVal > threshold + 0.0001;
                String examined = String.format(Locale.US, "QC = %.2f DH ; seuil > %.2f DH", qcVal, threshold);
                yield new RuleCheck(ok, examined);
            }
            case "NOTARY_RIB_REQUIRED", "ELIGIBLE_PROVINCE" ->
                // Verified at step / submission level
                    new RuleCheck(true, "Contrôlé lors de la demande");
            default -> new RuleCheck(true, "OK");
        };
    }

    private boolean isBuiltInComputedRule(String type) {
        return Set.of(
                "MEMBER_STATUS_REGULAR", "FINANCIAL_SITUATION_REGULAR", "SENIORITY_MIN_YEARS",
                "VERIFIED_RIB_REQUIRED", "CONTACT_COMPLETE", "NO_ACTIVE_REQUEST",
                "MAX_CAREER_BENEFITS", "COOLDOWN_YEARS", "MAX_AGE_AT_MATURITY",
                "NON_CUMUL_PRESTATIONS", "GENDER_REQUIRED", "MARITAL_STATUS_REQUIRED",
                "FAMILY_DATA_REQUIRED", "BENEFIT_FREQUENCY", "QUOTITE_MIN_REMAINING",
                "NOTARY_RIB_REQUIRED", "ELIGIBLE_PROVINCE"
        ).contains(type);
    }

    /** Generic parametric evaluator for ANY curated Adherent / SituationAdherent attribute + French operator. */
    private RuleCheck evaluateDynamicFieldRule(
            String fieldKey,
            String operator,
            String ref,
            MemberContext member,
            LocalDate today
    ) {
        if (fieldKey == null || fieldKey.isBlank()) {
            return new RuleCheck(true, "Champ Adhérent non spécifié");
        }
        Adherent a = member.adherent();
        SituationAdherent sit = member.situation();
        String op = defaultUpper(operator, "EQ");

        Object actual = extractDynamicFieldValue(fieldKey, a, sit, member, today);
        String actualDisplay = actual == null ? "Non renseigné" : String.valueOf(actual);

        // Existence operators work on any type
        if ("NOT_EMPTY".equals(op) || "EXISTS".equals(op)) {
            boolean ok = actual != null && !String.valueOf(actual).trim().isEmpty();
            return new RuleCheck(ok, actualDisplay + (ok ? " (renseigné)" : " (manquant)"));
        }
        if ("EMPTY".equals(op)) {
            boolean ok = actual == null || String.valueOf(actual).trim().isEmpty();
            return new RuleCheck(ok, actualDisplay);
        }

        // Boolean comparison
        if (actual instanceof Boolean bVal) {
            boolean expected = "true".equalsIgnoreCase(ref) || "1".equals(ref) || "oui".equalsIgnoreCase(ref);
            boolean ok = "NEQ".equals(op) ? (bVal != expected) : (bVal == expected);
            return new RuleCheck(ok, (bVal ? "Oui" : "Non") + " (" + operatorSymbol(op) + " " + (expected ? "Oui" : "Non") + ")");
        }

        // Numeric comparison
        if (actual instanceof Number nVal) {
            double actualNum = nVal.doubleValue();
            if ("IN".equals(op) || "NOT_IN".equals(op)) {
                boolean matched = Arrays.stream(ref.split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .anyMatch(s -> Math.abs(actualNum - parseDoubleOr(s, Double.NaN)) < 0.0001);
                boolean ok = "IN".equals(op) ? matched : !matched;
                return new RuleCheck(ok, actualDisplay + " (" + operatorSymbol(op) + " [" + ref + "])");
            }
            double refNum = parseDoubleOr(ref, 0.0);
            boolean ok = compareNumbers(actualNum, refNum, isNumericOp(op) ? op : "EQ");
            return new RuleCheck(ok, actualDisplay + " (" + operatorSymbol(op) + " " + ref + ")");
        }

        // Text / Enum comparison (handles null gracefully)
        String actualStr = actual == null ? "" : String.valueOf(actual).trim();
        if ("CONTAINS".equals(op)) {
            boolean ok = !ref.isEmpty() && actualStr.toLowerCase(Locale.ROOT).contains(ref.toLowerCase(Locale.ROOT));
            return new RuleCheck(ok, actualDisplay + " (contient « " + ref + " »)");
        }
        if ("IN".equals(op) || "NOT_IN".equals(op)) {
            boolean inList = Arrays.stream(ref.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .anyMatch(token -> token.equalsIgnoreCase(actualStr));
            boolean ok = "IN".equals(op) ? inList : !inList;
            return new RuleCheck(ok, actualDisplay + " (" + operatorSymbol(op) + " [" + ref + "])");
        }
        if ("NEQ".equals(op)) {
            boolean ok = !actualStr.equalsIgnoreCase(ref);
            return new RuleCheck(ok, actualDisplay + " (≠ " + ref + ")");
        }
        // Numeric comparison attempted on numeric string (e.g. echelle stored as String)
        if (isNumericOp(op) && !"EQ".equals(op) && !"NEQ".equals(op)) {
            Double parsedActual = tryParseDouble(actualStr);
            Double parsedRef = tryParseDouble(ref);
            if (parsedActual != null && parsedRef != null) {
                boolean ok = compareNumbers(parsedActual, parsedRef, op);
                return new RuleCheck(ok, actualDisplay + " (" + operatorSymbol(op) + " " + ref + ")");
            }
            return new RuleCheck(false, actualDisplay + " (valeur numérique attendue)");
        }
        boolean ok = actualStr.equalsIgnoreCase(ref);
        return new RuleCheck(ok, actualDisplay + " (= " + ref + ")");
    }

    private Object extractDynamicFieldValue(
            String fieldKey,
            Adherent a,
            SituationAdherent sit,
            MemberContext member,
            LocalDate today
    ) {
        return switch (fieldKey) {
            case "ADHERENT.POPULATION" -> member.population();
            case "ADHERENT.DIRECTION" -> a.getDirection();
            case "ADHERENT.SERVICE" -> a.getService();
            case "ADHERENT.FONCTION" -> a.getFonction();
            case "ADHERENT.ECHELLE" -> member.grade();
            case "ADHERENT.ECHELON" -> tryParseDouble(a.getEchelon());
            case "ADHERENT.AGE" -> a.getDate_naissance() != null
                    ? Period.between(a.getDate_naissance(), today).getYears()
                    : null;
            case "ADHERENT.ANCIENNETE_ANNEES" -> {
                LocalDate base = a.getDate_adhesion();
                yield base != null ? Period.between(base, today).getYears() : null;
            }
            case "ADHERENT.GENRE" -> a.getGenre();
            case "ADHERENT.SITUATION_FAMILLE" -> a.getSituation_famille();
            case "ADHERENT.DROIT_ACCES" -> a.getADroitAaccesAprestation() == null || Boolean.TRUE.equals(a.getADroitAaccesAprestation());
            case "ADHERENT.RIB" -> a.getRib();
            case "ADHERENT.STATUT_RIB" -> a.getStatut_rib();
            case "ADHERENT.EMAIL" -> a.getEmail();
            case "ADHERENT.GSM" -> a.getGsm();
            case "ADHERENT.ADRESSE" -> a.getAdresse();
            case "ADHERENT.CODE_RESIDENCE" -> a.getCode_residence();
            case "ADHERENT.CATEGORIE_POSITION" -> a.getCategorie_position();
            case "ADHERENT.TYPE_RECRUTEMENT" -> a.getType_recrutement();
            case "SITUATION.NBR_ENFANTS" -> sit != null && sit.getNbrEnfants() != null ? sit.getNbrEnfants() : 0;
            case "SITUATION.IMPAYES_COTISATION" -> sit != null ? sit.getImpayesCotisation() : 0.0;
            case "SITUATION.IMPAYES_PRETS_PRIME" -> sit != null ? sit.getImpayesPretsSurPrime() : 0.0;
            case "SITUATION.IMPAYES_PRET_SALAIRE" -> sit != null ? sit.getImpayesPretSurSalaire() : 0.0;
            case "SITUATION.RELEVE" -> sit != null ? sit.getReleve() : 0.0;
            case "SITUATION.RESTE_KARIA" -> sit != null ? sit.getResteKaria() : 0.0;
            case "SITUATION.BENEF_PRESTATION_LOGEMENT" -> sit != null && Boolean.TRUE.equals(sit.getBeneficiairePrestationLogement());
            case "SITUATION.BENEF_PRET_LOGEMENT" -> sit != null && Boolean.TRUE.equals(sit.getBeneficiairePretLogement());
            case "SITUATION.BENEF_PROJET_LOGEMENT" -> sit != null && Boolean.TRUE.equals(sit.getBeneficiaireProjetLogement());
            case "SITUATION.BENEF_RISTOURNE" -> sit != null && Boolean.TRUE.equals(sit.getBeneficiaireRistourne());
            default -> null;
        };
    }

    private boolean isNumericOp(String op) {
        return Set.of("EQ", "NEQ", "GTE", "LTE", "GT", "LT").contains(op);
    }

    private boolean compareNumbers(double actual, double expected, String op) {
        return switch (op) {
            case "EQ" -> Math.abs(actual - expected) < 0.0001;
            case "NEQ" -> Math.abs(actual - expected) >= 0.0001;
            case "GTE" -> actual >= expected - 0.0001;
            case "LTE" -> actual <= expected + 0.0001;
            case "GT" -> actual > expected + 0.0001;
            case "LT" -> actual < expected - 0.0001;
            default -> actual >= expected - 0.0001;
        };
    }

    private boolean compareTextPrefixOrList(String actualUpper, String ref, String op) {
        if (ref == null || ref.isBlank()) return true;
        if ("IN".equals(op) || "NOT_IN".equals(op)) {
            boolean found = Arrays.stream(ref.split(","))
                    .map(s -> s.trim().toUpperCase(Locale.ROOT))
                    .filter(s -> !s.isEmpty())
                    .anyMatch(actualUpper::startsWith);
            return "IN".equals(op) ? found : !found;
        }
        boolean matches = actualUpper.startsWith(ref.trim().toUpperCase(Locale.ROOT));
        return "NEQ".equals(op) ? !matches : matches;
    }

    private double parseDoubleOr(String s, double fallback) {
        Double v = tryParseDouble(s);
        return v != null ? v : fallback;
    }

    private Double tryParseDouble(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return Double.parseDouble(s.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String operatorSymbol(String op) {
        return switch (defaultUpper(op, "EQ")) {
            case "EQ" -> "=";
            case "NEQ" -> "≠";
            case "GTE" -> "≥";
            case "LTE" -> "≤";
            case "GT" -> ">";
            case "LT" -> "<";
            case "IN" -> "parmi";
            case "NOT_IN" -> "exclu de";
            case "CONTAINS" -> "contient";
            case "NOT_EMPTY", "EXISTS" -> "non vide";
            case "EMPTY" -> "vide";
            default -> op;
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

    private void evaluateQuotaAvailability(
            PretPrestationVersion version,
            List<PretPlageMontant> allRanges,
            ResolvedFormulaDto resolvedFormula,
            String benefitKind,
            List<PretDemande> versionRequests,
            BigDecimal requestedAmount,
            List<EligibilityRuleEvalDto> evaluations,
            List<String> blockingFr,
            List<String> blockingAr
    ) {
        List<PretDemande> consuming = versionRequests.stream()
                .filter(PretEligibilityService::isQuotaConsuming)
                .toList();

        boolean sharedQuota = !Boolean.FALSE.equals(version.getSharedQuota());
        List<PretDemande> scopedRequests;
        Integer placesCap;
        BigDecimal budgetCap;
        String scopeLabel;

        if (!sharedQuota && resolvedFormula != null) {
            PretPlageMontant matchedRange = allRanges == null ? null : allRanges.stream()
                    .filter(r -> resolvedFormula.rangeId() != null && resolvedFormula.rangeId().equals(r.getId()))
                    .findFirst()
                    .orElse(null);

            scopedRequests = consuming.stream()
                    .filter(d -> matchesFormulaQuota(d, resolvedFormula, matchedRange))
                    .toList();
            placesCap = resolvedFormula.allocatedPlaces();
            budgetCap = resolvedFormula.allocatedBudget();
            scopeLabel = "cette formule";
        } else {
            String nature = defaultUpper(version.getNature(), "PRET");
            if ("PRET_DON".equals(nature)) {
                boolean isDon = "DON".equalsIgnoreCase(benefitKind);
                scopedRequests = consuming.stream()
                        .filter(d -> isDon == isDonDemande(d))
                        .toList();
                placesCap = isDon
                        ? (version.getPlacesDon() != null ? version.getPlacesDon() : version.getMaxPlaces())
                        : (version.getPlacesPret() != null ? version.getPlacesPret() : version.getMaxPlaces());
                budgetCap = isDon
                        ? (version.getBudgetDon() != null ? version.getBudgetDon() : version.getBudget())
                        : (version.getBudgetPret() != null ? version.getBudgetPret() : version.getBudget());
                scopeLabel = isDon ? "la partie Don de cette prestation" : "la partie Prêt de cette prestation";
            } else {
                scopedRequests = consuming;
                placesCap = version.getMaxPlaces();
                budgetCap = version.getBudget();
                scopeLabel = "cette prestation";
            }
        }

        // Check Max Places
        if (placesCap != null && placesCap > 0) {
            int usedPlaces = scopedRequests.size();
            int remainingPlaces = Math.max(0, placesCap - usedPlaces);
            boolean placesOk = (usedPlaces + 1) <= placesCap;
            String examined = remainingPlaces + " place(s) restante(s) sur " + placesCap + " (" + usedPlaces + " utilisée(s))";
            String failFr = "Le nombre maximal de places disponibles est atteint.";
            String failAr = "تم استنفاد العدد الأقصى للمقاعد المخصصة لهذه الخدمة (" + placesCap + ").";

            evaluations.add(new EligibilityRuleEvalDto(
                    null, "QUOTA_PLACES", "QUOTA_PLACES",
                    "Disponibilité des places", "توفر المقاعد",
                    placesOk, "BLOQUANT", examined,
                    placesOk ? null : failFr,
                    placesOk ? null : failAr
            ));
            if (!placesOk) {
                blockingFr.add(failFr);
                blockingAr.add(failAr);
            }
        }

        // Check Budget
        if (budgetCap != null && budgetCap.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal usedBudget = scopedRequests.stream()
                    .map(PretDemande::getRequestedAmount)
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal remainingBudget = budgetCap.subtract(usedBudget).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

            BigDecimal neededAmount;
            if (requestedAmount != null && requestedAmount.compareTo(BigDecimal.ZERO) > 0) {
                neededAmount = requestedAmount.setScale(2, RoundingMode.HALF_UP);
            } else if (resolvedFormula != null && resolvedFormula.minAmount() != null
                    && resolvedFormula.minAmount().compareTo(BigDecimal.ZERO) > 0) {
                neededAmount = resolvedFormula.minAmount().setScale(2, RoundingMode.HALF_UP);
            } else {
                neededAmount = new BigDecimal("0.01");
            }

            boolean budgetOk = usedBudget.add(neededAmount).compareTo(budgetCap) <= 0;
            String examined = "Budget restant : " + formatDhQuota(remainingBudget) + " / " + formatDhQuota(budgetCap);
            String failFr = (requestedAmount != null && requestedAmount.compareTo(BigDecimal.ZERO) > 0)
                    ? "Le budget restant pour " + scopeLabel + " (" + formatDhQuota(remainingBudget)
                        + ") est insuffisant pour le montant demandé (" + formatDhQuota(neededAmount) + ")."
                    : "Le budget alloué pour " + scopeLabel + " (" + formatDhQuota(budgetCap)
                        + ") est épuisé (reste : " + formatDhQuota(remainingBudget) + ").";
            String failAr = "الميزانية المخصصة لهذه الخدمة غير كافية أو تم استنفادها.";

            evaluations.add(new EligibilityRuleEvalDto(
                    null, "QUOTA_BUDGET", "QUOTA_BUDGET",
                    "Disponibilité du budget", "توفر الميزانية",
                    budgetOk, "BLOQUANT", examined,
                    budgetOk ? null : failFr,
                    budgetOk ? null : failAr
            ));
            if (!budgetOk) {
                blockingFr.add(failFr);
                blockingAr.add(failAr);
            }
        }
    }

    public static boolean isQuotaConsuming(PretDemande d) {
        if (d == null || d.getStatus() == null) return false;
        String s = d.getStatus().trim().toUpperCase(Locale.ROOT);
        if (s.isEmpty() || "BROUILLON".equals(s) || "DESISTE".equals(s) || "ANNULE".equals(s)) {
            return false;
        }
        return !("REJETE".equals(s)
                || "REJETE_METIER".equals(s)
                || "REJETE_CMR".equals(s)
                || "CONFIRMATION_REJETEE".equals(s)
                || "CONFIRMATION_REFUSEE".equals(s));
    }

    private static boolean isDonDemande(PretDemande d) {
        if (d == null) return false;
        if ("NONE".equalsIgnoreCase(d.getRepaymentMode())) return true;
        return d.getInstalments() == null || d.getInstalments() <= 0;
    }

    private static boolean matchesFormulaQuota(
            PretDemande d,
            ResolvedFormulaDto formula,
            PretPlageMontant range
    ) {
        if (d.getRangeId() != null && formula.rangeId() != null) {
            return d.getRangeId().equals(formula.rangeId());
        }
        // Fallback for legacy demandes created before plage_id was stored
        boolean isDonFormula = "DON".equalsIgnoreCase(formula.benefitKind());
        if (isDonFormula != isDonDemande(d)) {
            return false;
        }
        if (range != null && (range.getMinGrade() != null || range.getMaxGrade() != null)) {
            Integer g = d.getGradeSnapshot();
            if (g == null) return false;
            if (range.getMinGrade() != null && g < range.getMinGrade()) return false;
            if (range.getMaxGrade() != null && g > range.getMaxGrade()) return false;
        }
        return true;
    }

    private static String formatDhQuota(BigDecimal amount) {
        if (amount == null) return "0 DH";
        BigDecimal stripped = amount.stripTrailingZeros();
        if (stripped.scale() <= 0) {
            return String.format(Locale.FRANCE, "%,d DH", stripped.longValue());
        }
        return String.format(Locale.FRANCE, "%,.2f DH", amount);
    }

    public boolean isVersionClosedBySchedule(PretPrestationVersion version) {
        if (version == null || version.getEndDate() == null) return false;
        LocalDateTime now = LocalDateTime.now(CASABLANCA);
        LocalDateTime closeAt = LocalDateTime.of(
                version.getEndDate(),
                parseTimeOr(version.getEndTime(), LocalTime.of(23, 59, 59))
        );
        return !now.isBefore(closeAt);
    }

    public String formatCampaignMomentPublic(LocalDate date, String time) {
        return formatCampaignMoment(date, time);
    }

    private static LocalTime parseTimeOr(String raw, LocalTime fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            String trimmed = raw.trim();
            return LocalTime.parse(trimmed.length() >= 5 ? trimmed.substring(0, 5) : trimmed);
        } catch (Exception e) {
            return fallback;
        }
    }

    private static String formatCampaignMoment(LocalDate date, String time) {
        if (date == null) return "—";
        String dateFmt = date.format(DATE_FR);
        if (time != null && !time.isBlank()) {
            String t = time.trim();
            return dateFmt + " à " + (t.length() >= 5 ? t.substring(0, 5) : t);
        }
        return dateFmt;
    }
}
