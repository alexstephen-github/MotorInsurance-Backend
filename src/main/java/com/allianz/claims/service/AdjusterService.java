package com.allianz.claims.service;

import com.allianz.claims.api.dto.request.DamageAssessmentRequest;
import com.allianz.claims.api.dto.request.SettlementSubmitRequest;
import com.allianz.claims.api.dto.response.*;
import com.allianz.claims.config.DepreciationProperties;
import com.allianz.claims.config.FraudRulesProperties;
import com.allianz.claims.config.SettlementProperties;
import com.allianz.claims.domain.entity.*;
import com.allianz.claims.domain.enums.ActivityEventType;
import com.allianz.claims.domain.enums.ClaimStatus;
import com.allianz.claims.domain.enums.SettlementApprovalStatus;
import com.allianz.claims.domain.enums.UserRole;
import com.allianz.claims.exception.BusinessException;
import com.allianz.claims.exception.ResourceNotFoundException;
import com.allianz.claims.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdjusterService {

    private final ClaimRepository claimRepository;
    private final ClaimPartiesRepository claimPartiesRepository;
    private final EvidenceRepository evidenceRepository;
    private final DamageAssessmentRepository damageAssessmentRepository;
    private final FraudFlagRepository fraudFlagRepository;
    private final SettlementRepository settlementRepository;
    private final ActivityService activityService;
    private final FraudRulesProperties fraudRules;
    private final SettlementProperties settlementProperties;
    private final DepreciationProperties depreciationProperties;

    // ── US-05-003 / US-05-004: Damage Assessment ──────────────────────────────

    @Transactional
    public DamageAssessmentResponse saveAssessment(User adjuster, UUID claimId, DamageAssessmentRequest request) {
        Claim claim = findAssignedClaim(adjuster, claimId);

        DamageAssessment assessment = damageAssessmentRepository.findByClaimId(claimId)
                .orElse(DamageAssessment.builder().claim(claim).build());

        assessment.setDamageAreas(request.damageAreas());
        assessment.setSeverity(request.severity());
        assessment.setAssessmentNotes(request.assessmentNotes());
        assessment.setRepairCostEstimate(request.repairCostEstimate());
        assessment.setSavedByAdjuster(adjuster);

        assessment = damageAssessmentRepository.save(assessment);

        activityService.recordEvent(claim, ActivityEventType.ASSESSMENT_SAVED, adjuster,
                "Assessment saved by " + adjuster.getDisplayName());

        // Re-evaluate fraud signals after assessment change
        evaluateAndPersistFraudSignals(claim, assessment);

        log.info("Assessment saved for claimId={} by adjusterId={}", claimId, adjuster.getId());
        return toDamageAssessmentResponse(assessment);
    }

    @Transactional
    public ClaimResponse markAssessed(User adjuster, UUID claimId) {
        Claim claim = findAssignedClaim(adjuster, claimId);

        if (claim.getStatus() != ClaimStatus.UNDER_REVIEW) {
            throw new BusinessException("Claim must be in UNDER_REVIEW status to mark as assessed");
        }

        DamageAssessment assessment = damageAssessmentRepository.findByClaimId(claimId)
                .orElseThrow(() -> new BusinessException("Assessment must be saved before marking as assessed"));

        if (assessment.getSeverity() == null) {
            throw new BusinessException("Severity is required");
        }
        if (assessment.getRepairCostEstimate() == null) {
            throw new BusinessException("Repair cost estimate is required");
        }

        claim.setStatus(ClaimStatus.ASSESSED);
        claim = claimRepository.save(claim);

        activityService.recordEvent(claim, ActivityEventType.CLAIM_ASSESSED, adjuster,
                "Claim marked as assessed by " + adjuster.getDisplayName());

        log.info("Claim {} marked as ASSESSED by adjuster {}", claimId, adjuster.getId());
        return toClaimResponse(claim);
    }

    // ── US-05-005: Fraud Signals ───────────────────────────────────────────────

    @Transactional(readOnly = true)
    public FraudSignalsResponse getFraudSignals(User adjuster, UUID claimId) {
        Claim claim = findAssignedClaim(adjuster, claimId);
        List<FraudFlag> flags = fraudFlagRepository.findByClaimId(claimId);
        return toFraudSignalsResponse(claimId, flags);
    }

    // ── US-05-006: Escalation ──────────────────────────────────────────────────

    @Transactional
    public ClaimResponse escalateClaim(User adjuster, UUID claimId) {
        Claim claim = findAssignedClaim(adjuster, claimId);

        if (claim.getStatus() != ClaimStatus.UNDER_REVIEW) {
            throw new BusinessException("Claim must be in UNDER_REVIEW status to escalate");
        }

        List<FraudFlag> flags = fraudFlagRepository.findByClaimId(claimId);
        if (flags.size() < 2) {
            throw new BusinessException("Claim can only be escalated when 2 or more fraud signals are triggered");
        }

        claim.setStatus(ClaimStatus.ESCALATED);
        claim = claimRepository.save(claim);

        activityService.recordEvent(claim, ActivityEventType.CLAIM_ESCALATED, adjuster,
                "Claim escalated for manager review by " + adjuster.getDisplayName()
                        + " — " + flags.size() + " fraud signals triggered");

        log.info("Claim {} escalated by adjuster {}", claimId, adjuster.getId());
        return toClaimResponse(claim);
    }

    // ── US-05-002: Adjuster Workbench ─────────────────────────────────────────

    @Transactional(readOnly = true)
    public AdjusterWorkbenchResponse getWorkbench(User adjuster, UUID claimId) {
        Claim claim = findAssignedClaim(adjuster, claimId);
        ClaimParties parties = claimPartiesRepository.findByClaimId(claimId).orElse(null);
        List<Evidence> evidenceList = evidenceRepository.findByClaimId(claimId);
        DamageAssessment assessment = damageAssessmentRepository.findByClaimId(claimId).orElse(null);
        List<FraudFlag> flags = fraudFlagRepository.findByClaimId(claimId);
        Settlement latestSettlement = settlementRepository.findTopByClaimIdOrderBySubmittedAtDesc(claimId).orElse(null);

        return new AdjusterWorkbenchResponse(
                claim.getId(),
                claim.getClaimNumber(),
                claim.getPolicy().getPolicyNumber(),
                claim.getPolicy().getPolicyholderName(),
                claim.getPolicy().getVehicleRegistration(),
                claim.getPolicy().getCoverageType(),
                claim.getStatus(),
                claim.getIncidentDate(),
                claim.getIncidentTime(),
                claim.getIncidentLocation(),
                claim.getIncidentDescription(),
                claim.getWeatherConditions(),
                claim.getRoadConditions(),
                parties != null ? toPartiesResponse(parties) : null,
                evidenceList.stream().map(e -> toEvidenceResponse(e, claimId)).toList(),
                assessment != null ? toDamageAssessmentResponse(assessment) : null,
                toFraudSignalsResponse(claimId, flags),
                latestSettlement != null ? toSettlementResponse(latestSettlement) : null,
                claim.getCreatedAt(),
                claim.getUpdatedAt()
        );
    }

    // ── US-06-001: Settlement Calculation ────────────────────────────────────

    @Transactional(readOnly = true)
    public SettlementCalculationResponse calculateSettlement(User adjuster, UUID claimId) {
        Claim claim = findAssignedClaim(adjuster, claimId);

        if (claim.getStatus() != ClaimStatus.ASSESSED) {
            throw new BusinessException("Settlement calculation is only available for claims in ASSESSED status");
        }

        DamageAssessment assessment = damageAssessmentRepository.findByClaimId(claimId)
                .orElseThrow(() -> new BusinessException("No assessment found for claim"));

        BigDecimal repairCost = assessment.getRepairCostEstimate();
        BigDecimal deductible = claim.getPolicy().getDeductible();
        BigDecimal coverageLimit = claim.getPolicy().getCoverageLimit();

        int vehicleAge = calculateVehicleAge(claim.getPolicy());
        int depreciationPct = depreciationProperties.getRateForAge(vehicleAge);
        BigDecimal depreciationAdjustment = repairCost
                .multiply(BigDecimal.valueOf(depreciationPct))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);

        BigDecimal uncapped = repairCost.subtract(deductible).subtract(depreciationAdjustment);
        uncapped = uncapped.max(BigDecimal.ZERO);

        boolean capApplied = uncapped.compareTo(coverageLimit) > 0;
        BigDecimal recommended = capApplied ? coverageLimit : uncapped;

        return new SettlementCalculationResponse(
                claimId,
                repairCost,
                deductible,
                depreciationAdjustment,
                depreciationPct,
                capApplied,
                coverageLimit,
                recommended
        );
    }

    // ── US-06-002: Settlement Submission ─────────────────────────────────────

    @Transactional
    public SettlementResponse submitSettlement(User adjuster, UUID claimId, SettlementSubmitRequest request) {
        Claim claim = findAssignedClaim(adjuster, claimId);

        if (claim.getStatus() != ClaimStatus.ASSESSED && claim.getStatus() != ClaimStatus.REJECTED_BY_MANAGER) {
            throw new BusinessException("Settlement can only be submitted for claims in ASSESSED or REJECTED_BY_MANAGER status");
        }

        boolean hasOverride = request.overrideAmount() != null;
        if (hasOverride && (request.overrideJustification() == null || request.overrideJustification().isBlank())) {
            throw new BusinessException("Justification is required for override");
        }

        SettlementCalculationResponse calc = calculateSettlement(adjuster, claimId);
        BigDecimal finalPayout = hasOverride ? request.overrideAmount() : calc.recommendedPayout();

        Settlement settlement = Settlement.builder()
                .claim(claim)
                .recommendedPayout(calc.recommendedPayout())
                .overrideAmount(request.overrideAmount())
                .overrideJustification(request.overrideJustification())
                .finalPayout(finalPayout)
                .submittedByAdjuster(adjuster)
                .approvalStatus(SettlementApprovalStatus.PENDING)
                .repairCostEstimate(calc.repairCostEstimate())
                .deductibleApplied(calc.deductible())
                .depreciationAdjustment(calc.depreciationAdjustment())
                .coverageCapApplied(calc.coverageLimitCapApplied())
                .build();

        settlement = settlementRepository.save(settlement);

        activityService.recordEvent(claim, ActivityEventType.SETTLEMENT_SUBMITTED, adjuster,
                "Settlement submitted by " + adjuster.getDisplayName()
                        + " — final payout: £" + finalPayout);

        boolean autoApprove = finalPayout.compareTo(settlementProperties.getApprovalThreshold()) < 0;
        if (autoApprove) {
            settlement.setApprovalStatus(SettlementApprovalStatus.AUTO_APPROVED);
            settlement = settlementRepository.save(settlement);
            claim.setStatus(ClaimStatus.APPROVED);
            activityService.recordEvent(claim, ActivityEventType.SETTLEMENT_AUTO_APPROVED, null,
                    "Settlement auto-approved (below threshold £" + settlementProperties.getApprovalThreshold() + ")");
        } else {
            claim.setStatus(ClaimStatus.PENDING_MANAGER_APPROVAL);
        }

        claimRepository.save(claim);
        log.info("Settlement submitted for claimId={}, autoApproved={}", claimId, autoApprove);
        return toSettlementResponse(settlement);
    }

    // ── Fraud Signal Evaluation ───────────────────────────────────────────────

    @Transactional
    public void evaluateAndPersistFraudSignals(Claim claim, DamageAssessment assessment) {
        fraudFlagRepository.deleteByClaimId(claim.getId());

        List<FraudFlag> triggered = new ArrayList<>();

        // Rule 1: Multiple claims same vehicle within window
        OffsetDateTime since = OffsetDateTime.now().minusDays(fraudRules.getMultipleClaimsWindowDays());
        long otherCount = claimRepository.countOtherRecentClaimsByVehicle(
                claim.getPolicy().getVehicleRegistration(), claim.getId(), since);
        if (otherCount >= 1) {
            triggered.add(buildFlag(claim, "RULE_1_MULTIPLE_CLAIMS",
                    "Multiple claims for same vehicle (" + claim.getPolicy().getVehicleRegistration()
                            + ") within " + fraudRules.getMultipleClaimsWindowDays() + " days"));
        }

        // Rule 2: Repair cost >= X% of coverage limit
        if (assessment != null && assessment.getRepairCostEstimate() != null) {
            BigDecimal threshold = claim.getPolicy().getCoverageLimit()
                    .multiply(BigDecimal.valueOf(fraudRules.getCoverageLimitProximityPct()))
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            if (assessment.getRepairCostEstimate().compareTo(threshold) >= 0) {
                triggered.add(buildFlag(claim, "RULE_2_COVERAGE_PROXIMITY",
                        "Amount near/above coverage limit — estimate £" + assessment.getRepairCostEstimate()
                                + " vs limit £" + claim.getPolicy().getCoverageLimit()));
            }
        }

        // Rule 3: Delayed reporting
        long daysBetween = ChronoUnit.DAYS.between(claim.getIncidentDate(), claim.getCreatedAt().toLocalDate());
        if (daysBetween > fraudRules.getDelayedReportingThresholdDays()) {
            triggered.add(buildFlag(claim, "RULE_3_DELAYED_REPORTING",
                    "Delayed reporting — incident on " + claim.getIncidentDate()
                            + ", submitted " + daysBetween + " days later"));
        }

        // Rule 4: Injuries without police report
        claimPartiesRepository.findByClaimId(claim.getId()).ifPresent(parties -> {
            if (Boolean.TRUE.equals(parties.getInjuriesReported())
                    && Boolean.FALSE.equals(parties.getPoliceReportFiled())) {
                triggered.add(buildFlag(claim, "RULE_4_INJURIES_NO_POLICE",
                        "Injuries without police report filed"));
            }
        });

        if (!triggered.isEmpty()) {
            fraudFlagRepository.saveAll(triggered);
            activityService.recordEvent(claim, ActivityEventType.FRAUD_FLAG_TRIGGERED, null,
                    triggered.size() + " fraud signal(s) triggered: "
                            + triggered.stream().map(FraudFlag::getRuleCode).toList());
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Claim findAssignedClaim(User adjuster, UUID claimId) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (adjuster.getRole() == UserRole.CLAIMS_ADJUSTER
                && (claim.getAssignedAdjuster() == null
                || !claim.getAssignedAdjuster().getId().equals(adjuster.getId()))) {
            throw new AccessDeniedException("Claim is not assigned to you");
        }
        return claim;
    }

    private int calculateVehicleAge(Policy policy) {
        int currentYear = LocalDate.now().getYear();
        if (policy.getVehicleYear() != null && policy.getVehicleYear() > 0) {
            return Math.max(0, currentYear - policy.getVehicleYear());
        }
        return 5; // safe default: 20% depreciation band
    }

    private FraudFlag buildFlag(Claim claim, String ruleCode, String description) {
        return FraudFlag.builder()
                .claim(claim)
                .ruleCode(ruleCode)
                .ruleDescription(description)
                .build();
    }

    private FraudSignalsResponse toFraudSignalsResponse(UUID claimId, List<FraudFlag> flags) {
        List<FraudSignalResponse> signals = flags.stream()
                .map(f -> new FraudSignalResponse(f.getRuleCode(), f.getRuleDescription(), f.getTriggeredAt()))
                .toList();
        return new FraudSignalsResponse(claimId, flags.size(), signals);
    }

    private DamageAssessmentResponse toDamageAssessmentResponse(DamageAssessment a) {
        return new DamageAssessmentResponse(
                a.getId(),
                a.getDamageAreas(),
                a.getSeverity(),
                a.getAssessmentNotes(),
                a.getRepairCostEstimate(),
                a.getSavedAt()
        );
    }

    private ClaimPartiesResponse toPartiesResponse(ClaimParties p) {
        return new ClaimPartiesResponse(
                p.getInjuriesReported(),
                p.getPoliceReportFiled(),
                p.getPoliceReportNumber(),
                p.getOtherDriverName(),
                p.getOtherVehicleReg(),
                p.getOtherInsurer()
        );
    }

    private EvidenceResponse toEvidenceResponse(Evidence e, UUID claimId) {
        return new EvidenceResponse(
                e.getId(),
                claimId,
                e.getFileName(),
                e.getFileType(),
                e.getFileSize(),
                "/api/v1/claims/" + claimId + "/evidence/" + e.getId() + "/download",
                e.getUploadedAt()
        );
    }

    public SettlementResponse toSettlementResponse(Settlement s) {
        return new SettlementResponse(
                s.getId(),
                s.getClaim().getId(),
                s.getRecommendedPayout(),
                s.getOverrideAmount(),
                s.getOverrideJustification(),
                s.getFinalPayout(),
                s.getApprovalStatus(),
                s.getRejectionReason(),
                s.getSubmittedAt(),
                s.getDecidedAt()
        );
    }

    private ClaimResponse toClaimResponse(Claim claim) {
        return new ClaimResponse(
                claim.getId(),
                claim.getClaimNumber(),
                claim.getPolicy().getId(),
                claim.getPolicy().getPolicyNumber(),
                claim.getStatus(),
                claim.getIncidentDate(),
                claim.getIncidentLocation(),
                claim.getPolicyholderUser().getId(),
                claim.getAssignedAdjuster() != null ? claim.getAssignedAdjuster().getId() : null,
                claim.getCreatedAt(),
                claim.getUpdatedAt()
        );
    }
}
