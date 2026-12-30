package com.allianz.claims.service;

import com.allianz.claims.api.dto.response.ClaimSummaryResponse;
import com.allianz.claims.api.dto.response.PageResponse;
import com.allianz.claims.domain.entity.Claim;
import com.allianz.claims.domain.entity.Policy;
import com.allianz.claims.domain.entity.User;
import com.allianz.claims.domain.enums.ClaimStatus;
import com.allianz.claims.domain.enums.PolicyStatus;
import com.allianz.claims.domain.enums.UserRole;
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
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Regression tests for DEF-01: adjuster listClaims must be scoped to assigned claims only.
 */
@ExtendWith(MockitoExtension.class)
class ClaimServiceAdjusterTest {

    @Mock private ClaimRepository claimRepository;
    @Mock private ClaimPartiesRepository claimPartiesRepository;
    @Mock private PolicyRepository policyRepository;
    @Mock private EvidenceRepository evidenceRepository;
    @Mock private ActivityService activityService;
    @Mock private UserRepository userRepository;
    @Mock private SettlementRepository settlementRepository;

    @InjectMocks private ClaimService claimService;

    private User adjuster;
    private User manager;
    private Policy policy;
    private Claim assignedClaim;
    private Claim otherClaim;

    private final UUID adjId = UUID.randomUUID();
    private final UUID otherId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        policy = Policy.builder().id(UUID.randomUUID()).policyNumber("ALZ-2026-00123")
                .vehicleRegistration("AB12 CDE").policyholderName("John")
                .coverageType("Comprehensive").coverageLimit(BigDecimal.valueOf(50000))
                .deductible(BigDecimal.valueOf(500)).status(PolicyStatus.ACTIVE).build();

        User policyholder = User.builder().id(UUID.randomUUID()).email("ph@test.com")
                .role(UserRole.POLICYHOLDER).displayName("John Doe").build();

        adjuster = User.builder().id(adjId).email("adj@test.com")
                .role(UserRole.CLAIMS_ADJUSTER).displayName("Alice Chen").build();

        manager = User.builder().id(UUID.randomUUID()).email("mgr@test.com")
                .role(UserRole.CLAIMS_MANAGER).displayName("Bob Manager").build();

        assignedClaim = Claim.builder().id(UUID.randomUUID()).claimNumber("CLM-2026-00001")
                .policy(policy).policyholderUser(policyholder).submittedByUser(policyholder)
                .assignedAdjuster(adjuster).status(ClaimStatus.UNDER_REVIEW)
                .incidentDate(LocalDate.now().minusDays(2)).incidentTime(LocalTime.of(10, 0))
                .incidentLocation("M6 Motorway").incidentDescription("Rear-end collision")
                .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now()).build();

        otherClaim = Claim.builder().id(UUID.randomUUID()).claimNumber("CLM-2026-00002")
                .policy(policy).policyholderUser(policyholder).submittedByUser(policyholder)
                .assignedAdjuster(User.builder().id(otherId).email("other@test.com")
                        .role(UserRole.CLAIMS_ADJUSTER).displayName("Other Adj").build())
                .status(ClaimStatus.NEW_SUBMITTED)
                .incidentDate(LocalDate.now().minusDays(5)).incidentTime(LocalTime.of(14, 0))
                .incidentLocation("A1 Road").incidentDescription("Side-swipe")
                .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now()).build();
    }

    // ── Adjuster scoping — no filter ──────────────────────────────────────

    @Test
    void testListClaims_AdjusterNoFilter_QueriesOnlyAssignedClaims() {
        Page<Claim> page = new PageImpl<>(List.of(assignedClaim), PageRequest.of(0, 20), 1);
        when(claimRepository.findByAssignedAdjusterId(eq(adjId), any())).thenReturn(page);

        PageResponse<ClaimSummaryResponse> result =
                claimService.listClaims(adjuster, null, PageRequest.of(0, 20));

        assertThat(result.content()).hasSize(1);
        assertThat(result.content().get(0).claimNumber()).isEqualTo("CLM-2026-00001");
        verify(claimRepository).findByAssignedAdjusterId(eq(adjId), any());
        verify(claimRepository, never()).findAll(any(PageRequest.class));
        verify(claimRepository, never()).findByStatus(any(), any());
    }

    @Test
    void testListClaims_AdjusterNoAssignedClaims_ReturnsEmpty() {
        Page<Claim> page = new PageImpl<>(Collections.emptyList(), PageRequest.of(0, 20), 0);
        when(claimRepository.findByAssignedAdjusterId(eq(adjId), any())).thenReturn(page);

        PageResponse<ClaimSummaryResponse> result =
                claimService.listClaims(adjuster, null, PageRequest.of(0, 20));

        assertThat(result.content()).isEmpty();
        assertThat(result.page().totalElements()).isZero();
    }

    // ── Adjuster scoping — with status filter ─────────────────────────────

    @Test
    void testListClaims_AdjusterWithStatusFilter_QueriesAssignedClaimsWithStatus() {
        Page<Claim> page = new PageImpl<>(List.of(assignedClaim), PageRequest.of(0, 20), 1);
        when(claimRepository.findByAssignedAdjusterIdAndStatus(
                eq(adjId), eq(ClaimStatus.UNDER_REVIEW), any())).thenReturn(page);

        PageResponse<ClaimSummaryResponse> result =
                claimService.listClaims(adjuster, ClaimStatus.UNDER_REVIEW, PageRequest.of(0, 20));

        assertThat(result.content()).hasSize(1);
        assertThat(result.content().get(0).claimNumber()).isEqualTo("CLM-2026-00001");
        verify(claimRepository).findByAssignedAdjusterIdAndStatus(eq(adjId), eq(ClaimStatus.UNDER_REVIEW), any());
        verify(claimRepository, never()).findByStatus(any(), any());
    }

    @Test
    void testListClaims_AdjusterStatusFilterNoMatch_ReturnsEmpty() {
        Page<Claim> page = new PageImpl<>(Collections.emptyList(), PageRequest.of(0, 20), 0);
        when(claimRepository.findByAssignedAdjusterIdAndStatus(
                eq(adjId), eq(ClaimStatus.SETTLED), any())).thenReturn(page);

        PageResponse<ClaimSummaryResponse> result =
                claimService.listClaims(adjuster, ClaimStatus.SETTLED, PageRequest.of(0, 20));

        assertThat(result.content()).isEmpty();
    }

    // ── Manager regression — must still see all claims ────────────────────

    @Test
    void testListClaims_ManagerNoFilter_StillReturnsAllClaims() {
        Page<Claim> page = new PageImpl<>(List.of(assignedClaim, otherClaim), PageRequest.of(0, 20), 2);
        when(claimRepository.findAll(any(PageRequest.class))).thenReturn(page);

        PageResponse<ClaimSummaryResponse> result =
                claimService.listClaims(manager, null, PageRequest.of(0, 20));

        assertThat(result.content()).hasSize(2);
        verify(claimRepository).findAll(any(PageRequest.class));
        verify(claimRepository, never()).findByAssignedAdjusterId(any(), any());
    }

    @Test
    void testListClaims_ManagerWithStatusFilter_StillFiltersAllClaimsByStatus() {
        Page<Claim> page = new PageImpl<>(List.of(assignedClaim), PageRequest.of(0, 20), 1);
        when(claimRepository.findByStatus(eq(ClaimStatus.UNDER_REVIEW), any())).thenReturn(page);

        PageResponse<ClaimSummaryResponse> result =
                claimService.listClaims(manager, ClaimStatus.UNDER_REVIEW, PageRequest.of(0, 20));

        assertThat(result.content()).hasSize(1);
        verify(claimRepository).findByStatus(eq(ClaimStatus.UNDER_REVIEW), any());
        verify(claimRepository, never()).findByAssignedAdjusterIdAndStatus(any(), any(), any());
    }
}
