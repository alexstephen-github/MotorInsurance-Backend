package com.allianz.claims.service;

import com.allianz.claims.api.dto.request.DamageAssessmentRequest;
import com.allianz.claims.api.dto.response.*;
import com.allianz.claims.config.DepreciationProperties;
import com.allianz.claims.config.FraudRulesProperties;
import com.allianz.claims.config.SettlementProperties;
import com.allianz.claims.domain.entity.*;
import com.allianz.claims.domain.enums.*;
import com.allianz.claims.exception.BusinessException;
import com.allianz.claims.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdjusterServiceTest {

    @Mock private ClaimRepository claimRepository;
    @Mock private ClaimPartiesRepository claimPartiesRepository;
    @Mock private EvidenceRepository evidenceRepository;
    @Mock private DamageAssessmentRepository damageAssessmentRepository;
    @Mock private FraudFlagRepository fraudFlagRepository;
    @Mock private SettlementRepository settlementRepository;
    @Mock private ActivityService activityService;
    @Mock private FraudRulesProperties fraudRules;
    @Mock private SettlementProperties settlementProperties;
    @Mock private DepreciationProperties depreciationProperties;

    @InjectMocks private AdjusterService adjusterService;

    private User adjuster;
    private User policyholder;
    private Policy policy;
    private Claim claim;
    private final UUID claimId = UUID.randomUUID();
    private final UUID adjId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        adjuster = User.builder().id(adjId).email("adj@test.com")
                .role(UserRole.CLAIMS_ADJUSTER).displayName("Alice Chen").build();

        policyholder = User.builder().id(UUID.randomUUID()).email("ph@test.com")
                .role(UserRole.POLICYHOLDER).displayName("John Smith").build();

        policy = Policy.builder()
                .id(UUID.randomUUID()).policyNumber("ALZ-2026-00123")
                .vehicleRegistration("AB12 CDE").policyholderName("John Smith")
                .coverageType("Comprehensive").coverageLimit(BigDecimal.valueOf(50000))
                .deductible(BigDecimal.valueOf(500)).vehicleYear(2020)
                .status(PolicyStatus.ACTIVE).build();

        claim = Claim.builder()
                .id(claimId).claimNumber("CLM-2026-00001")
                .policy(policy).policyholderUser(policyholder)
                .submittedByUser(policyholder).assignedAdjuster(adjuster)
                .status(ClaimStatus.UNDER_REVIEW)
                .incidentDate(LocalDate.now().minusDays(5))
                .incidentTime(LocalTime.of(10, 0))
                .incidentLocation("M6 Motorway")
                .incidentDescription("Rear-end collision")
                .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now())
                .build();
    }

    // ── US-05-003: Save Assessment ────────────────────────────────────────────

    @Test
    void testSaveAssessment_NewAssessment_SavesAndRecordsEvent() {
        DamageAssessmentRequest request = new DamageAssessmentRequest(
                List.of("Front", "Windshield"), DamageSeverity.MODERATE, "Moderate front damage",
                BigDecimal.valueOf(3500));

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(damageAssessmentRepository.findByClaimId(claimId)).thenReturn(Optional.empty());
        when(fraudRules.getMultipleClaimsWindowDays()).thenReturn(30);
        when(fraudRules.getCoverageLimitProximityPct()).thenReturn(90);
        when(fraudRules.getDelayedReportingThresholdDays()).thenReturn(10);
        when(claimRepository.countOtherRecentClaimsByVehicle(any(), any(), any())).thenReturn(0L);
        when(claimPartiesRepository.findByClaimId(any())).thenReturn(Optional.empty());

        DamageAssessment savedAssessment = DamageAssessment.builder()
                .id(UUID.randomUUID()).claim(claim)
                .damageAreas(request.damageAreas()).severity(request.severity())
                .assessmentNotes(request.assessmentNotes())
                .repairCostEstimate(request.repairCostEstimate())
                .savedAt(OffsetDateTime.now()).savedByAdjuster(adjuster).build();

        when(damageAssessmentRepository.save(any())).thenReturn(savedAssessment);

        DamageAssessmentResponse result = adjusterService.saveAssessment(adjuster, claimId, request);

        assertThat(result).isNotNull();
        assertThat(result.severity()).isEqualTo(DamageSeverity.MODERATE);
        assertThat(result.repairCostEstimate()).isEqualByComparingTo(BigDecimal.valueOf(3500));
        verify(activityService).recordEvent(eq(claim), eq(ActivityEventType.ASSESSMENT_SAVED), eq(adjuster), any());
    }

    @Test
    void testSaveAssessment_NotAssignedAdjuster_ThrowsAccessDenied() {
        User otherAdjuster = User.builder().id(UUID.randomUUID()).role(UserRole.CLAIMS_ADJUSTER).build();
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));

        assertThatThrownBy(() -> adjusterService.saveAssessment(otherAdjuster, claimId,
                new DamageAssessmentRequest(List.of("Front"), null, null, null)))
                .isInstanceOf(AccessDeniedException.class);
    }

    // ── US-05-004: Mark Assessed ──────────────────────────────────────────────

    @Test
    void testMarkAssessed_ValidAssessment_TransitionsStatus() {
        DamageAssessment assessment = DamageAssessment.builder()
                .id(UUID.randomUUID()).claim(claim).severity(DamageSeverity.MODERATE)
                .repairCostEstimate(BigDecimal.valueOf(3500))
                .savedAt(OffsetDateTime.now()).savedByAdjuster(adjuster).build();

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(damageAssessmentRepository.findByClaimId(claimId)).thenReturn(Optional.of(assessment));
        when(claimRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ClaimResponse result = adjusterService.markAssessed(adjuster, claimId);

        assertThat(result.status()).isEqualTo(ClaimStatus.ASSESSED);
        verify(activityService).recordEvent(any(), eq(ActivityEventType.CLAIM_ASSESSED), eq(adjuster), any());
    }

    @Test
    void testMarkAssessed_MissingSeverity_ThrowsBusinessException() {
        DamageAssessment assessment = DamageAssessment.builder()
                .id(UUID.randomUUID()).claim(claim).severity(null)
                .repairCostEstimate(BigDecimal.valueOf(3500))
                .savedAt(OffsetDateTime.now()).savedByAdjuster(adjuster).build();

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(damageAssessmentRepository.findByClaimId(claimId)).thenReturn(Optional.of(assessment));

        assertThatThrownBy(() -> adjusterService.markAssessed(adjuster, claimId))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Severity is required");
    }

    @Test
    void testMarkAssessed_MissingRepairCost_ThrowsBusinessException() {
        DamageAssessment assessment = DamageAssessment.builder()
                .id(UUID.randomUUID()).claim(claim).severity(DamageSeverity.MODERATE)
                .repairCostEstimate(null)
                .savedAt(OffsetDateTime.now()).savedByAdjuster(adjuster).build();

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(damageAssessmentRepository.findByClaimId(claimId)).thenReturn(Optional.of(assessment));

        assertThatThrownBy(() -> adjusterService.markAssessed(adjuster, claimId))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Repair cost estimate is required");
    }

    // ── US-05-005: Fraud Signals ──────────────────────────────────────────────

    @Test
    void testGetFraudSignals_NoFlagsTriggered_ReturnsEmptySignals() {
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(fraudFlagRepository.findByClaimId(claimId)).thenReturn(Collections.emptyList());

        FraudSignalsResponse result = adjusterService.getFraudSignals(adjuster, claimId);

        assertThat(result.triggeredCount()).isZero();
        assertThat(result.signals()).isEmpty();
    }

    @Test
    void testGetFraudSignals_FlagsPresent_ReturnsSignals() {
        FraudFlag flag = FraudFlag.builder()
                .id(UUID.randomUUID()).claim(claim)
                .ruleCode("RULE_1_MULTIPLE_CLAIMS")
                .ruleDescription("Multiple claims for same vehicle")
                .triggeredAt(OffsetDateTime.now()).build();

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(fraudFlagRepository.findByClaimId(claimId)).thenReturn(List.of(flag));

        FraudSignalsResponse result = adjusterService.getFraudSignals(adjuster, claimId);

        assertThat(result.triggeredCount()).isEqualTo(1);
        assertThat(result.signals()).hasSize(1);
        assertThat(result.signals().get(0).ruleCode()).isEqualTo("RULE_1_MULTIPLE_CLAIMS");
    }

    // ── US-05-006: Escalation ─────────────────────────────────────────────────

    @Test
    void testEscalateClaim_TwoOrMoreFlags_Escalates() {
        FraudFlag f1 = FraudFlag.builder().id(UUID.randomUUID()).claim(claim)
                .ruleCode("RULE_1").ruleDescription("Rule 1").triggeredAt(OffsetDateTime.now()).build();
        FraudFlag f2 = FraudFlag.builder().id(UUID.randomUUID()).claim(claim)
                .ruleCode("RULE_2").ruleDescription("Rule 2").triggeredAt(OffsetDateTime.now()).build();

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(fraudFlagRepository.findByClaimId(claimId)).thenReturn(List.of(f1, f2));
        when(claimRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ClaimResponse result = adjusterService.escalateClaim(adjuster, claimId);

        assertThat(result.status()).isEqualTo(ClaimStatus.ESCALATED);
        verify(activityService).recordEvent(any(), eq(ActivityEventType.CLAIM_ESCALATED), eq(adjuster), any());
    }

    @Test
    void testEscalateClaim_OnlyOneFlag_ThrowsBusinessException() {
        FraudFlag f1 = FraudFlag.builder().id(UUID.randomUUID()).claim(claim)
                .ruleCode("RULE_1").ruleDescription("Rule 1").triggeredAt(OffsetDateTime.now()).build();

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(fraudFlagRepository.findByClaimId(claimId)).thenReturn(List.of(f1));

        assertThatThrownBy(() -> adjusterService.escalateClaim(adjuster, claimId))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("2 or more fraud signals");
    }

    @Test
    void testEscalateClaim_ZeroFlags_ThrowsBusinessException() {
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(fraudFlagRepository.findByClaimId(claimId)).thenReturn(Collections.emptyList());

        assertThatThrownBy(() -> adjusterService.escalateClaim(adjuster, claimId))
                .isInstanceOf(BusinessException.class);
    }

    // ── US-06-001: Settlement Calculation ────────────────────────────────────

    @Test
    void testCalculateSettlement_AssessedClaim_ReturnsCalculation() {
        claim.setStatus(ClaimStatus.ASSESSED);
        DamageAssessment assessment = DamageAssessment.builder()
                .id(UUID.randomUUID()).claim(claim).severity(DamageSeverity.MODERATE)
                .repairCostEstimate(BigDecimal.valueOf(10000))
                .savedAt(OffsetDateTime.now()).savedByAdjuster(adjuster).build();

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(damageAssessmentRepository.findByClaimId(claimId)).thenReturn(Optional.of(assessment));
        when(depreciationProperties.getRateForAge(anyInt())).thenReturn(20);

        SettlementCalculationResponse result = adjusterService.calculateSettlement(adjuster, claimId);

        // repairCost=10000, deductible=500, depreciation=10000*20%=2000
        // uncapped = 10000 - 500 - 2000 = 7500; coverageLimit=50000 -> no cap
        assertThat(result.repairCostEstimate()).isEqualByComparingTo(BigDecimal.valueOf(10000));
        assertThat(result.deductible()).isEqualByComparingTo(BigDecimal.valueOf(500));
        assertThat(result.depreciationAdjustment()).isEqualByComparingTo(BigDecimal.valueOf(2000));
        assertThat(result.coverageLimitCapApplied()).isFalse();
        assertThat(result.recommendedPayout()).isEqualByComparingTo(BigDecimal.valueOf(7500));
    }

    @Test
    void testCalculateSettlement_ExceedsCoverageLimit_AppliesCap() {
        claim.setStatus(ClaimStatus.ASSESSED);
        DamageAssessment assessment = DamageAssessment.builder()
                .id(UUID.randomUUID()).claim(claim).severity(DamageSeverity.TOTAL_LOSS)
                .repairCostEstimate(BigDecimal.valueOf(80000))
                .savedAt(OffsetDateTime.now()).savedByAdjuster(adjuster).build();

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(damageAssessmentRepository.findByClaimId(claimId)).thenReturn(Optional.of(assessment));
        when(depreciationProperties.getRateForAge(anyInt())).thenReturn(10);

        SettlementCalculationResponse result = adjusterService.calculateSettlement(adjuster, claimId);

        // repairCost=80000, deductible=500, depreciation=80000*10%=8000
        // uncapped = 80000 - 500 - 8000 = 71500; coverageLimit=50000 -> cap applied
        assertThat(result.coverageLimitCapApplied()).isTrue();
        assertThat(result.recommendedPayout()).isEqualByComparingTo(BigDecimal.valueOf(50000));
    }

    @Test
    void testCalculateSettlement_NotAssessedClaim_ThrowsBusinessException() {
        claim.setStatus(ClaimStatus.UNDER_REVIEW);
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));

        assertThatThrownBy(() -> adjusterService.calculateSettlement(adjuster, claimId))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ASSESSED");
    }

    // ── US-06-002: Submit Settlement ──────────────────────────────────────────

    @Test
    void testSubmitSettlement_BelowThreshold_AutoApproved() {
        claim.setStatus(ClaimStatus.ASSESSED);
        DamageAssessment assessment = DamageAssessment.builder()
                .id(UUID.randomUUID()).claim(claim).severity(DamageSeverity.MINOR)
                .repairCostEstimate(BigDecimal.valueOf(2000))
                .savedAt(OffsetDateTime.now()).savedByAdjuster(adjuster).build();

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(damageAssessmentRepository.findByClaimId(claimId)).thenReturn(Optional.of(assessment));
        when(depreciationProperties.getRateForAge(anyInt())).thenReturn(10);
        when(settlementProperties.getApprovalThreshold()).thenReturn(new BigDecimal("5000"));

        Settlement saved = Settlement.builder()
                .id(UUID.randomUUID()).claim(claim)
                .recommendedPayout(BigDecimal.valueOf(1300))
                .finalPayout(BigDecimal.valueOf(1300))
                .submittedByAdjuster(adjuster).submittedAt(OffsetDateTime.now())
                .approvalStatus(SettlementApprovalStatus.AUTO_APPROVED).build();

        when(settlementRepository.save(any())).thenReturn(saved);
        when(claimRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        SettlementResponse result = adjusterService.submitSettlement(adjuster, claimId,
                new com.allianz.claims.api.dto.request.SettlementSubmitRequest(null, null));

        assertThat(result.approvalStatus()).isEqualTo(SettlementApprovalStatus.AUTO_APPROVED);
        verify(activityService).recordEvent(any(), eq(ActivityEventType.SETTLEMENT_AUTO_APPROVED), isNull(), any());
    }

    @Test
    void testSubmitSettlement_AtOrAboveThreshold_PendingManagerApproval() {
        claim.setStatus(ClaimStatus.ASSESSED);
        DamageAssessment assessment = DamageAssessment.builder()
                .id(UUID.randomUUID()).claim(claim).severity(DamageSeverity.SEVERE)
                .repairCostEstimate(BigDecimal.valueOf(15000))
                .savedAt(OffsetDateTime.now()).savedByAdjuster(adjuster).build();

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(damageAssessmentRepository.findByClaimId(claimId)).thenReturn(Optional.of(assessment));
        when(depreciationProperties.getRateForAge(anyInt())).thenReturn(20);
        when(settlementProperties.getApprovalThreshold()).thenReturn(new BigDecimal("5000"));

        Settlement saved = Settlement.builder()
                .id(UUID.randomUUID()).claim(claim)
                .recommendedPayout(BigDecimal.valueOf(11500))
                .finalPayout(BigDecimal.valueOf(11500))
                .submittedByAdjuster(adjuster).submittedAt(OffsetDateTime.now())
                .approvalStatus(SettlementApprovalStatus.PENDING).build();

        when(settlementRepository.save(any())).thenReturn(saved);
        when(claimRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        SettlementResponse result = adjusterService.submitSettlement(adjuster, claimId,
                new com.allianz.claims.api.dto.request.SettlementSubmitRequest(null, null));

        assertThat(result.approvalStatus()).isEqualTo(SettlementApprovalStatus.PENDING);
        verify(activityService, never()).recordEvent(any(), eq(ActivityEventType.SETTLEMENT_AUTO_APPROVED), any(), any());
    }

    @Test
    void testSubmitSettlement_OverrideWithoutJustification_ThrowsBusinessException() {
        claim.setStatus(ClaimStatus.ASSESSED);
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));

        assertThatThrownBy(() -> adjusterService.submitSettlement(adjuster, claimId,
                new com.allianz.claims.api.dto.request.SettlementSubmitRequest(
                        BigDecimal.valueOf(5000), null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Justification is required");
    }

    // ── Fraud Rule Evaluation ─────────────────────────────────────────────────

    @Test
    void testEvaluateAndPersistFraudSignals_Rule3DelayedReporting_FlagTriggered() {
        // Claim created 15 days after incident
        claim.setIncidentDate(LocalDate.now().minusDays(15));
        DamageAssessment assessment = DamageAssessment.builder()
                .claim(claim).damageAreas(List.of("Front"))
                .repairCostEstimate(BigDecimal.valueOf(1000))
                .savedAt(OffsetDateTime.now()).savedByAdjuster(adjuster).build();

        when(fraudRules.getMultipleClaimsWindowDays()).thenReturn(30);
        when(fraudRules.getCoverageLimitProximityPct()).thenReturn(90);
        when(fraudRules.getDelayedReportingThresholdDays()).thenReturn(10);
        when(claimRepository.countOtherRecentClaimsByVehicle(any(), any(), any())).thenReturn(0L);
        when(claimPartiesRepository.findByClaimId(any())).thenReturn(Optional.empty());

        adjusterService.evaluateAndPersistFraudSignals(claim, assessment);

        verify(fraudFlagRepository).deleteByClaimId(claimId);
        verify(fraudFlagRepository).saveAll(argThat(flags -> {
            List<FraudFlag> list = (List<FraudFlag>) flags;
            return list.stream().anyMatch(f -> f.getRuleCode().equals("RULE_3_DELAYED_REPORTING"));
        }));
    }

    @Test
    void testEvaluateAndPersistFraudSignals_Rule4InjuriesNoPolice_FlagTriggered() {
        ClaimParties parties = ClaimParties.builder()
                .claim(claim).injuriesReported(true).policeReportFiled(false).build();

        DamageAssessment assessment = DamageAssessment.builder()
                .claim(claim).damageAreas(List.of("Front"))
                .repairCostEstimate(BigDecimal.valueOf(1000))
                .savedAt(OffsetDateTime.now()).savedByAdjuster(adjuster).build();

        when(fraudRules.getMultipleClaimsWindowDays()).thenReturn(30);
        when(fraudRules.getCoverageLimitProximityPct()).thenReturn(90);
        when(fraudRules.getDelayedReportingThresholdDays()).thenReturn(10);
        when(claimRepository.countOtherRecentClaimsByVehicle(any(), any(), any())).thenReturn(0L);
        when(claimPartiesRepository.findByClaimId(any())).thenReturn(Optional.of(parties));

        adjusterService.evaluateAndPersistFraudSignals(claim, assessment);

        verify(fraudFlagRepository).saveAll(argThat(flags -> {
            List<FraudFlag> list = (List<FraudFlag>) flags;
            return list.stream().anyMatch(f -> f.getRuleCode().equals("RULE_4_INJURIES_NO_POLICE"));
        }));
    }

    @Test
    void testEvaluateAndPersistFraudSignals_NoSignals_NoFlagsSaved() {
        DamageAssessment assessment = DamageAssessment.builder()
                .claim(claim).damageAreas(List.of("Front"))
                .repairCostEstimate(BigDecimal.valueOf(1000))
                .savedAt(OffsetDateTime.now()).savedByAdjuster(adjuster).build();

        ClaimParties parties = ClaimParties.builder()
                .claim(claim).injuriesReported(false).policeReportFiled(true).build();

        when(fraudRules.getMultipleClaimsWindowDays()).thenReturn(30);
        when(fraudRules.getCoverageLimitProximityPct()).thenReturn(90);
        when(fraudRules.getDelayedReportingThresholdDays()).thenReturn(10);
        when(claimRepository.countOtherRecentClaimsByVehicle(any(), any(), any())).thenReturn(0L);
        when(claimPartiesRepository.findByClaimId(any())).thenReturn(Optional.of(parties));

        adjusterService.evaluateAndPersistFraudSignals(claim, assessment);

        verify(fraudFlagRepository, never()).saveAll(any());
    }
}
