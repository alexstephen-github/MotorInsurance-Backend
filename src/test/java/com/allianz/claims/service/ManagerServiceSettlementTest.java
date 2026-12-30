package com.allianz.claims.service;

import com.allianz.claims.api.dto.response.ApprovalQueueItemResponse;
import com.allianz.claims.api.dto.response.PageResponse;
import com.allianz.claims.api.dto.response.SettlementResponse;
import com.allianz.claims.domain.entity.*;
import com.allianz.claims.domain.enums.*;
import com.allianz.claims.exception.BusinessException;
import com.allianz.claims.exception.ResourceNotFoundException;
import com.allianz.claims.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ManagerServiceSettlementTest {

    @Mock private ClaimRepository claimRepository;
    @Mock private UserRepository userRepository;
    @Mock private ActivityService activityService;
    @Mock private ClaimService claimService;
    @Mock private ClaimPartiesRepository claimPartiesRepository;
    @Mock private SettlementRepository settlementRepository;
    @Mock private AdjusterService adjusterService;
    @Mock private FraudFlagRepository fraudFlagRepository;
    @Mock private PaymentRepository paymentRepository;

    @InjectMocks private ManagerService managerService;

    private User manager;
    private User adjuster;
    private Policy policy;
    private Claim claim;
    private Settlement settlement;
    private final UUID claimId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        manager = User.builder().id(UUID.randomUUID()).email("mgr@test.com")
                .role(UserRole.CLAIMS_MANAGER).displayName("Robert Thompson").build();

        adjuster = User.builder().id(UUID.randomUUID()).email("adj@test.com")
                .role(UserRole.CLAIMS_ADJUSTER).displayName("Alice Chen").build();

        policy = Policy.builder()
                .id(UUID.randomUUID()).policyNumber("ALZ-2026-00123")
                .vehicleRegistration("AB12 CDE").policyholderName("John Smith")
                .coverageType("Comprehensive").coverageLimit(BigDecimal.valueOf(50000))
                .deductible(BigDecimal.valueOf(500)).status(PolicyStatus.ACTIVE).build();

        claim = Claim.builder()
                .id(claimId).claimNumber("CLM-2026-00001")
                .policy(policy).policyholderUser(
                        User.builder().id(UUID.randomUUID()).role(UserRole.POLICYHOLDER)
                                .displayName("John Smith").build())
                .submittedByUser(adjuster).assignedAdjuster(adjuster)
                .status(ClaimStatus.PENDING_MANAGER_APPROVAL)
                .incidentDate(LocalDate.now().minusDays(2))
                .incidentTime(LocalTime.of(10, 0))
                .incidentLocation("M6").incidentDescription("Collision")
                .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now())
                .build();

        settlement = Settlement.builder()
                .id(UUID.randomUUID()).claim(claim)
                .recommendedPayout(BigDecimal.valueOf(8000))
                .finalPayout(BigDecimal.valueOf(8000))
                .submittedByAdjuster(adjuster).submittedAt(OffsetDateTime.now())
                .approvalStatus(SettlementApprovalStatus.PENDING).build();
    }

    // ── US-06-003: Approval Queue ─────────────────────────────────────────────

    @Test
    void testGetApprovalQueue_PendingSettlements_ReturnsList() {
        Page<Settlement> page = new PageImpl<>(List.of(settlement), PageRequest.of(0, 20), 1);
        when(settlementRepository.findByApprovalStatus(eq(SettlementApprovalStatus.PENDING), any()))
                .thenReturn(page);

        PageResponse<ApprovalQueueItemResponse> result = managerService.getApprovalQueue(PageRequest.of(0, 20));

        assertThat(result.content()).hasSize(1);
        assertThat(result.content().get(0).claimNumber()).isEqualTo("CLM-2026-00001");
        assertThat(result.content().get(0).settlementAmount()).isEqualByComparingTo(BigDecimal.valueOf(8000));
    }

    @Test
    void testGetApprovalQueue_NoEntries_ReturnsEmptyPage() {
        Page<Settlement> emptyPage = new PageImpl<>(List.of(), PageRequest.of(0, 20), 0);
        when(settlementRepository.findByApprovalStatus(eq(SettlementApprovalStatus.PENDING), any()))
                .thenReturn(emptyPage);

        PageResponse<ApprovalQueueItemResponse> result = managerService.getApprovalQueue(PageRequest.of(0, 20));

        assertThat(result.content()).isEmpty();
    }

    // ── US-06-004: Approve Settlement ────────────────────────────────────────

    @Test
    void testApproveSettlement_PendingApproval_ApprovesAndTransitionsStatus() {
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(settlementRepository.findTopByClaimIdOrderBySubmittedAtDesc(claimId)).thenReturn(Optional.of(settlement));
        when(settlementRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(claimRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        SettlementResponse expected = new SettlementResponse(
                settlement.getId(), claimId, BigDecimal.valueOf(8000), null, null,
                BigDecimal.valueOf(8000), SettlementApprovalStatus.APPROVED, null,
                OffsetDateTime.now(), OffsetDateTime.now());
        when(adjusterService.toSettlementResponse(any())).thenReturn(expected);

        SettlementResponse result = managerService.approveSettlement(claimId, manager);

        assertThat(result).isNotNull();
        assertThat(settlement.getApprovalStatus()).isEqualTo(SettlementApprovalStatus.APPROVED);
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.APPROVED);
        verify(activityService).recordEvent(any(), eq(ActivityEventType.SETTLEMENT_APPROVED), eq(manager), any());
    }

    @Test
    void testApproveSettlement_ClaimNotPendingApproval_ThrowsBusinessException() {
        claim.setStatus(ClaimStatus.UNDER_REVIEW);
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));

        assertThatThrownBy(() -> managerService.approveSettlement(claimId, manager))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("awaiting manager approval");
    }

    // ── US-06-004: Reject Settlement ─────────────────────────────────────────

    @Test
    void testRejectSettlement_ValidReason_RejectsAndTransitionsStatus() {
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(settlementRepository.findTopByClaimIdOrderBySubmittedAtDesc(claimId)).thenReturn(Optional.of(settlement));
        when(settlementRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(claimRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        SettlementResponse expected = new SettlementResponse(
                settlement.getId(), claimId, BigDecimal.valueOf(8000), null, null,
                BigDecimal.valueOf(8000), SettlementApprovalStatus.REJECTED, "Insufficient documentation",
                OffsetDateTime.now(), OffsetDateTime.now());
        when(adjusterService.toSettlementResponse(any())).thenReturn(expected);

        SettlementResponse result = managerService.rejectSettlement(claimId, "Insufficient documentation", manager);

        assertThat(result).isNotNull();
        assertThat(settlement.getApprovalStatus()).isEqualTo(SettlementApprovalStatus.REJECTED);
        assertThat(settlement.getRejectionReason()).isEqualTo("Insufficient documentation");
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.REJECTED_BY_MANAGER);
        verify(activityService).recordEvent(any(), eq(ActivityEventType.SETTLEMENT_REJECTED), eq(manager), any());
    }

    @Test
    void testRejectSettlement_EmptyReason_ThrowsBusinessException() {
        assertThatThrownBy(() -> managerService.rejectSettlement(claimId, "", manager))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Rejection reason is required");
    }

    @Test
    void testRejectSettlement_NullReason_ThrowsBusinessException() {
        assertThatThrownBy(() -> managerService.rejectSettlement(claimId, null, manager))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Rejection reason is required");
    }

    // ── OQ-06: Return to Adjuster ─────────────────────────────────────────────

    @Test
    void testReturnToAdjuster_EscalatedClaim_TransitionsToUnderReview() {
        claim.setStatus(ClaimStatus.ESCALATED);
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(claimRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(claimService.toClaimResponse(any())).thenAnswer(inv -> {
            Claim c = inv.getArgument(0);
            return new com.allianz.claims.api.dto.response.ClaimResponse(
                    c.getId(), c.getClaimNumber(), c.getPolicy().getId(),
                    c.getPolicy().getPolicyNumber(), c.getStatus(),
                    c.getIncidentDate(), c.getIncidentLocation(),
                    c.getPolicyholderUser().getId(), null,
                    c.getCreatedAt(), c.getUpdatedAt());
        });

        var result = managerService.returnToAdjuster(claimId, manager);

        assertThat(result.status()).isEqualTo(ClaimStatus.UNDER_REVIEW);
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.UNDER_REVIEW);
    }

    @Test
    void testReturnToAdjuster_NotEscalated_ThrowsBusinessException() {
        claim.setStatus(ClaimStatus.UNDER_REVIEW);
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));

        assertThatThrownBy(() -> managerService.returnToAdjuster(claimId, manager))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ESCALATED");
    }
}
