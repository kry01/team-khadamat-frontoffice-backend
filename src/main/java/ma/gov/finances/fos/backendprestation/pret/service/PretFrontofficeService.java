package ma.gov.finances.fos.backendprestation.pret.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.gov.finances.fos.backendprestation.model.Adherent;
import ma.gov.finances.fos.backendprestation.pret.dto.PretFrontofficeDtos.*;
import ma.gov.finances.fos.backendprestation.pret.exception.PretFrontofficeException;
import ma.gov.finances.fos.backendprestation.pret.model.*;
import ma.gov.finances.fos.backendprestation.pret.repository.*;
import ma.gov.finances.fos.backendprestation.pret.service.PretEligibilityService.MemberContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class PretFrontofficeService {

    private static final ZoneId CASABLANCA = ZoneId.of("Africa/Casablanca");
    private static final Set<String> PRIME_MONTHS = Set.of("2", "4", "6", "8", "10", "12");

    @Value("${file.upload-dir:C:/upload}")
    private String uploadDir;

    private final PretEligibilityService eligibilityService;
    private final PretQuotiteService quotiteService;
    private final PretPrestationRepository prestationRepo;
    private final PretPrestationVersionRepository versionRepo;
    private final PretPlageMontantRepository rangeRepo;
    private final PretOptionRemboursementRepository repaymentRepo;
    private final PretChargePrestationRepository chargeRepo;
    private final PretParametrePrestationRepository paramRepo;
    private final PretRegleEligibiliteRepository ruleRepo;
    private final PretPieceJustificativeRepository docRepo;
    private final PretEtapeParcoursFrontRepository frontStepRepo;
    private final PretWorkflowEtapeRepository workflowRepo;
    private final PretDemandeRepository demandeRepo;
    private final PretDemandeAdherentSnapshotRepository adherentSnapshotRepo;
    private final PretDemandeDocumentRepository demandeDocRepo;
    private final PretDocumentVersionRepository docVersionRepo;
    private final PretFichierStockeRepository fileRepo;
    private final PretDemandeConsentementRepository consentRepo;
    private final PretDemandeStatutHistoriqueRepository historyRepo;
    private final PretEvaluationRegleRepository evalRepo;
    private final PretContratRepository contratRepo;
    private final PretEcheancierRepository echeancierRepo;
    private final PretEcheanceRepository echeanceRepo;
    private final PretDemandeMotifRejetRepository demandeMotifRejetRepo;
    private final PretMotifRejetRepository motifRejetRepo;
    private final ObjectMapper mapper;

    public PretFrontofficeService(
            PretEligibilityService eligibilityService,
            PretQuotiteService quotiteService,
            PretPrestationRepository prestationRepo,
            PretPrestationVersionRepository versionRepo,
            PretPlageMontantRepository rangeRepo,
            PretOptionRemboursementRepository repaymentRepo,
            PretChargePrestationRepository chargeRepo,
            PretParametrePrestationRepository paramRepo,
            PretRegleEligibiliteRepository ruleRepo,
            PretPieceJustificativeRepository docRepo,
            PretEtapeParcoursFrontRepository frontStepRepo,
            PretWorkflowEtapeRepository workflowRepo,
            PretDemandeRepository demandeRepo,
            PretDemandeAdherentSnapshotRepository adherentSnapshotRepo,
            PretDemandeDocumentRepository demandeDocRepo,
            PretDocumentVersionRepository docVersionRepo,
            PretFichierStockeRepository fileRepo,
            PretDemandeConsentementRepository consentRepo,
            PretDemandeStatutHistoriqueRepository historyRepo,
            PretEvaluationRegleRepository evalRepo,
            PretContratRepository contratRepo,
            PretEcheancierRepository echeancierRepo,
            PretEcheanceRepository echeanceRepo,
            PretDemandeMotifRejetRepository demandeMotifRejetRepo,
            PretMotifRejetRepository motifRejetRepo,
            ObjectMapper mapper
    ) {
        this.eligibilityService = eligibilityService;
        this.quotiteService = quotiteService;
        this.prestationRepo = prestationRepo;
        this.versionRepo = versionRepo;
        this.rangeRepo = rangeRepo;
        this.repaymentRepo = repaymentRepo;
        this.chargeRepo = chargeRepo;
        this.paramRepo = paramRepo;
        this.ruleRepo = ruleRepo;
        this.docRepo = docRepo;
        this.frontStepRepo = frontStepRepo;
        this.workflowRepo = workflowRepo;
        this.demandeRepo = demandeRepo;
        this.adherentSnapshotRepo = adherentSnapshotRepo;
        this.demandeDocRepo = demandeDocRepo;
        this.docVersionRepo = docVersionRepo;
        this.fileRepo = fileRepo;
        this.consentRepo = consentRepo;
        this.historyRepo = historyRepo;
        this.evalRepo = evalRepo;
        this.contratRepo = contratRepo;
        this.echeancierRepo = echeancierRepo;
        this.echeanceRepo = echeanceRepo;
        this.demandeMotifRejetRepo = demandeMotifRejetRepo;
        this.motifRejetRepo = motifRejetRepo;
        this.mapper = mapper;
    }

    public MemberProfileDto getMemberProfile(Integer matricule) {
        return eligibilityService.loadMemberContext(matricule).profileDto();
    }

    @Transactional(readOnly = true)
    public List<CatalogPrestationDto> getCatalog(Integer matricule) {
        MemberContext member = eligibilityService.loadMemberContext(matricule);
        List<PretPrestation> allPrestations = prestationRepo.findAllByOrderByDisplayOrderAscIdAsc();
        List<PretDemande> allMemberRequests = demandeRepo.findByMemberIdOrderByIdDesc(member.adherent().getId());

        List<CatalogPrestationDto> result = new ArrayList<>();
        for (PretPrestation p : allPrestations) {
            List<PretPrestationVersion> published = versionRepo
                    .findByPrestationIdAndStatusOrderByIdDesc(p.getId(), "PUBLIEE");
            PretPrestationVersion version;
            if (!published.isEmpty()) {
                version = published.get(0);
            } else {
                List<PretPrestationVersion> closed = versionRepo
                        .findByPrestationIdAndStatusOrderByIdDesc(p.getId(), "CLOTUREE");
                if (closed.isEmpty()) continue;
                version = closed.get(0);
            }

            List<PretPlageMontant> ranges = rangeRepo.findByVersionIdOrderByDisplayOrderAscIdAsc(version.getId());
            if (!ranges.isEmpty() && eligibilityService.resolveFormula(version, ranges, member) == null) {
                // Ne pas afficher les prestations dont aucune formule ne correspond à l'échelle / statut de l'adhérent
                continue;
            }
            CatalogPrestationDto dto = buildCatalogPrestationDto(p, version, member, allMemberRequests);
            boolean blockedByGradeRule = dto.eligibility() != null
                    && dto.eligibility().evaluations() != null
                    && dto.eligibility().evaluations().stream().anyMatch(ev ->
                        !ev.passed()
                        && "BLOQUANT".equalsIgnoreCase(ev.effect())
                        && (
                            "FORMULA_MATCH".equalsIgnoreCase(ev.code())
                            || (ev.ruleType() != null && (ev.ruleType().toUpperCase(Locale.ROOT).contains("GRADE")
                                || ev.ruleType().toUpperCase(Locale.ROOT).contains("ECHELLE")))
                        )
                    );
            if (blockedByGradeRule) {
                continue;
            }
            result.add(dto);
        }
        return result;
    }

    @Transactional(readOnly = true)
    public CatalogDetailDto getCatalogDetail(Integer matricule, Long versionId) {
        MemberContext member = eligibilityService.loadMemberContext(matricule);
        PretPrestationVersion version = versionRepo.findById(versionId)
                .filter(v -> "PUBLIEE".equalsIgnoreCase(v.getStatus()) || "CLOTUREE".equalsIgnoreCase(v.getStatus()))
                .orElseThrow(() -> new PretFrontofficeException(HttpStatus.NOT_FOUND, "VERSION_NOT_PUBLISHED",
                        "Cette prestation n’est pas publiée ou n’existe pas."));
        PretPrestation prestation = prestationRepo.findById(version.getPrestationId())
                .orElseThrow(() -> new PretFrontofficeException(HttpStatus.NOT_FOUND, "PRESTATION_NOT_FOUND",
                        "Cette prestation n’existe pas."));
        if (!prestation.isActive()) {
            throw new PretFrontofficeException(HttpStatus.SERVICE_UNAVAILABLE, "PRESTATION_INACTIVE",
                    "Cette prestation est temporairement indisponible. Vous ne pouvez pas y accéder pour le moment — veuillez réessayer dans quelques minutes.");
        }

        List<PretDemande> allMemberRequests = demandeRepo.findByMemberIdOrderByIdDesc(member.adherent().getId());
        CatalogPrestationDto summary = buildCatalogPrestationDto(prestation, version, member, allMemberRequests);

        String benefitKind = summary.resolvedFormula() != null
                ? summary.resolvedFormula().benefitKind()
                : defaultUpper(version.getNature(), "PRET");

        List<PretPlageMontant> allRanges = rangeRepo.findByVersionIdOrderByDisplayOrderAscIdAsc(versionId);
        List<ResolvedFormulaDto> matchingFormulas = eligibilityService.resolveAllMatchingFormulas(version, allRanges, member);
        Set<Long> matchingRangeIds = matchingFormulas.stream()
                .map(ResolvedFormulaDto::rangeId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        LocalDate today = LocalDate.now(CASABLANCA);
        LocalDate firstPrimeDue = PretQuotiteService.computeFirstPrimeDueDate(today, version);
        Integer maxPrimeByRetirement = "ACTIVE".equals(member.population())
                ? PretQuotiteService.computeMaxPrimeInstalmentsBeforeRetirement(firstPrimeDue, member.adherent().getDate_retraite())
                : null;

        List<RepaymentOptionDto> repayments = "DON".equals(benefitKind)
                ? List.of()
                : repaymentRepo.findByVersionIdOrderByIdAsc(versionId).stream()
                .filter(o -> eligibilityService.matchesApplicability(o.getBeneficiaryType(), member.population(), benefitKind))
                .filter(o -> o.getRangeId() == null || matchingRangeIds.contains(o.getRangeId()))
                .filter(o -> {
                    if (o.getRangeId() != null) return true;
                    if (o.getMinGrade() == null && o.getMaxGrade() == null) return true;
                    if (member.grade() == null) return false;
                    if (o.getMinGrade() != null && member.grade() < o.getMinGrade()) return false;
                    return o.getMaxGrade() == null || member.grade() <= o.getMaxGrade();
                })
                .map(o -> {
                    int effMax = o.getMaxInstalments() != null ? o.getMaxInstalments() : 18;
                    if ("PRIME".equalsIgnoreCase(o.getMode()) && maxPrimeByRetirement != null) {
                        effMax = Math.min(effMax, maxPrimeByRetirement);
                    }
                    return new RepaymentOptionDto(
                            o.getId(), o.getBeneficiaryType(), o.getMode(),
                            o.getMinInstalments(), effMax, o.getFrequency(),
                            o.getMinGrade(), o.getMaxGrade(), o.getAmountCap(),
                            o.getRangeId()
                    );
                }).toList();

        List<ChargeDto> charges = chargeRepo.findByVersionIdOrderByIdAsc(versionId).stream()
                .filter(c -> eligibilityService.matchesApplicability(c.getBeneficiaryType(), member.population(), benefitKind))
                .map(c -> new ChargeDto(
                        c.getId(), c.getCode(), c.getChargeType(), c.getRatePercent(),
                        c.getFixedAmount(), c.getMinCapital(), c.getMaxCapital(),
                        c.getBeneficiaryType(), c.getDescription(), c.getDescriptionAr(), c.isToConfirm(),
                        c.getConditionField(), c.getConditionOperator(), c.getConditionValue(), c.getConditionValueMax()
                )).toList();

        List<CustomParamDto> customParams = paramRepo
                .findByVersionIdAndActiveTrueOrderByDisplayOrderAscIdAsc(versionId).stream()
                .filter(PretParametrePrestation::isVisibleFront)
                .map(cp -> new CustomParamDto(
                        cp.getId(), cp.getCode(), cp.getLabel(), cp.getLabelAr(),
                        cp.getCategory(), cp.getValueType(), cp.getDefaultValue(), cp.getUnit(),
                        readStringList(cp.getOptionsJson()), cp.isRequired(),
                        cp.getHelpText(), cp.getHelpTextAr(), cp.getStepCode(),
                        cp.isVisibleFront(), cp.getDisplayOrder()
                )).toList();

        List<RequiredDocDto> requiredDocs = docRepo.findByVersionIdOrderByDisplayOrderAscIdAsc(versionId).stream()
                .filter(d -> eligibilityService.matchesApplicability(d.getCondition(), member.population(), benefitKind))
                .map(d -> new RequiredDocDto(
                        d.getId(), d.getCode(), d.getLabel(), d.getLabelAr(),
                        d.getDescription(), d.getDescriptionAr(), d.isMandatory(),
                        d.getDocumentPhase(), d.getExtensions(), d.getMaxSizeBytes(),
                        d.getCondition(), d.getDisplayOrder()
                )).toList();

        List<WizardStepDto> steps = frontStepRepo
                .findByVersionIdAndActiveTrueOrderByStepOrderAscIdAsc(versionId).stream()
                .filter(s -> eligibilityService.matchesApplicability(s.getCondition(), member.population(), benefitKind))
                .filter(s -> {
                    // For a DON, automatically skip duration / deduction consent steps even if admin left condition=ALL
                    if ("DON".equals(benefitKind)) {
                        String st = defaultUpper(s.getStepType(), "");
                        return !st.equals("DURATION_CHOICE") && !st.equals("CONSENT_DEDUCTION");
                    }
                    return true;
                })
                .map(s -> new WizardStepDto(
                        s.getId(), s.getCode(), s.getStepType(), s.getLabel(), s.getLabelAr(),
                        s.getDescription(), s.getDescriptionAr(), s.getConsentText(), s.getConsentTextAr(),
                        s.isMandatory(), s.getStepOrder(), s.getCondition()
                )).toList();

        List<WorkflowStepDto> workflowSteps = workflowRepo
                .findByVersionIdOrderByStepOrderAscIdAsc(versionId).stream()
                .filter(w -> eligibilityService.matchesApplicability(w.getCondition(), member.population(), benefitKind))
                .map(this::toWorkflowStepDto)
                .toList();

        return new CatalogDetailDto(
                summary,
                member.profileDto(),
                summary.resolvedFormula(),
                summary.eligibility(),
                repayments,
                charges,
                customParams,
                requiredDocs,
                steps,
                version.isAllowWithdrawal(),
                parseCsv(version.getWithdrawalStatuses()),
                defaultUpper(version.getNotaryRibPhase(), "NONE"),
                matchingFormulas,
                workflowSteps
        );
    }

    @Transactional(readOnly = true)
    public AmortizationPreviewResponse previewAmortization(Integer matricule, AmortizationPreviewRequest req) {
        MemberContext member = eligibilityService.loadMemberContext(matricule);
        PretPrestationVersion version = versionRepo.findByIdAndStatus(req.versionId(), "PUBLIEE")
                .orElseThrow(() -> new PretFrontofficeException(HttpStatus.NOT_FOUND, "VERSION_NOT_PUBLISHED",
                        "Version de prestation introuvable ou non publiée."));

        List<PretPlageMontant> ranges = rangeRepo.findByVersionIdOrderByDisplayOrderAscIdAsc(version.getId());
        ResolvedFormulaDto formula = eligibilityService.resolveFormulaById(version, ranges, member, req.rangeId());
        if (formula == null) {
            throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "NO_MATCHING_FORMULA",
                    "Aucune formule ne correspond à votre profil.");
        }

        BigDecimal amount = computeAndValidateAmount(formula, req.requestedAmount(), req.declaredBaseAmount());
        return calculateAmortization(version, formula, member, amount, req.instalments(), req.repaymentMode());
    }

    @Transactional
    public UploadedFileResponse uploadFile(Integer matricule, MultipartFile file) {
        MemberContext member = eligibilityService.loadMemberContext(matricule);
        if (file == null || file.isEmpty()) {
            throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "EMPTY_FILE",
                    "Veuillez sélectionner un fichier non vide.");
        }

        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename().trim() : "document.pdf";
        String cleanName = originalName.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (cleanName.length() > 140) {
            cleanName = cleanName.substring(cleanName.length() - 140);
        }
        String storageKey = UUID.randomUUID() + "_" + cleanName;
        if (storageKey.length() > 120) {
            storageKey = UUID.randomUUID().toString().replace("-", "") + "_"
                    + cleanName.substring(Math.max(0, cleanName.length() - 80));
        }

        Path folder = Paths.get(uploadDir, "pret").toAbsolutePath().normalize();
        Path target = folder.resolve(storageKey);

        byte[] bytes;
        try {
            Files.createDirectories(folder);
            bytes = file.getBytes();
            Files.write(target, bytes);
        } catch (IOException e) {
            throw new PretFrontofficeException(HttpStatus.INTERNAL_SERVER_ERROR, "UPLOAD_FAILED",
                    "Impossible d’enregistrer le fichier : " + e.getMessage());
        }

        PretFichierStocke stored = new PretFichierStocke();
        stored.setStorageKey(storageKey);
        stored.setOriginalName(originalName.length() > 255 ? originalName.substring(0, 255) : originalName);
        stored.setContentType(file.getContentType() != null ? file.getContentType() : "application/octet-stream");
        stored.setSizeBytes((long) bytes.length);
        stored.setSha256(sha256Hex(bytes));
        stored.setUploadedBy(member.adherent().getId());
        stored.setCreatedAtUtc(LocalDateTime.now(ZoneOffset.UTC));
        PretFichierStocke saved = fileRepo.saveAndFlush(stored);

        return new UploadedFileResponse(
                saved.getId(),
                saved.getStorageKey(),
                saved.getOriginalName(),
                saved.getContentType(),
                saved.getSizeBytes()
        );
    }

    @Transactional
    public MemberDemandeDetailDto submitDemande(Integer matricule, SubmitDemandeRequest req) {
        MemberContext member = eligibilityService.loadMemberContext(matricule);
        PretPrestationVersion version = versionRepo.findByIdAndStatusForUpdate(req.versionId(), "PUBLIEE")
                .orElseThrow(() -> new PretFrontofficeException(HttpStatus.NOT_FOUND, "VERSION_NOT_PUBLISHED",
                        "Cette prestation n’est pas ouverte à la demande."));
        PretPrestation prestation = prestationRepo.findById(version.getPrestationId())
                .filter(PretPrestation::isActive)
                .orElseThrow(() -> new PretFrontofficeException(HttpStatus.NOT_FOUND, "PRESTATION_INACTIVE",
                        "Prestation inactive."));
        if (eligibilityService.isVersionClosedBySchedule(version)) {
            throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "VERSION_CLOSED",
                    "La campagne est clôturée depuis le "
                            + eligibilityService.formatCampaignMomentPublic(version.getEndDate(), version.getEndTime()) + ".");
        }

        List<PretPlageMontant> ranges = rangeRepo.findByVersionIdOrderByDisplayOrderAscIdAsc(version.getId());
        ResolvedFormulaDto formula = eligibilityService.resolveFormulaById(version, ranges, member, req.rangeId());
        if (formula == null) {
            throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "NO_MATCHING_FORMULA",
                    "Aucune formule ne correspond à votre profil.");
        }

        String benefitKind = formula.benefitKind();
        BigDecimal grantedAmount = computeAndValidateAmount(formula, req.requestedAmount(), req.declaredBaseAmount());
        AmortizationPreviewResponse calc = calculateAmortization(
                version, formula, member, grantedAmount, req.instalments(), req.repaymentMode()
        );
        if (calc.qcApplicable() && !calc.qcCompliant()) {
            throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "QUOTITE_INSUFFICIENT",
                    calc.qcMessage() != null ? calc.qcMessage() : "Quotité cessible insuffisante après prélèvement de l’échéance.");
        }

        Integer durationYears = null;
        if ("PRET".equals(benefitKind) && calc.instalments() != null && calc.instalments() > 0) {
            int perYear = "MONTHLY".equalsIgnoreCase(calc.frequency()) ? 12 : 6;
            durationYears = (int) Math.ceil((double) calc.instalments() / perYear);
        }

        // Re-evaluate all eligibility rules server-side
        List<PretPrestationVersion> allVersions = versionRepo.findByPrestationIdOrderByIdDesc(prestation.getId());
        List<Long> versionIds = allVersions.stream().map(PretPrestationVersion::getId).toList();
        List<PretDemande> samePrestationReqs = demandeRepo
                .findByMemberIdAndVersionIdInOrderByIdDesc(member.adherent().getId(), versionIds);
        List<PretDemande> allMemberReqs = demandeRepo.findByMemberIdOrderByIdDesc(member.adherent().getId());
        List<PretWorkflowEtape> wfSteps = workflowRepo.findByVersionIdOrderByStepOrderAscIdAsc(version.getId());
        Set<String> finalStates = wfSteps.stream().filter(PretWorkflowEtape::isFinalState)
                .map(w -> defaultUpper(w.getCode(), "")).collect(Collectors.toSet());
        List<PretRegleEligibilite> activeRules = ruleRepo
                .findByVersionIdAndActiveTrueOrderByDisplayOrderAscIdAsc(version.getId());

        List<PretDemande> versionRequests = demandeRepo.findByVersionId(version.getId());
        EligibilityResultDto eligibility = eligibilityService.evaluateEligibility(
                version, ranges, formula, member, activeRules, samePrestationReqs, allMemberReqs, finalStates,
                durationYears, versionRequests, grantedAmount
        );
        if (!eligibility.eligible()) {
            throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "NOT_ELIGIBLE",
                    String.join(" | ", eligibility.blockingMessages()));
        }

        // Validate active front steps (notary + mandatory consents)
        List<PretEtapeParcoursFront> activeSteps = frontStepRepo
                .findByVersionIdAndActiveTrueOrderByStepOrderAscIdAsc(version.getId()).stream()
                .filter(s -> eligibilityService.matchesApplicability(s.getCondition(), member.population(), benefitKind))
                .toList();

        // Règle notaire : l'adhérent ne saisit JAMAIS le RIB du notaire (saisi exclusivement par le gestionnaire métier).
        // Si phase = CREATION, l'adhérent joint le scan du RIB / engagement notarié.
        String notaryPhase = defaultUpper(version.getNotaryRibPhase(), "NONE");
        boolean needsNotaryScanAtCreation = "CREATION".equals(notaryPhase)
                || ("NONE".equals(notaryPhase) && activeSteps.stream()
                        .anyMatch(s -> s.isMandatory() && "NOTARY_VALIDATION".equalsIgnoreCase(s.getStepType())));
        if (needsNotaryScanAtCreation && req.notaryDocumentFileId() == null) {
            boolean hasNotaryInPhase1 = req.uploadedDocuments() != null && !req.uploadedDocuments().isEmpty();
            if (!hasNotaryInPhase1) {
                throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "NOTARY_SCAN_REQUIRED",
                        "Veuillez joindre le scan du RIB du notaire ou de l’engagement notarié.");
            }
        }

        // Validate required SAISIE custom parameters
        Map<String, String> submittedParams = req.customParameters() != null
                ? new LinkedHashMap<>(req.customParameters())
                : new LinkedHashMap<>();
        List<PretParametrePrestation> saisieParams = paramRepo
                .findByVersionIdAndActiveTrueOrderByDisplayOrderAscIdAsc(version.getId()).stream()
                .filter(p -> "SAISIE".equalsIgnoreCase(p.getCategory()))
                .toList();
        for (PretParametrePrestation p : saisieParams) {
            if (p.isRequired()) {
                String val = submittedParams.get(p.getCode());
                if (isBlank(val)) {
                    throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "MISSING_CUSTOM_PARAM",
                            "Le champ obligatoire « " + p.getLabel() + " » doit être renseigné.");
                }
            }
        }

        // Validate mandatory Phase 1 documents
        List<PretPieceJustificative> phase1Docs = docRepo.findByVersionIdOrderByDisplayOrderAscIdAsc(version.getId())
                .stream()
                .filter(d -> eligibilityService.matchesApplicability(d.getCondition(), member.population(), benefitKind))
                .filter(d -> !"PHASE_2".equalsIgnoreCase(d.getDocumentPhase()))
                .toList();
        Map<Long, Long> uploadedDocByPieceId = new HashMap<>();
        if (req.uploadedDocuments() != null) {
            for (UploadedDocLink link : req.uploadedDocuments()) {
                if (link.requiredDocumentId() != null && link.fileId() != null) {
                    uploadedDocByPieceId.put(link.requiredDocumentId(), link.fileId());
                }
            }
        }
        for (PretPieceJustificative doc : phase1Docs) {
            if (doc.isMandatory() && !uploadedDocByPieceId.containsKey(doc.getId())) {
                throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "MISSING_DOCUMENT",
                        "La pièce justificative obligatoire « " + doc.getLabel() + " » est manquante.");
            }
        }

        // Validate mandatory consent steps
        List<PretEtapeParcoursFront> requiredConsents = activeSteps.stream()
                .filter(s -> s.isMandatory() && s.getStepType() != null && s.getStepType().toUpperCase(Locale.ROOT).startsWith("CONSENT_"))
                .filter(s -> !("DON".equals(benefitKind) && "CONSENT_DEDUCTION".equalsIgnoreCase(s.getStepType())))
                .toList();
        Map<String, ConsentSubmissionItem> consentByType = new HashMap<>();
        if (req.consents() != null) {
            for (ConsentSubmissionItem c : req.consents()) {
                if (c.consentType() != null) {
                    consentByType.put(c.consentType().trim().toUpperCase(Locale.ROOT), c);
                }
            }
        }
        // Règle de gestion obligatoire : pour tout PRÊT, l'autorisation de prélèvement est exigée
        // indépendamment du paramétrage des étapes Front-Office.
        if ("PRET".equals(benefitKind)) {
            ConsentSubmissionItem deductionConsent = consentByType.get("CONSENT_DEDUCTION");
            if (deductionConsent == null || !deductionConsent.accepted()) {
                throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "CONSENT_DEDUCTION_REQUIRED",
                        "Vous devez accepter l’autorisation de prélèvement avant de soumettre une demande de prêt.");
            }
        }
        for (PretEtapeParcoursFront cs : requiredConsents) {
            ConsentSubmissionItem submitted = consentByType.get(cs.getStepType().toUpperCase(Locale.ROOT));
            if (submitted == null || !submitted.accepted()) {
                throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "CONSENT_REQUIRED",
                        "Vous devez accepter « " + cs.getLabel() + " » avant de soumettre votre demande.");
            }
        }

        // Determine initial workflow state
        PretWorkflowEtape initialStep = wfSteps.stream()
                .filter(PretWorkflowEtape::isInitialState)
                .findFirst()
                .orElse(wfSteps.isEmpty() ? null : wfSteps.get(0));
        String initialStatus = initialStep != null ? defaultUpper(initialStep.getCode(), "ENVOYE") : "ENVOYE";

        LocalDate today = LocalDate.now(CASABLANCA);
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);

        PretDemande demande = new PretDemande();
        demande.setMemberId(member.adherent().getId());
        demande.setMatricule(member.adherent().getMatricule());
        demande.setVersionId(version.getId());
        demande.setRangeId(formula.rangeId());
        demande.setRibSnapshot(cleanRib(member.adherent().getRib()));
        demande.setGradeSnapshot(member.grade());
        demande.setMemberSnapshotJson(buildMemberSnapshotJson(member));
        demande.setRequestedAmount(calc.grantedAmount());
        demande.setInstalments(calc.instalments());
        demande.setDurationYears(durationYears);
        demande.setRepaymentMode(calc.repaymentMode());
        demande.setStatus(initialStatus);
        demande.setCurrentFrontStep(activeSteps.size());
        demande.setPurpose(clean(req.purpose()));
        demande.setNotarySurname(clean(req.notarySurname()));
        demande.setNotaryGivenName(clean(req.notaryGivenName()));
        demande.setNotaryEmail(clean(req.notaryEmail()));
        demande.setNotaryPhone(clean(req.notaryPhone()));
        demande.setNotaryAddress(clean(req.notaryAddress()));
        // Le RIB du notaire n'est jamais saisi par l'adhérent : il est saisi exclusivement par le gestionnaire métier.
        demande.setNotaryRib(null);
        demande.setCustomParametersJson(writeJsonSafe(submittedParams));
        demande.setInstalmentAmount(calc.instalmentAmount());
        demande.setProcessingFee(calc.processingFee());
        demande.setInsuranceAmount(calc.insuranceAmount());
        demande.setNetDisbursed(calc.netDisbursed());
        demande.setStartDate(calc.firstDueDate());
        demande.setEndDate(calc.lastDueDate());
        demande.setCreatedDate(today);
        demande.setSubmittedDate(today);
        demande.setUpdatedAtUtc(nowUtc);

        String generatedDossierNumber = allocateNextDossierNumber(prestation.getId(), benefitKind);
        demande.setDossierNumber(generatedDossierNumber);
        PretDemande saved = demandeRepo.saveAndFlush(demande);

        // Save dedicated adherent snapshot row in dbo.pret_demande_adherent_snapshot
        adherentSnapshotRepo.save(buildAdherentSnapshotEntity(saved.getId(), member, nowUtc));

        // Section 4 QC : Création de la demande de prêt sur prime -> QC = QC - Montant de l'échéance
        if (!"DON".equals(benefitKind)) {
            quotiteService.deductQuotiteForRequest(
                    member.adherent(), member.population(), saved.getRepaymentMode(), saved.getInstalmentAmount()
            );
        }

        // Save rule evaluation audit rows
        for (EligibilityRuleEvalDto ev : eligibility.evaluations()) {
            if (ev.ruleId() == null) continue;
            PretEvaluationRegle row = new PretEvaluationRegle();
            row.setRequestId(saved.getId());
            row.setRuleId(ev.ruleId());
            row.setResult(ev.passed() ? "PASS" : "FAIL");
            row.setExaminedValue(truncate(ev.examinedValue(), 300));
            row.setComment(truncate(ev.passed() ? "OK" : ev.failureMessage(), 500));
            row.setEvaluatedAtUtc(nowUtc);
            evalRepo.save(row);
        }

        // Save consents
        for (PretEtapeParcoursFront cs : requiredConsents) {
            ConsentSubmissionItem submitted = consentByType.get(cs.getStepType().toUpperCase(Locale.ROOT));
            PretDemandeConsentement c = new PretDemandeConsentement();
            c.setRequestId(saved.getId());
            c.setConsentType(cs.getStepType().toUpperCase(Locale.ROOT));
            c.setAccepted(true);
            c.setAcceptedAtUtc(nowUtc);
            String text = !isBlank(cs.getConsentText())
                    ? cs.getConsentText()
                    : (submitted != null && !isBlank(submitted.consentText()) ? submitted.consentText() : cs.getLabel());
            c.setConsentText(truncate(text, 2000));
            consentRepo.save(c);
        }

        // Link uploaded notary scan (RIB / engagement notarié) if attached at creation
        if (req.notaryDocumentFileId() != null) {
            PretFichierStocke notaryFile = fileRepo.findById(req.notaryDocumentFileId())
                    .orElseThrow(() -> new PretFrontofficeException(HttpStatus.BAD_REQUEST, "FILE_NOT_FOUND",
                            "Fichier scan notaire introuvable (id=" + req.notaryDocumentFileId() + ")."));
            PretDemandeDocument dd = new PretDemandeDocument();
            dd.setRequestId(saved.getId());
            dd.setRequiredDocumentId(null);
            dd.setNature("RIB du notaire / Engagement notarié (scan)");
            dd.setMandatory(true);
            PretDemandeDocument savedNotaryDd = demandeDocRepo.saveAndFlush(dd);

            PretDocumentVersion dv = new PretDocumentVersion();
            dv.setRequestDocumentId(savedNotaryDd.getId());
            dv.setFileId(notaryFile.getId());
            dv.setVersionNumber(1);
            dv.setStatus("DEPOSE");
            dv.setUploadedBy(member.adherent().getId());
            dv.setUploadedAtUtc(nowUtc);
            docVersionRepo.save(dv);
        }

        // Link uploaded documents
        for (PretPieceJustificative doc : phase1Docs) {
            Long fileId = uploadedDocByPieceId.get(doc.getId());
            if (fileId == null) continue;
            PretFichierStocke storedFile = fileRepo.findById(fileId)
                    .orElseThrow(() -> new PretFrontofficeException(HttpStatus.BAD_REQUEST, "FILE_NOT_FOUND",
                            "Fichier téléversé introuvable (id=" + fileId + ")."));
            PretDemandeDocument dd = new PretDemandeDocument();
            dd.setRequestId(saved.getId());
            dd.setRequiredDocumentId(doc.getId());
            dd.setNature(truncate(doc.getLabel(), 200));
            dd.setMandatory(doc.isMandatory());
            PretDemandeDocument savedDd = demandeDocRepo.saveAndFlush(dd);

            PretDocumentVersion dv = new PretDocumentVersion();
            dv.setRequestDocumentId(savedDd.getId());
            dv.setFileId(storedFile.getId());
            dv.setVersionNumber(1);
            dv.setStatus("DEPOSE");
            dv.setUploadedBy(member.adherent().getId());
            dv.setUploadedAtUtc(nowUtc);
            docVersionRepo.save(dv);
        }

        // Save initial workflow status history
        PretDemandeStatutHistorique hist = new PretDemandeStatutHistorique();
        hist.setRequestId(saved.getId());
        hist.setWorkflowStepId(initialStep != null ? initialStep.getId() : null);
        hist.setPreviousStatus(null);
        hist.setNewStatus(initialStatus);
        hist.setActorId(member.adherent().getId());
        hist.setActorName(member.profileDto().fullName());
        hist.setActorRole("ADHERENT");
        hist.setActionAtUtc(nowUtc);
        hist.setComment("Soumission de la demande depuis le portail adhérent.");
        historyRepo.save(hist);

        return buildMemberDemandeDetail(saved);
    }

    @Transactional(readOnly = true)
    public List<MemberDemandeSummaryDto> listMyDemandes(Integer matricule) {
        MemberContext member = eligibilityService.loadMemberContext(matricule);
        List<PretDemande> list = demandeRepo.findByMemberIdOrderByIdDesc(member.adherent().getId());
        return list.stream().map(this::buildMemberDemandeSummary).toList();
    }

    @Transactional(readOnly = true)
    public MemberDemandeDetailDto getMyDemandeDetail(Integer matricule, Long demandeId) {
        MemberContext member = eligibilityService.loadMemberContext(matricule);
        PretDemande demande = demandeRepo.findByIdAndMemberId(demandeId, member.adherent().getId())
                .orElseThrow(() -> new PretFrontofficeException(HttpStatus.NOT_FOUND, "DEMANDE_NOT_FOUND",
                        "Demande introuvable."));
        return buildMemberDemandeDetail(demande);
    }

    @Transactional
    public MemberDemandeDetailDto rescanDocument(
            Integer matricule,
            Long demandeId,
            Long requiredDocumentId,
            Long demandeDocumentId,
            MultipartFile file,
            String comment
    ) {
        MemberContext member = eligibilityService.loadMemberContext(matricule);
        PretDemande demande = demandeRepo.findByIdAndMemberId(demandeId, member.adherent().getId())
                .orElseThrow(() -> new PretFrontofficeException(HttpStatus.NOT_FOUND, "DEMANDE_NOT_FOUND",
                        "Demande introuvable."));

        PretWorkflowEtape currentStep = workflowRepo
                .findByVersionIdAndCodeIgnoreCase(demande.getVersionId(), demande.getStatus())
                .orElse(null);

        boolean canUpload = currentStep != null && (
                "RESCAN_DOC".equalsIgnoreCase(currentStep.getExpectedMemberAction())
                        || "UPLOAD_PHASE2_DOC".equalsIgnoreCase(currentStep.getExpectedMemberAction())
        );
        if (!canUpload) {
            throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "RESCAN_NOT_ALLOWED",
                    "Aucun nouveau scan n’est attendu pour le statut actuel de votre dossier.");
        }

        // Resolve existing PretDemandeDocument first (handles cases where version pieces were re-saved with new IDs
        // or where piece_id is null, e.g. notary RIB document).
        PretDemandeDocument dd = null;
        if (demandeDocumentId != null) {
            dd = demandeDocRepo.findById(demandeDocumentId)
                    .filter(existing -> demande.getId().equals(existing.getRequestId()))
                    .orElse(null);
        }
        if (dd == null && requiredDocumentId != null) {
            dd = demandeDocRepo.findByRequestIdAndRequiredDocumentId(demande.getId(), requiredDocumentId)
                    .orElse(null);
        }
        if (dd == null && requiredDocumentId != null) {
            dd = demandeDocRepo.findById(requiredDocumentId)
                    .filter(existing -> demande.getId().equals(existing.getRequestId()))
                    .orElse(null);
        }
        if (dd == null) {
            if (requiredDocumentId == null) {
                throw new PretFrontofficeException(HttpStatus.NOT_FOUND, "PIECE_NOT_FOUND",
                        "Pièce justificative introuvable.");
            }
            PretPieceJustificative piece = docRepo.findById(requiredDocumentId)
                    .orElseThrow(() -> new PretFrontofficeException(HttpStatus.NOT_FOUND, "PIECE_NOT_FOUND",
                            "Pièce justificative introuvable."));
            PretDemandeDocument created = new PretDemandeDocument();
            created.setRequestId(demande.getId());
            created.setRequiredDocumentId(piece.getId());
            created.setNature(truncate(piece.getLabel(), 200));
            created.setMandatory(piece.isMandatory());
            dd = demandeDocRepo.saveAndFlush(created);
        }

        UploadedFileResponse uploaded = uploadFile(matricule, file);

        List<PretDocumentVersion> existingVersions = docVersionRepo
                .findByRequestDocumentIdOrderByVersionNumberDesc(dd.getId());
        int nextVer = existingVersions.isEmpty() ? 1 : existingVersions.get(0).getVersionNumber() + 1;

        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        PretDocumentVersion dv = new PretDocumentVersion();
        dv.setRequestDocumentId(dd.getId());
        dv.setFileId(uploaded.fileId());
        dv.setVersionNumber(nextVer);
        dv.setStatus("DEPOSE");
        dv.setComment(clean(comment));
        dv.setUploadedBy(member.adherent().getId());
        dv.setUploadedAtUtc(nowUtc);
        docVersionRepo.save(dv);

        // Auto-transition workflow if a transition exists on the current step (e.g. REJETE_RESCAN -> RESCAN)
        String previousStatus = demande.getStatus();
        String targetStatus = resolveFirstTransitionTarget(currentStep);
        if (targetStatus != null && !targetStatus.equalsIgnoreCase(previousStatus)) {
            PretWorkflowEtape nextStep = workflowRepo
                    .findByVersionIdAndCodeIgnoreCase(demande.getVersionId(), targetStatus)
                    .orElse(null);
            demande.setStatus(targetStatus);
            demande.setUpdatedAtUtc(nowUtc);
            demandeRepo.saveAndFlush(demande);

            PretDemandeStatutHistorique hist = new PretDemandeStatutHistorique();
            hist.setRequestId(demande.getId());
            hist.setWorkflowStepId(nextStep != null ? nextStep.getId() : null);
            hist.setPreviousStatus(previousStatus);
            hist.setNewStatus(targetStatus);
            hist.setActorId(member.adherent().getId());
            hist.setActorName(member.profileDto().fullName());
            hist.setActorRole("ADHERENT");
            hist.setActionAtUtc(nowUtc);
            hist.setComment(!isBlank(comment) ? comment.trim() : "Nouveau scan transmis par l’adhérent.");
            historyRepo.save(hist);
        }

        return buildMemberDemandeDetail(demande);
    }

    @Transactional
    public MemberDemandeDetailDto withdrawDemande(Integer matricule, Long demandeId, String reason) {
        MemberContext member = eligibilityService.loadMemberContext(matricule);
        PretDemande demande = demandeRepo.findByIdAndMemberId(demandeId, member.adherent().getId())
                .orElseThrow(() -> new PretFrontofficeException(HttpStatus.NOT_FOUND, "DEMANDE_NOT_FOUND",
                        "Demande introuvable."));
        PretPrestationVersion version = versionRepo.findById(demande.getVersionId()).orElse(null);

        if (version == null || !canWithdraw(version, demande.getStatus())) {
            throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "WITHDRAWAL_NOT_ALLOWED",
                    "Le désistement en ligne n’est pas autorisé à ce stade du traitement.");
        }

        String prev = demande.getStatus();
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        demande.setStatus("DESISTE");
        demande.setWithdrawnDate(LocalDate.now(CASABLANCA));
        demande.setLastMessage(!isBlank(reason) ? reason.trim() : "Désistement effectué par l’adhérent.");
        demande.setUpdatedAtUtc(nowUtc);
        demandeRepo.saveAndFlush(demande);

        // Section 4 QC : Annulation / désistement -> QC = QC + Montant de l'échéance
        String prevUpper = prev != null ? prev.trim().toUpperCase(Locale.ROOT) : "";
        if (!PretQuotiteService.QC_RELEASING_STATUSES.contains(prevUpper)) {
            quotiteService.restoreQuotiteForRequest(
                    member.adherent(), member.population(), demande.getRepaymentMode(), demande.getInstalmentAmount()
            );
        }

        PretWorkflowEtape desisteStep = workflowRepo
                .findByVersionIdAndCodeIgnoreCase(demande.getVersionId(), "DESISTE")
                .orElse(null);
        PretDemandeStatutHistorique hist = new PretDemandeStatutHistorique();
        hist.setRequestId(demande.getId());
        hist.setWorkflowStepId(desisteStep != null ? desisteStep.getId() : null);
        hist.setPreviousStatus(prev);
        hist.setNewStatus("DESISTE");
        hist.setActorId(member.adherent().getId());
        hist.setActorName(member.profileDto().fullName());
        hist.setActorRole("ADHERENT");
        hist.setActionAtUtc(nowUtc);
        hist.setComment(!isBlank(reason) ? reason.trim() : "Désistement en ligne par l’adhérent.");
        historyRepo.save(hist);

        return buildMemberDemandeDetail(demande);
    }

    public record FileDownloadResult(Resource resource, String originalName, String contentType) {}

    @Transactional(readOnly = true)
    public FileDownloadResult downloadOwnFile(Integer matricule, Long fileId) {
        MemberContext member = eligibilityService.loadMemberContext(matricule);
        PretFichierStocke file = fileRepo.findById(fileId)
                .orElseThrow(() -> new PretFrontofficeException(HttpStatus.NOT_FOUND, "FILE_NOT_FOUND",
                        "Fichier introuvable."));
        if (!Objects.equals(file.getUploadedBy(), member.adherent().getId())) {
            throw new PretFrontofficeException(HttpStatus.FORBIDDEN, "ACCESS_DENIED",
                    "Accès refusé à ce fichier.");
        }
        Path path = Paths.get(uploadDir, "pret", file.getStorageKey()).toAbsolutePath().normalize();
        try {
            Resource resource = new UrlResource(path.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new PretFrontofficeException(HttpStatus.NOT_FOUND, "FILE_MISSING_ON_DISK",
                        "Le fichier n’est plus disponible sur le serveur.");
            }
            return new FileDownloadResult(resource, file.getOriginalName(), file.getContentType());
        } catch (IOException e) {
            throw new PretFrontofficeException(HttpStatus.INTERNAL_SERVER_ERROR, "FILE_READ_ERROR",
                    "Erreur de lecture du fichier.");
        }
    }

    // ===== INTERNAL HELPERS =====

    private CatalogPrestationDto buildCatalogPrestationDto(
            PretPrestation p,
            PretPrestationVersion version,
            MemberContext member,
            List<PretDemande> allMemberRequests
    ) {
        List<PretPlageMontant> ranges = rangeRepo.findByVersionIdOrderByDisplayOrderAscIdAsc(version.getId());
        ResolvedFormulaDto formula = eligibilityService.resolveFormula(version, ranges, member);
        List<PretRegleEligibilite> rules = ruleRepo
                .findByVersionIdAndActiveTrueOrderByDisplayOrderAscIdAsc(version.getId());
        List<PretWorkflowEtape> wfSteps = workflowRepo.findByVersionIdOrderByStepOrderAscIdAsc(version.getId());
        Set<String> finalStates = wfSteps.stream().filter(PretWorkflowEtape::isFinalState)
                .map(w -> defaultUpper(w.getCode(), "")).collect(Collectors.toSet());

        List<Long> allVersionIds = versionRepo.findByPrestationIdOrderByIdDesc(p.getId()).stream()
                .map(PretPrestationVersion::getId).toList();
        List<PretDemande> samePrestationReqs = allMemberRequests.stream()
                .filter(d -> allVersionIds.contains(d.getVersionId()))
                .toList();

        List<PretDemande> versionRequests = demandeRepo.findByVersionId(version.getId());
        EligibilityResultDto eligibility = eligibilityService.evaluateEligibility(
                version, ranges, formula, member, rules, samePrestationReqs, allMemberRequests, finalStates,
                null, versionRequests, null
        );

        String benefitKind = formula != null ? formula.benefitKind() : defaultUpper(version.getNature(), "PRET");
        int stepsCount = (int) frontStepRepo.findByVersionIdAndActiveTrueOrderByStepOrderAscIdAsc(version.getId())
                .stream()
                .filter(s -> eligibilityService.matchesApplicability(s.getCondition(), member.population(), benefitKind))
                .filter(s -> !("DON".equals(benefitKind)
                        && ("DURATION_CHOICE".equalsIgnoreCase(s.getStepType())
                        || "CONSENT_DEDUCTION".equalsIgnoreCase(s.getStepType()))))
                .count();

        PretDemande openReq = samePrestationReqs.stream()
                .filter(d -> !finalStates.contains(defaultUpper(d.getStatus(), ""))
                        && !"DESISTE".equalsIgnoreCase(d.getStatus())
                        && !"REJETE".equalsIgnoreCase(d.getStatus())
                        && !"REJETE_METIER".equalsIgnoreCase(d.getStatus()))
                .findFirst().orElse(null);

        return new CatalogPrestationDto(
                p.getId(),
                version.getId(),
                p.getCode(),
                null,
                p.getTemplateLabel(),
                p.getLabel(),
                p.getLabelAr(),
                p.getTagline(),
                p.getTaglineAr(),
                !isBlank(version.getDescription()) ? version.getDescription() : p.getDescription(),
                !isBlank(version.getDescriptionAr()) ? version.getDescriptionAr() : p.getDescriptionAr(),
                p.getIcon(),
                p.getColor(),
                p.getBadge(),
                p.getBadgeAr(),
                version.getCampaignTitle(),
                version.getCampaignTitleAr(),
                version.getVersionNumber(),
                version.getStartDate(),
                version.getStartTime(),
                version.getEndDate(),
                version.getEndTime(),
                defaultUpper(version.getNature(), "PRET"),
                defaultUpper(version.getProcessingMode(), "MANUAL"),
                version.getAnnualRate(),
                version.getBudget(),
                version.getMaxPlaces(),
                readAdvantages(version.getAdvantagesJson()),
                formula,
                eligibility,
                stepsCount,
                openReq != null ? openReq.getId() : null,
                openReq != null ? openReq.getStatus() : null,
                p.isActive(),
                ("PUBLIEE".equalsIgnoreCase(defaultUpper(version.getStatus(), "PUBLIEE"))
                        && eligibilityService.isVersionClosedBySchedule(version))
                        ? "CLOTUREE"
                        : defaultUpper(version.getStatus(), "PUBLIEE")
        );
    }

    private BigDecimal computeAndValidateAmount(
            ResolvedFormulaDto formula,
            BigDecimal requestedAmount,
            BigDecimal declaredBaseAmount
    ) {
        String calcMode = defaultUpper(formula.calculationMode(), "RANGE");
        if ("FIXED".equals(calcMode)) {
            return formula.minAmount().setScale(2, RoundingMode.HALF_UP);
        }
        if ("PERCENTAGE".equals(calcMode)) {
            if (declaredBaseAmount == null || declaredBaseAmount.signum() <= 0) {
                throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "INVALID_DECLARED_AMOUNT",
                        "Veuillez saisir le montant du justificatif pour calculer la prise en charge.");
            }
            BigDecimal pct = formula.percentageRate() != null ? formula.percentageRate() : BigDecimal.ZERO;
            return declaredBaseAmount.multiply(pct)
                    .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
        }
        // RANGE mode
        if (requestedAmount == null) {
            throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "AMOUNT_REQUIRED",
                    "Veuillez choisir un montant.");
        }
        BigDecimal amt = requestedAmount.setScale(2, RoundingMode.HALF_UP);
        if (amt.compareTo(formula.minAmount()) < 0 || amt.compareTo(formula.maxAmount()) > 0) {
            throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "AMOUNT_OUT_OF_RANGE",
                    "Le montant doit être compris entre " + formula.minAmount() + " DH et " + formula.maxAmount() + " DH.");
        }
        if (formula.stepAmount() != null && formula.stepAmount().signum() > 0) {
            BigDecimal remainder = amt.subtract(formula.minAmount()).remainder(formula.stepAmount());
            if (remainder.signum() != 0) {
                throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "INVALID_STEP_AMOUNT",
                        "Le montant doit respecter le palier de " + formula.stepAmount() + " DH.");
            }
        }
        return amt;
    }

    private AmortizationPreviewResponse calculateAmortization(
            PretPrestationVersion version,
            ResolvedFormulaDto formula,
            MemberContext member,
            BigDecimal grantedAmount,
            Integer requestedInstalments,
            String requestedRepaymentMode
    ) {
        String benefitKind = formula.benefitKind();
        List<PretChargePrestation> applicableCharges = chargeRepo.findByVersionIdOrderByIdAsc(version.getId())
                .stream()
                .filter(c -> eligibilityService.matchesApplicability(c.getBeneficiaryType(), member.population(), benefitKind))
                .toList();

        if ("DON".equals(benefitKind)) {
            BigDecimal[] donCharges = computeChargesForDossier(
                    applicableCharges, grantedAmount, 0, 0.0, 0.0, "NONE", member
            );
            BigDecimal processingFee = donCharges[0];
            BigDecimal insuranceAmount = donCharges[1];
            BigDecimal totalCharges = processingFee.add(insuranceAmount).setScale(2, RoundingMode.HALF_UP);
            BigDecimal netDisbursed = grantedAmount.subtract(totalCharges).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            return new AmortizationPreviewResponse(
                    "DON", grantedAmount, 0, "NONE", "NONE", BigDecimal.ZERO,
                    BigDecimal.ZERO, processingFee, insuranceAmount, totalCharges, netDisbursed,
                    null, null, List.of(),
                    false, null, null, null, true, null, null
            );
        }

        // PRET: resolve repayment option (prefer options linked to the selected formula's rangeId, fallback to global)
        List<PretOptionRemboursement> allPopOptions = repaymentRepo.findByVersionIdOrderByIdAsc(version.getId())
                .stream()
                .filter(o -> eligibilityService.matchesApplicability(o.getBeneficiaryType(), member.population(), "PRET"))
                .toList();
        List<PretOptionRemboursement> linkedOptions = formula.rangeId() != null
                ? allPopOptions.stream().filter(o -> formula.rangeId().equals(o.getRangeId())).toList()
                : List.of();
        List<PretOptionRemboursement> options = !linkedOptions.isEmpty()
                ? linkedOptions
                : allPopOptions.stream().filter(o -> o.getRangeId() == null).toList();
        if (options.isEmpty()) {
            options = allPopOptions;
        }
        PretOptionRemboursement opt = options.stream()
                .filter(o -> requestedRepaymentMode != null && requestedRepaymentMode.equalsIgnoreCase(o.getMode()))
                .findFirst()
                .orElse(options.isEmpty() ? null : options.get(0));

        String mode = opt != null ? opt.getMode() : ("RETIRED".equals(member.population()) ? "PENSION" : "PRIME");
        String frequency = opt != null ? opt.getFrequency() : ("RETIRED".equals(member.population()) ? "MONTHLY" : "BIMONTHLY");
        int minInst = opt != null ? Math.max(1, opt.getMinInstalments()) : 1;
        int configuredMaxInst = opt != null ? Math.max(minInst, opt.getMaxInstalments()) : ("MONTHLY".equalsIgnoreCase(frequency) ? 36 : 18);

        LocalDate today = LocalDate.now(CASABLANCA);
        boolean isPrimeBimonthly = "PRIME".equalsIgnoreCase(mode) || "BIMONTHLY".equalsIgnoreCase(frequency);
        LocalDate firstDueDate = isPrimeBimonthly
                ? PretQuotiteService.computeFirstPrimeDueDate(today, version)
                : nextMonthlyDueDate(today);

        // RG_BiMen_05 & RG_BiMen_06 : plafonner les échéances sur prime avant date_retraite (hors dernière prime)
        Integer maxByRetirement = ("PRIME".equalsIgnoreCase(mode) && "ACTIVE".equals(member.population()))
                ? PretQuotiteService.computeMaxPrimeInstalmentsBeforeRetirement(firstDueDate, member.adherent().getDate_retraite())
                : null;
        int effectiveMaxInst = maxByRetirement != null ? Math.min(configuredMaxInst, maxByRetirement) : configuredMaxInst;

        if (effectiveMaxInst < minInst) {
            throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "RETIREMENT_DATE_EXCEEDED",
                    "Votre date de retraite (" + member.adherent().getDate_retraite()
                            + ") ne permet pas d’atteindre le nombre minimal d’échéances (" + minInst
                            + ") avant la fin d’activité (maximum autorisé hors dernière prime : " + effectiveMaxInst + ").");
        }

        int inst = requestedInstalments != null ? requestedInstalments : effectiveMaxInst;
        if (inst < minInst || inst > effectiveMaxInst) {
            throw new PretFrontofficeException(HttpStatus.BAD_REQUEST, "INVALID_INSTALMENTS",
                    "Le nombre d’échéances doit être compris entre " + minInst + " et " + effectiveMaxInst
                            + (maxByRetirement != null && maxByRetirement < configuredMaxInst
                            ? " (plafonné par votre date de retraite, hors dernière prime)" : "") + ".");
        }

        BigDecimal annualRate = version.getAnnualRate() != null ? version.getAnnualRate() : BigDecimal.ZERO;
        int periodsPerYear = "MONTHLY".equalsIgnoreCase(frequency) ? 12 : 6;
        double durationYears = (double) inst / periodsPerYear;
        double durationMonths = durationYears * 12.0;

        BigDecimal[] pretCharges = computeChargesForDossier(
                applicableCharges, grantedAmount, inst, durationYears, durationMonths, mode, member
        );
        BigDecimal processingFee = pretCharges[0];
        BigDecimal insuranceAmount = pretCharges[1];
        BigDecimal totalCharges = processingFee.add(insuranceAmount).setScale(2, RoundingMode.HALF_UP);
        BigDecimal netDisbursed = grantedAmount.subtract(totalCharges).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

        double periodRate = annualRate.doubleValue() / 100.0 / periodsPerYear;

        BigDecimal instalmentAmt;
        if (periodRate == 0.0) {
            instalmentAmt = grantedAmount.divide(BigDecimal.valueOf(inst), 2, RoundingMode.HALF_UP);
        } else {
            double factor = Math.pow(1.0 + periodRate, inst);
            double raw = grantedAmount.doubleValue() * (periodRate * factor) / (factor - 1.0);
            instalmentAmt = BigDecimal.valueOf(raw).setScale(2, RoundingMode.HALF_UP);
        }

        List<AmortizationLineDto> schedule = new ArrayList<>();
        BigDecimal balance = grantedAmount;
        LocalDate dueDate = firstDueDate;
        for (int i = 1; i <= inst; i++) {
            BigDecimal interest = periodRate == 0.0
                    ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                    : balance.multiply(BigDecimal.valueOf(periodRate), MathContext.DECIMAL64).setScale(2, RoundingMode.HALF_UP);
            BigDecimal principal;
            BigDecimal lineAmt;
            if (i == inst) {
                principal = balance;
                lineAmt = principal.add(interest).setScale(2, RoundingMode.HALF_UP);
            } else {
                lineAmt = instalmentAmt;
                principal = lineAmt.subtract(interest).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            }
            BigDecimal remainingBeforeInstalment = balance.setScale(2, RoundingMode.HALF_UP);
            balance = balance.subtract(principal).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            schedule.add(new AmortizationLineDto(i, dueDate, lineAmt, principal, interest, remainingBeforeInstalment));
            LocalDate next = "MONTHLY".equalsIgnoreCase(frequency) ? dueDate.plusMonths(1) : dueDate.plusMonths(2);
            dueDate = next.withDayOfMonth(next.lengthOfMonth());
        }

        LocalDate firstDue = schedule.isEmpty() ? null : schedule.get(0).dueDate();
        LocalDate lastDue = schedule.isEmpty() ? null : schedule.get(schedule.size() - 1).dueDate();

        // Contrôle 3.2 : QC − Montant de l'échéance > seuil paramétré (pour précompte sur prime uniquement)
        boolean qcApplicable = false;
        BigDecimal currentQc = null;
        BigDecimal qcAfterInstalment = null;
        BigDecimal qcThreshold = null;
        boolean qcCompliant = true;
        String qcMessage = null;

        if ("PRIME".equalsIgnoreCase(mode)) {
            PretQuotiteService.QuotiteSnapshot qcSnap = quotiteService.computeQuotite(member.adherent(), member.population());
            if (qcSnap.eligiblePrecomptePrime()) {
                qcApplicable = true;
                qcThreshold = resolveQcThreshold(version.getId());
                if (!qcSnap.quotiteAvailable()) {
                    qcCompliant = false;
                    qcMessage = "Quotité cessible non renseignée pour votre profil.";
                } else {
                    currentQc = qcSnap.quotiteCessible();
                    qcAfterInstalment = currentQc.subtract(instalmentAmt).setScale(2, RoundingMode.HALF_UP);
                    qcCompliant = qcAfterInstalment.compareTo(qcThreshold) > 0;
                    if (!qcCompliant) {
                        qcMessage = String.format(Locale.FRANCE,
                                "Quotité cessible insuffisante : après cette échéance (%.2f DH), votre QC restante (%.2f DH) doit être strictement supérieure au seuil de %.2f DH. Augmentez le nombre d’échéances ou réduisez le montant.",
                                instalmentAmt.doubleValue(), qcAfterInstalment.doubleValue(), qcThreshold.doubleValue());
                    }
                }
            }
        }

        return new AmortizationPreviewResponse(
                "PRET", grantedAmount, inst, mode, frequency, annualRate,
                instalmentAmt, processingFee, insuranceAmount, totalCharges, netDisbursed,
                firstDue, lastDue, schedule,
                qcApplicable, currentQc, qcAfterInstalment, qcThreshold, qcCompliant, qcMessage, maxByRetirement
        );
    }

    private BigDecimal[] computeChargesForDossier(
            List<PretChargePrestation> applicableCharges,
            BigDecimal grantedAmount,
            int instalments,
            double durationYears,
            double durationMonths,
            String repaymentMode,
            MemberContext member
    ) {
        BigDecimal processingFee = BigDecimal.ZERO;
        BigDecimal insuranceAmount = BigDecimal.ZERO;
        for (PretChargePrestation c : applicableCharges) {
            if (!matchesChargeConditions(c, grantedAmount, instalments, durationYears, durationMonths, repaymentMode, member)) {
                continue;
            }
            BigDecimal val = BigDecimal.ZERO;
            if (c.getRatePercent() != null && c.getRatePercent().signum() > 0) {
                val = val.add(grantedAmount.multiply(c.getRatePercent())
                        .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP));
            }
            if (c.getFixedAmount() != null && c.getFixedAmount().signum() > 0) {
                val = val.add(c.getFixedAmount().setScale(2, RoundingMode.HALF_UP));
            }
            if ("ASSURANCE".equalsIgnoreCase(c.getChargeType())) {
                insuranceAmount = insuranceAmount.add(val);
            } else {
                processingFee = processingFee.add(val);
            }
        }
        return new BigDecimal[]{processingFee, insuranceAmount};
    }

    /** Évalue les conditions dynamiques d'application d'une charge (durée, montant, échéances, échelle, mode). */
    private boolean matchesChargeConditions(
            PretChargePrestation c,
            BigDecimal grantedAmount,
            int instalments,
            double durationYears,
            double durationMonths,
            String repaymentMode,
            MemberContext member
    ) {
        if (c.getMinCapital() != null && grantedAmount.compareTo(c.getMinCapital()) < 0) return false;
        if (c.getMaxCapital() != null && grantedAmount.compareTo(c.getMaxCapital()) > 0) return false;

        String field = c.getConditionField() != null ? c.getConditionField().trim().toUpperCase(Locale.ROOT) : "";
        if (field.isEmpty() || "NONE".equals(field)) {
            return true;
        }

        String op = defaultUpper(c.getConditionOperator(), "GTE");
        String val1 = c.getConditionValue() != null ? c.getConditionValue().trim() : "";
        String val2 = c.getConditionValueMax() != null ? c.getConditionValueMax().trim() : "";
        if (val1.isEmpty()) return true;

        if ("REPAYMENT_MODE".equals(field)) {
            String actualMode = repaymentMode != null ? repaymentMode.trim().toUpperCase(Locale.ROOT) : "";
            boolean eq = actualMode.equalsIgnoreCase(val1);
            return "NEQ".equals(op) ? !eq : eq;
        }

        Double actualNum = switch (field) {
            case "DURATION_YEARS" -> durationYears;
            case "DURATION_MONTHS" -> durationMonths;
            case "INSTALMENTS" -> (double) instalments;
            case "AMOUNT" -> grantedAmount.doubleValue();
            case "GRADE" -> member.grade() != null ? member.grade().doubleValue() : null;
            default -> null;
        };
        if (actualNum == null) return false;

        Double ref1 = tryParseDouble(val1);
        if (ref1 == null) return true;
        double eps = 0.0001;
        return switch (op) {
            case "BETWEEN" -> {
                Double ref2 = tryParseDouble(val2);
                if (ref2 == null) yield actualNum >= ref1 - eps;
                yield actualNum >= ref1 - eps && actualNum <= ref2 + eps;
            }
            case "GT" -> actualNum > ref1 + eps;
            case "GTE" -> actualNum >= ref1 - eps;
            case "LT" -> actualNum < ref1 - eps;
            case "LTE" -> actualNum <= ref1 + eps;
            case "EQ" -> Math.abs(actualNum - ref1) <= eps;
            case "NEQ" -> Math.abs(actualNum - ref1) > eps;
            default -> true;
        };
    }

    private Double tryParseDouble(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return Double.parseDouble(s.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private BigDecimal resolveQcThreshold(Long versionId) {
        return ruleRepo.findByVersionIdAndActiveTrueOrderByDisplayOrderAscIdAsc(versionId).stream()
                .filter(r -> "QUOTITE_MIN_REMAINING".equalsIgnoreCase(r.getRuleType()))
                .map(PretRegleEligibilite::getReferenceValue)
                .filter(v -> v != null && !v.isBlank())
                .findFirst()
                .map(v -> {
                    try {
                        return new BigDecimal(v.trim().replace(',', '.')).setScale(2, RoundingMode.HALF_UP);
                    } catch (NumberFormatException e) {
                        return new BigDecimal("1500.00");
                    }
                })
                .orElse(new BigDecimal("1500.00"));
    }

    private LocalDate nextMonthlyDueDate(LocalDate from) {
        LocalDate next = from.plusMonths(1).withDayOfMonth(1);
        return next.withDayOfMonth(next.lengthOfMonth());
    }

    private MemberDemandeSummaryDto buildMemberDemandeSummary(PretDemande d) {
        PretPrestationVersion version = versionRepo.findById(d.getVersionId()).orElse(null);
        PretPrestation prestation = version != null
                ? prestationRepo.findById(version.getPrestationId()).orElse(null)
                : null;
        PretWorkflowEtape wf = workflowRepo
                .findByVersionIdAndCodeIgnoreCase(d.getVersionId(), d.getStatus())
                .orElse(null);

        boolean isDesiste = "DESISTE".equalsIgnoreCase(d.getStatus());
        String frontLabel = wf != null && !isBlank(wf.getFrontofficeLabel()) && !"DESISTE".equalsIgnoreCase(wf.getFrontofficeLabel().trim())
                ? wf.getFrontofficeLabel()
                : (isDesiste ? "Désisté" : d.getStatus());
        String frontLabelAr = wf != null
                ? wf.getFrontofficeLabelAr()
                : (isDesiste ? "تم التراجع" : null);
        String frontDesc = wf != null
                ? wf.getFrontDescription()
                : (isDesiste ? "Vous vous êtes désisté de cette demande." : null);
        String badge = wf != null
                ? wf.getBadgeKind()
                : (isDesiste ? "danger" : "neutral");
        String memberAction = wf != null
                ? defaultUpper(wf.getExpectedMemberAction(), "WAIT")
                : (isDesiste ? "NONE" : "WAIT");
        boolean finalState = isDesiste || (wf != null && wf.isFinalState());
        boolean withdrawable = version != null && !finalState && canWithdraw(version, d.getStatus());

        return new MemberDemandeSummaryDto(
                d.getId(),
                d.getDossierNumber(),
                d.getVersionId(),
                prestation != null ? prestation.getCode() : null,
                prestation != null ? prestation.getLabel() : "Prestation",
                prestation != null ? prestation.getLabelAr() : null,
                version != null ? version.getCampaignTitle() : null,
                version != null ? defaultUpper(version.getNature(), "PRET") : "PRET",
                d.getRequestedAmount(),
                d.getInstalments(),
                d.getRepaymentMode(),
                d.getInstalmentAmount(),
                d.getNetDisbursed(),
                d.getStatus(),
                frontLabel,
                frontLabelAr,
                frontDesc,
                badge,
                memberAction,
                withdrawable,
                finalState,
                d.getSubmittedDate(),
                d.getUpdatedAtUtc()
        );
    }

    private MemberDemandeDetailDto buildMemberDemandeDetail(PretDemande d) {
        MemberDemandeSummaryDto summary = buildMemberDemandeSummary(d);
        List<PretWorkflowEtape> allWfSteps = workflowRepo.findByVersionIdOrderByStepOrderAscIdAsc(d.getVersionId());
        Map<String, PretWorkflowEtape> wfByCode = allWfSteps
                .stream()
                .collect(Collectors.toMap(w -> defaultUpper(w.getCode(), ""), w -> w, (a, b) -> a));
        List<WorkflowStepDto> workflowSteps = new ArrayList<>(
                allWfSteps.stream().map(this::toWorkflowStepDto).toList()
        );
        if ("DESISTE".equalsIgnoreCase(d.getStatus()) && !wfByCode.containsKey("DESISTE")) {
            int nextOrder = workflowSteps.stream()
                    .map(WorkflowStepDto::stepOrder)
                    .filter(Objects::nonNull)
                    .max(Integer::compareTo)
                    .orElse(0) + 1;
            workflowSteps.add(new WorkflowStepDto(
                    -1L,
                    "DESISTE",
                    "Désisté",
                    "تم التراجع",
                    "Vous vous êtes désisté de cette demande.",
                    "تم تسجيل تراجعكم عن هذا الطلب.",
                    nextOrder,
                    "ADHERENT",
                    "NONE",
                    "ALL",
                    "danger",
                    false,
                    true
            ));
        }

        List<PretDemandeMotifRejet> rawRejections = demandeMotifRejetRepo
                .findByRequestIdOrderByRecordedAtUtcDescIdDesc(d.getId());
        Map<Long, PretMotifRejet> motifsById = rawRejections.isEmpty()
                ? Map.of()
                : motifRejetRepo.findAllById(
                        rawRejections.stream().map(PretDemandeMotifRejet::getReasonId).collect(Collectors.toSet())
                ).stream().collect(Collectors.toMap(PretMotifRejet::getId, m -> m, (a, b) -> a));
        List<DemandeRejectionDto> rejections = rawRejections.stream()
                .map(r -> {
                    PretMotifRejet m = motifsById.get(r.getReasonId());
                    return new DemandeRejectionDto(
                            r.getId(),
                            m != null ? m.getCode() : null,
                            m != null ? m.getLabel() : "Motif non précisé",
                            m != null ? m.getLabelAr() : null,
                            r.getComment(),
                            r.getRecordedAtUtc()
                    );
                }).toList();

        Map<Long, PretPieceJustificative> piecesById = docRepo.findByVersionIdOrderByDisplayOrderAscIdAsc(d.getVersionId())
                .stream()
                .collect(Collectors.toMap(PretPieceJustificative::getId, p -> p, (a, b) -> a));

        List<DemandeDocumentItemDto> docs = demandeDocRepo.findByRequestIdOrderByIdAsc(d.getId()).stream()
                .map(dd -> {
                    PretPieceJustificative piece = piecesById.get(dd.getRequiredDocumentId());
                    List<PretDocumentVersion> vers = docVersionRepo
                            .findByRequestDocumentIdOrderByVersionNumberDesc(dd.getId());
                    PretDocumentVersion latest = vers.isEmpty() ? null : vers.get(0);
                    PretFichierStocke file = latest != null ? fileRepo.findById(latest.getFileId()).orElse(null) : null;
                    return new DemandeDocumentItemDto(
                            dd.getId(),
                            dd.getRequiredDocumentId(),
                            piece != null ? piece.getCode() : null,
                            dd.getNature(),
                            dd.isMandatory(),
                            piece != null ? piece.getDocumentPhase() : "PHASE_1",
                            latest != null ? latest.getFileId() : null,
                            file != null ? file.getOriginalName() : null,
                            latest != null ? latest.getVersionNumber() : null,
                            latest != null ? latest.getStatus() : null,
                            latest != null ? latest.getUploadedAtUtc() : null
                    );
                }).toList();

        List<DemandeHistoryItemDto> history = historyRepo
                .findByRequestIdOrderByActionAtUtcDescIdDesc(d.getId()).stream()
                .map(h -> {
                    String newStatusUpper = defaultUpper(h.getNewStatus(), "");
                    PretWorkflowEtape st = wfByCode.get(newStatusUpper);
                    String label = st != null
                            ? st.getFrontofficeLabel()
                            : ("DESISTE".equals(newStatusUpper) ? "Désisté" : h.getNewStatus());
                    return new DemandeHistoryItemDto(
                            h.getId(),
                            h.getPreviousStatus(),
                            h.getNewStatus(),
                            label,
                            h.getActorName(),
                            h.getActorRole(),
                            h.getComment(),
                            h.getActionAtUtc()
                    );
                }).toList();

        DemandeContractDto contractDto = contratRepo.findByRequestId(d.getId())
                .map(c -> {
                    List<DemandeScheduleLineDto> lines = echeancierRepo
                            .findFirstByContractIdOrderByVersionDesc(c.getId())
                            .map(ech -> {
                                List<PretEcheance> rawLines = echeanceRepo.findByScheduleIdOrderByNumberAsc(ech.getId());
                                List<DemandeScheduleLineDto> built = new ArrayList<>(rawLines.size());
                                BigDecimal rem = c.getGrantedAmount() != null
                                        ? c.getGrantedAmount().setScale(2, RoundingMode.HALF_UP)
                                        : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                                for (PretEcheance l : rawLines) {
                                    BigDecimal remBefore = rem;
                                    BigDecimal princ = l.getPrincipal() != null ? l.getPrincipal() : BigDecimal.ZERO;
                                    rem = rem.subtract(princ).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
                                    built.add(new DemandeScheduleLineDto(
                                            l.getNumber(), l.getDueDate(), l.getAmount(),
                                            l.getPrincipal(), l.getCharges(), l.getStatus(), remBefore
                                    ));
                                }
                                return built;
                            })
                            .orElse(List.of());
                    return new DemandeContractDto(
                            c.getId(), c.getContractNumber(), c.getGrantedAmount(), c.getInstalments(),
                            c.getRate(), c.getFees(), c.getInsurance(), c.getContribution(),
                            c.getEffectiveDate(), c.getStatus(), lines
                    );
                }).orElse(null);

        return new MemberDemandeDetailDto(
                summary,
                d.getRibSnapshot(),
                d.getGradeSnapshot(),
                d.getPurpose(),
                d.getProcessingFee(),
                d.getInsuranceAmount(),
                d.getStartDate(),
                d.getEndDate(),
                d.getLastMessage(),
                readStringMap(d.getCustomParametersJson()),
                docs,
                history,
                contractDto,
                workflowSteps,
                rejections
        );
    }

    private WorkflowStepDto toWorkflowStepDto(PretWorkflowEtape w) {
        return new WorkflowStepDto(
                w.getId(),
                w.getCode(),
                w.getFrontofficeLabel(),
                w.getFrontofficeLabelAr(),
                w.getFrontDescription(),
                w.getFrontDescriptionAr(),
                w.getStepOrder(),
                w.getResponsibleRole(),
                defaultUpper(w.getExpectedMemberAction(), "NONE"),
                defaultUpper(w.getCondition(), "ALL"),
                w.getBadgeKind(),
                w.isInitialState(),
                w.isFinalState()
        );
    }

    private boolean canWithdraw(PretPrestationVersion version, String currentStatus) {
        if (!version.isAllowWithdrawal()) return false;
        List<String> allowed = parseCsv(version.getWithdrawalStatuses());
        return allowed.stream().anyMatch(s -> s.equalsIgnoreCase(currentStatus));
    }

    private String resolveFirstTransitionTarget(PretWorkflowEtape step) {
        if (step == null || isBlank(step.getTransitionsJson())) return null;
        try {
            List<Map<String, Object>> list = mapper.readValue(step.getTransitionsJson(), new TypeReference<>() {});
            if (list != null && !list.isEmpty()) {
                Object target = list.get(0).get("targetStateCode");
                return target != null ? target.toString().trim().toUpperCase(Locale.ROOT) : null;
            }
        } catch (Exception ignored) {}
        return null;
    }

    private List<AdvantageDto> readAdvantages(String json) {
        if (isBlank(json)) return List.of();
        try {
            List<AdvantageDto> list = mapper.readValue(json, new TypeReference<>() {});
            return list != null ? list : List.of();
        } catch (Exception e) {
            return List.of();
        }
    }

    private List<String> readStringList(String json) {
        if (isBlank(json)) return List.of();
        try {
            List<String> list = mapper.readValue(json, new TypeReference<>() {});
            return list != null ? list : List.of();
        } catch (Exception e) {
            return List.of();
        }
    }

    private Map<String, String> readStringMap(String json) {
        if (isBlank(json)) return Map.of();
        try {
            Map<String, String> map = mapper.readValue(json, new TypeReference<>() {});
            return map != null ? map : Map.of();
        } catch (Exception e) {
            return Map.of();
        }
    }

    private PretDemandeAdherentSnapshot buildAdherentSnapshotEntity(
            Long requestId,
            MemberContext member,
            LocalDateTime nowUtc
    ) {
        Adherent a = member.adherent();
        PretDemandeAdherentSnapshot s = new PretDemandeAdherentSnapshot();
        s.setRequestId(requestId);
        s.setMemberId(a.getId());
        s.setMatricule(a.getMatricule());
        s.setNom(truncate(a.getNom_adherent(), 160));
        s.setPrenom(truncate(a.getPrenom_adherent(), 160));
        s.setNomComplet(truncate(
                member.profileDto() != null ? member.profileDto().fullName() : a.getNom_prenom_adherent(), 320
        ));
        s.setNomAr(truncate(a.getNom_ar(), 255));
        s.setPrenomAr(truncate(a.getPrenom_ar(), 255));
        s.setCin(truncate(a.getCin(), 40));
        s.setPopulation(truncate(member.population(), 30));
        s.setStatutAdministratif("RETIRED".equalsIgnoreCase(member.population()) ? "Retraité" : "Actif");
        s.setEchelle(truncate(a.getEchelle(), 20));
        s.setGradeNum(member.grade());
        s.setEchelon(truncate(a.getEchelon(), 20));
        s.setRib(cleanRib(a.getRib()));
        s.setStatutRib(truncate(a.getStatut_rib(), 40));
        s.setEmail(truncate(a.getEmail(), 255));
        s.setGsm(truncate(a.getGsm(), 40));
        s.setAdresse(a.getAdresse());
        s.setDirection(truncate(a.getDirection(), 60));
        s.setService(truncate(a.getService(), 60));
        s.setFonction(truncate(a.getFonction(), 160));
        s.setSituationFamille(truncate(a.getSituation_famille(), 60));
        s.setGenre(truncate(a.getGenre(), 30));
        s.setDateNaissance(a.getDate_naissance());
        s.setDateRecrutement(a.getDate_recrutement());
        s.setDateRetraite(a.getDate_retraite());
        s.setDateAdhesion(a.getDate_adhesion());
        s.setQuotiteCessible(
                member.situation() != null && member.situation().getQuotiteCessible() != null
                        ? BigDecimal.valueOf(member.situation().getQuotiteCessible()).setScale(2, RoundingMode.HALF_UP)
                        : null
        );
        s.setCapturedAtUtc(nowUtc);
        return s;
    }

    private String buildMemberSnapshotJson(MemberContext member) {
        Adherent a = member.adherent();
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("matricule", a.getMatricule());
        snap.put("nom", a.getNom_adherent());
        snap.put("prenom", a.getPrenom_adherent());
        snap.put("nomComplet", member.profileDto() != null ? member.profileDto().fullName() : a.getNom_prenom_adherent());
        snap.put("cin", a.getCin());
        snap.put("population", member.population());
        snap.put("statutAdministratif", "RETIRED".equalsIgnoreCase(member.population()) ? "Retraité" : "Actif");
        snap.put("echelle", member.grade() != null ? member.grade() : a.getEchelle());
        snap.put("gradeLabel", member.profileDto() != null ? member.profileDto().gradeLabel() : null);
        snap.put("echelon", a.getEchelon());
        snap.put("rib", cleanRib(a.getRib()));
        snap.put("email", a.getEmail());
        snap.put("gsm", a.getGsm());
        snap.put("adresse", a.getAdresse());
        snap.put("direction", a.getDirection());
        snap.put("service", a.getService());
        snap.put("fonction", a.getFonction());
        snap.put("situationFamille", a.getSituation_famille());
        snap.put("genre", a.getGenre());
        snap.put("dateNaissance", a.getDate_naissance() != null ? a.getDate_naissance().toString() : null);
        snap.put("dateRecrutement", a.getDate_recrutement() != null ? a.getDate_recrutement().toString() : null);
        snap.put("dateRetraite", a.getDate_retraite() != null ? a.getDate_retraite().toString() : null);
        snap.put("dateAdhesion", a.getDate_adhesion() != null ? a.getDate_adhesion().toString() : null);
        snap.put("quotiteCessible", member.situation() != null ? member.situation().getQuotiteCessible() : null);
        return writeJsonSafe(snap);
    }

    private String writeJsonSafe(Object obj) {
        try {
            return mapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }

    private static List<String> parseCsv(String csv) {
        if (isBlank(csv)) return List.of();
        return Arrays.stream(csv.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    private static String cleanRib(String rib) {
        if (isBlank(rib)) return null;
        String clean = rib.replaceAll("\\s+", "");
        return clean.length() > 24 ? clean.substring(0, 24) : clean;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(bytes);
            StringBuilder sb = new StringBuilder(64);
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "0".repeat(64);
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    /**
     * Génère de manière atomique et concurrent-safe (verrou pessimiste en base sur la prestation)
     * le prochain numéro de dossier unique au format {PREFIXE}{00001}, jamais réutilisé.
     */
    private String allocateNextDossierNumber(Long prestationId, String benefitKind) {
        PretPrestation lockedPres = prestationRepo.findByIdForUpdate(prestationId)
                .orElseThrow(() -> new PretFrontofficeException(HttpStatus.NOT_FOUND, "PRESTATION_NOT_FOUND",
                        "Prestation introuvable lors de l’attribution du numéro de dossier."));

        String effectivePrefix = resolveEffectivePrefix(lockedPres, benefitKind);
        int startNum = lockedPres.getDossierStartNumber() != null && lockedPres.getDossierStartNumber() >= 1
                ? lockedPres.getDossierStartNumber()
                : 1;
        int nextSeq = (lockedPres.getDossierLastSequence() != null && lockedPres.getDossierLastSequence() >= startNum)
                ? lockedPres.getDossierLastSequence() + 1
                : startNum;

        String candidate = String.format("%s%05d", effectivePrefix, nextSeq);
        while (demandeRepo.existsByDossierNumberIgnoreCase(candidate)) {
            nextSeq++;
            candidate = String.format("%s%05d", effectivePrefix, nextSeq);
        }

        lockedPres.setDossierLastSequence(nextSeq);
        prestationRepo.saveAndFlush(lockedPres);
        return candidate;
    }

    private static String resolveEffectivePrefix(PretPrestation pres, String benefitKind) {
        if (pres.getDossierPrefix() != null && !pres.getDossierPrefix().isBlank()) {
            String cleaned = pres.getDossierPrefix().trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]", "");
            if (!cleaned.isEmpty()) {
                return cleaned.length() > 20 ? cleaned.substring(0, 20) : cleaned;
            }
        }
        if (pres.getCode() != null && !pres.getCode().isBlank()) {
            String[] parts = pres.getCode().trim().toUpperCase(Locale.ROOT).split("[^A-Z0-9]+");
            StringBuilder initials = new StringBuilder();
            for (String part : parts) {
                if (!part.isEmpty()) initials.append(part.charAt(0));
            }
            if (initials.length() >= 2) {
                return initials.substring(0, Math.min(4, initials.length()));
            }
            String compact = pres.getCode().trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
            if (compact.length() >= 2) {
                return compact.substring(0, Math.min(4, compact.length()));
            }
        }
        return "DON".equalsIgnoreCase(benefitKind) ? "DN" : "PR";
    }

    private static String clean(String s) {
        return isBlank(s) ? null : s.trim();
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }

    private static String defaultUpper(String v, String fallback) {
        return isBlank(v) ? fallback : v.trim().toUpperCase(Locale.ROOT);
    }
}
