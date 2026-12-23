package ma.gov.finances.fos.backendprestation.pret.dto;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class PretFrontofficeDtos {
    private PretFrontofficeDtos() {}

    public record MemberProfileDto(
            Long id,
            Integer matricule,
            String fullName,
            String fullNameAr,
            String cin,
            String email,
            String gsm,
            String adresse,
            String rib,
            String ribStatus,
            String population,        // ACTIVE | RETIRED
            Integer grade,            // 1..12 (12 = HE)
            String gradeRaw,          // e.g. "10", "HE"
            String gradeLabel,
            String direction,
            String genre,
            String situationFamille,
            LocalDate dateNaissance,
            LocalDate dateAdhesion,
            LocalDate dateRetraite,
            boolean hasImpayes,
            Integer nbrEnfants
    ) {}

    public record AdvantageDto(
            String icon,
            String titleFr,
            String titleAr,
            String descFr,
            String descAr
    ) {}

    public record ResolvedFormulaDto(
            Long rangeId,
            String label,
            String labelAr,
            String benefitKind,       // PRET | DON
            String beneficiaryType,   // ALL | ACTIVE | RETIRED
            String calculationMode,   // RANGE | FIXED | PERCENTAGE
            BigDecimal minAmount,
            BigDecimal maxAmount,
            BigDecimal stepAmount,
            BigDecimal percentageRate,
            Integer maxYears,
            Integer maxMonths,
            Integer allocatedPlaces,
            BigDecimal allocatedBudget
    ) {}

    public record EligibilityRuleEvalDto(
            Long ruleId,
            String code,
            String ruleType,
            String label,
            String labelAr,
            boolean passed,
            String effect,            // BLOQUANT | AVERTISSEMENT
            String examinedValue,
            String failureMessage,
            String failureMessageAr
    ) {}

    public record EligibilityResultDto(
            boolean eligible,
            List<String> blockingMessages,
            List<String> blockingMessagesAr,
            List<EligibilityRuleEvalDto> evaluations
    ) {}

    public record CatalogPrestationDto(
            Long prestationId,
            Long versionId,
            String code,
            String typeCode,
            String typeLabel,
            String label,
            String labelAr,
            String tagline,
            String taglineAr,
            String description,
            String descriptionAr,
            String icon,
            String color,
            String badge,
            String badgeAr,
            String campaignTitle,
            String campaignTitleAr,
            String versionNumber,
            LocalDate startDate,
            String startTime,
            LocalDate endDate,
            String endTime,
            String nature,            // PRET | DON | PRET_DON
            String processingMode,    // MANUAL | AUTOMATIC
            BigDecimal annualRate,
            BigDecimal budget,
            Integer maxPlaces,
            List<AdvantageDto> advantages,
            ResolvedFormulaDto resolvedFormula,
            EligibilityResultDto eligibility,
            int frontStepsCount,
            Long activeRequestId,
            String activeRequestStatus,
            boolean active,
            String versionStatus
    ) {}

    public record RepaymentOptionDto(
            Long id,
            String beneficiaryType,
            String mode,
            Integer minInstalments,
            Integer maxInstalments,
            String frequency,
            Integer minGrade,
            Integer maxGrade,
            BigDecimal amountCap,
            Long rangeId
    ) {}

    public record ChargeDto(
            Long id,
            String code,
            String chargeType,
            BigDecimal ratePercent,
            BigDecimal fixedAmount,
            BigDecimal minCapital,
            BigDecimal maxCapital,
            String beneficiaryType,
            String description,
            String descriptionAr,
            boolean toConfirm,
            String conditionField,
            String conditionOperator,
            String conditionValue,
            String conditionValueMax
    ) {}

    public record CustomParamDto(
            Long id,
            String code,
            String label,
            String labelAr,
            String category,
            String valueType,
            String defaultValue,
            String unit,
            List<String> options,
            boolean required,
            String helpText,
            String helpTextAr,
            String stepCode,
            boolean visibleFront,
            Integer displayOrder
    ) {}

    public record RequiredDocDto(
            Long id,
            String code,
            String label,
            String labelAr,
            String description,
            String descriptionAr,
            boolean mandatory,
            String documentPhase,
            String extensions,
            Long maxSizeBytes,
            String condition,
            Integer displayOrder
    ) {}

    public record WizardStepDto(
            Long id,
            String code,
            String stepType,
            String label,
            String labelAr,
            String description,
            String descriptionAr,
            String consentText,
            String consentTextAr,
            boolean mandatory,
            Integer stepOrder,
            String condition
    ) {}

    public record WorkflowStepDto(
            Long id,
            String code,
            String frontofficeLabel,
            String frontofficeLabelAr,
            String frontDescription,
            String frontDescriptionAr,
            Integer stepOrder,
            String responsibleRole,
            String expectedMemberAction,
            String condition,
            String badgeKind,
            boolean initialState,
            boolean finalState
    ) {}

    public record CatalogDetailDto(
            CatalogPrestationDto prestation,
            MemberProfileDto memberProfile,
            ResolvedFormulaDto resolvedFormula,
            EligibilityResultDto eligibility,
            List<RepaymentOptionDto> repaymentOptions,
            List<ChargeDto> charges,
            List<CustomParamDto> customParameters,
            List<RequiredDocDto> requiredDocuments,
            List<WizardStepDto> frontSteps,
            boolean allowWithdrawal,
            List<String> withdrawalStatuses,
            String notaryRibPhase,
            List<ResolvedFormulaDto> matchingFormulas,
            List<WorkflowStepDto> workflowSteps
    ) {}

    // ===== AMORTIZATION PREVIEW =====

    public record AmortizationPreviewRequest(
            @NotNull Long versionId,
            Long rangeId,
            BigDecimal requestedAmount,
            BigDecimal declaredBaseAmount,
            Integer instalments,
            String repaymentMode
    ) {}

    public record AmortizationLineDto(
            int number,
            LocalDate dueDate,
            BigDecimal amount,
            BigDecimal principal,
            BigDecimal interest,
            BigDecimal remainingBalance
    ) {}

    public record AmortizationPreviewResponse(
            String benefitKind,       // PRET | DON
            BigDecimal grantedAmount,
            Integer instalments,
            String repaymentMode,
            String frequency,
            BigDecimal annualRate,
            BigDecimal instalmentAmount,
            BigDecimal processingFee,
            BigDecimal insuranceAmount,
            BigDecimal totalCharges,
            BigDecimal netDisbursed,
            LocalDate firstDueDate,
            LocalDate lastDueDate,
            List<AmortizationLineDto> schedule,
            boolean qcApplicable,
            BigDecimal currentQc,
            BigDecimal qcAfterInstalment,
            BigDecimal qcThreshold,
            boolean qcCompliant,
            String qcMessage,
            Integer maxInstalmentsByRetirement
    ) {}

    // ===== FILE UPLOAD =====

    public record UploadedFileResponse(
            Long fileId,
            String storageKey,
            String originalName,
            String contentType,
            Long sizeBytes
    ) {}

    // ===== DEMANDE SUBMISSION =====

    public record ConsentSubmissionItem(
            String consentType,
            boolean accepted,
            String consentText
    ) {}

    public record UploadedDocLink(
            Long requiredDocumentId,
            Long fileId
    ) {}

    public record SubmitDemandeRequest(
            @NotNull Long versionId,
            Long rangeId,
            BigDecimal requestedAmount,
            BigDecimal declaredBaseAmount,
            Integer instalments,
            String repaymentMode,
            String purpose,
            String notarySurname,
            String notaryGivenName,
            String notaryEmail,
            String notaryPhone,
            String notaryAddress,
            String notaryRib,
            Long notaryDocumentFileId,
            Map<String, String> customParameters,
            List<ConsentSubmissionItem> consents,
            List<UploadedDocLink> uploadedDocuments
    ) {}

    // ===== MEMBER DEMANDE TRACKING =====

    public record MemberDemandeSummaryDto(
            Long id,
            String dossierNumber,
            Long versionId,
            String prestationCode,
            String prestationLabel,
            String prestationLabelAr,
            String campaignTitle,
            String nature,
            BigDecimal requestedAmount,
            Integer instalments,
            String repaymentMode,
            BigDecimal instalmentAmount,
            BigDecimal netDisbursed,
            String statusCode,
            String frontStatusLabel,
            String frontStatusLabelAr,
            String frontStatusDescription,
            String badgeKind,
            String expectedMemberAction, // WAIT | RESCAN_DOC | UPLOAD_PHASE2_DOC | NONE
            boolean canWithdraw,
            boolean finalState,
            LocalDate submittedDate,
            LocalDateTime updatedAtUtc
    ) {}

    public record DemandeHistoryItemDto(
            Long id,
            String previousStatus,
            String newStatus,
            String frontStatusLabel,
            String actorName,
            String actorRole,
            String comment,
            LocalDateTime actionAtUtc
    ) {}

    public record DemandeDocumentItemDto(
            Long demandeDocumentId,
            Long requiredDocumentId,
            String documentCode,
            String nature,
            boolean mandatory,
            String documentPhase,
            Long latestFileId,
            String latestFileName,
            Integer latestVersionNumber,
            String latestStatus,
            LocalDateTime uploadedAtUtc
    ) {}

    public record DemandeScheduleLineDto(
            Integer number,
            LocalDate dueDate,
            BigDecimal amount,
            BigDecimal principal,
            BigDecimal charges,
            String status,
            BigDecimal remainingBalance
    ) {}

    public record DemandeContractDto(
            Long id,
            String contractNumber,
            BigDecimal grantedAmount,
            Integer instalments,
            BigDecimal rate,
            BigDecimal fees,
            BigDecimal insurance,
            BigDecimal contribution,
            LocalDate effectiveDate,
            String status,
            List<DemandeScheduleLineDto> schedule
    ) {}

    public record DemandeRejectionDto(
            Long id,
            String reasonCode,
            String reasonLabel,
            String reasonLabelAr,
            String comment,
            LocalDateTime recordedAtUtc
    ) {}

    public record MemberDemandeDetailDto(
            MemberDemandeSummaryDto summary,
            String ribSnapshot,
            Integer gradeSnapshot,
            String purpose,
            BigDecimal processingFee,
            BigDecimal insuranceAmount,
            LocalDate startDate,
            LocalDate endDate,
            String lastMessage,
            Map<String, String> customParameters,
            List<DemandeDocumentItemDto> documents,
            List<DemandeHistoryItemDto> history,
            DemandeContractDto contract,
            List<WorkflowStepDto> workflowSteps,
            List<DemandeRejectionDto> rejections
    ) {}

    public record WithdrawDemandeRequest(
            String reason
    ) {}
}
