package com.allianz.claims.service;

import com.allianz.claims.api.dto.response.ClaimDetailResponse;
import com.allianz.claims.api.dto.response.ClaimResponse;
import com.allianz.claims.api.dto.response.ClaimSummaryResponse;
import com.allianz.claims.api.dto.response.PageResponse;
import com.allianz.claims.domain.entity.Claim;
import com.allianz.claims.domain.entity.ClaimParties;
import com.allianz.claims.domain.entity.Policy;
import com.allianz.claims.domain.entity.User;
import com.allianz.claims.domain.enums.ClaimStatus;
import com.allianz.claims.domain.enums.PolicyStatus;
import com.allianz.claims.domain.enums.UserRole;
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
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClaimServiceAdditionalTest {

    @Mock private ClaimRepository claimRepository;
    @Mock private ClaimPartiesRepository claimPartiesRepository;
    @Mock private PolicyRepository policyRepository;
    @Mock private EvidenceRepository evidenceRepository;
    @Mock private ActivityService activityService;
    @Mock private UserRepository userRepository;
    @Mock private SettlementRepository settlementRepository;

    @InjectMocks private ClaimService claimService;

    private User policyholder;
    private User adjuster;
    private Policy policy;
    private Claim claim;
    private final UUID claimId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID adjId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        policy = Policy.builder().id(UUID.randomUUID()).policyNumber("ALZ-2026-00123")
                .vehicleRegistration("AB12 CDE").policyholderName("John")
                .coverageType("Comprehensive").coverageLimit(BigDecimal.valueOf(50000))
                .deductible(BigDecimal.valueOf(500)).status(PolicyStatus.ACTIVE).build();

        policyholder = User.builder().id(userId).email("user@test.com")
                .role(UserRole.POLICYHOLDER).displayName("John Smith").build();

        adjuster = User.builder().id(adjId).email("adj@test.com")
                .role(UserRole.CLAIMS_ADJUSTER).displayName("Alice Chen").build();

        claim = Claim.builder().id(claimId).claimNumber("CLM-2026-00001")
                .policy(policy).policyholderUser(policyholder).submittedByUser(policyholder)
                .assignedAdjuster(adjuster)
                .status(ClaimStatus.NEW_SUBMITTED)
                .incidentDate(LocalDate.now().minusDays(1))
                .incidentTime(LocalTime.of(14, 30))
                .incidentLocation("M6 Motorway").incidentDescription("Rear-end")
                .weatherConditions("Rain").roadConditions("Wet")
                .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now()).build();
    }

    @Test
    void testListClaims_PolicyholderWithStatusFilter_QueriesOwnClaims() {
        Page<Claim> page = new PageImpl<>(List.of(claim), PageRequest.of(0, 20), 1);
        when(claimRepository.findByPolicyholderUserIdAndStatus(eq(userId), eq(ClaimStatus.NEW_SUBMITTED), any()))
                .thenReturn(page);

        PageResponse<ClaimSummaryResponse> result = claimService.listClaims(
                policyholder, ClaimStatus.NEW_SUBMITTED, PageRequest.of(0, 20));

        assertThat(result.content()).hasSize(1);
        assertThat(result.content().get(0).claimNumber()).isEqualTo("CLM-2026-00001");
    }

    @Test
    void testListClaims_PolicyholderNoFilter_QueriesOwnClaims() {
        Page<Claim> page = new PageImpl<>(List.of(claim), PageRequest.of(0, 20), 1);
        when(claimRepository.findByPolicyholderUserId(eq(userId), any())).thenReturn(page);

        PageResponse<ClaimSummaryResponse> result = claimService.listClaims(
                policyholder, null, PageRequest.of(0, 20));

        assertThat(result.content()).hasSize(1);
    }

    @Test
    void testListClaims_ManagerWithStatusFilter_QueriesAll() {
        User manager = User.builder().id(UUID.randomUUID()).email("mgr@test.com")
                .role(UserRole.CLAIMS_MANAGER).displayName("Manager").build();
        Page<Claim> page = new PageImpl<>(List.of(claim), PageRequest.of(0, 20), 1);
        when(claimRepository.findByStatus(eq(ClaimStatus.NEW_SUBMITTED), any())).thenReturn(page);

        PageResponse<ClaimSummaryResponse> result = claimService.listClaims(
                manager, ClaimStatus.NEW_SUBMITTED, PageRequest.of(0, 20));

        assertThat(result.content()).hasSize(1);
    }

    @Test
    void testListClaims_ManagerNoFilter_QueriesAll() {
        User manager = User.builder().id(UUID.randomUUID()).email("mgr@test.com")
                .role(UserRole.CLAIMS_MANAGER).displayName("Manager").build();
        Page<Claim> page = new PageImpl<>(Collections.emptyList(), PageRequest.of(0, 20), 0);
        when(claimRepository.findAll(any(PageRequest.class))).thenReturn(page);

        PageResponse<ClaimSummaryResponse> result = claimService.listClaims(
                manager, null, PageRequest.of(0, 20));

        assertThat(result.content()).isEmpty();
    }

    @Test
    void testGetClaimDetail_OwnClaim_ReturnsDetail() {
        ClaimParties parties = ClaimParties.builder().claim(claim)
                .injuriesReported(false).policeReportFiled(false).build();

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(claimPartiesRepository.findByClaimId(claimId)).thenReturn(Optional.of(parties));
        when(evidenceRepository.findByClaimId(claimId)).thenReturn(Collections.emptyList());

        ClaimDetailResponse detail = claimService.getClaimDetail(policyholder, claimId);

        assertThat(detail.claimId()).isEqualTo(claimId);
        assertThat(detail.claimNumber()).isEqualTo("CLM-2026-00001");
        assertThat(detail.parties()).isNotNull();
        assertThat(detail.evidenceCount()).isZero();
    }

    @Test
    void testGetClaimDetail_IncludesPolicySummary_ForPolicyAndVehicleSection() {
        // US-03-002 AC1 / UI spec 7.2 PolicySummaryCard: policy number, policyholder, vehicle, coverage type
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(claimPartiesRepository.findByClaimId(claimId)).thenReturn(Optional.empty());
        when(evidenceRepository.findByClaimId(claimId)).thenReturn(Collections.emptyList());

        ClaimDetailResponse detail = claimService.getClaimDetail(policyholder, claimId);

        assertThat(detail.policyNumber()).isEqualTo("ALZ-2026-00123");
        assertThat(detail.policyholderName()).isEqualTo("John");
        assertThat(detail.vehicleRegistration()).isEqualTo("AB12 CDE");
        assertThat(detail.coverageType()).isEqualTo("Comprehensive");
    }

    @Test
    void testGetClaimDetail_NullParties_ReturnsNullPartiesInResponse() {
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(claimPartiesRepository.findByClaimId(claimId)).thenReturn(Optional.empty());
        when(evidenceRepository.findByClaimId(claimId)).thenReturn(Collections.emptyList());

        ClaimDetailResponse detail = claimService.getClaimDetail(policyholder, claimId);

        assertThat(detail.parties()).isNull();
    }

    @Test
    void testGetClaimDetail_OtherPolicyholder_ThrowsAccessDenied() {
        User otherUser = User.builder().id(UUID.randomUUID()).email("other@test.com")
                .role(UserRole.POLICYHOLDER).displayName("Other").build();
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));

        assertThatThrownBy(() -> claimService.getClaimDetail(otherUser, claimId))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testToClaimResponse_WithAdjuster_IncludesAdjusterId() {
        ClaimResponse response = claimService.toClaimResponse(claim);

        assertThat(response.claimId()).isEqualTo(claimId);
        assertThat(response.assignedAdjusterId()).isEqualTo(adjId);
        assertThat(response.status()).isEqualTo(ClaimStatus.NEW_SUBMITTED);
    }

    @Test
    void testToClaimResponse_NoAdjuster_NullAdjusterId() {
        claim.setAssignedAdjuster(null);
        ClaimResponse response = claimService.toClaimResponse(claim);

        assertThat(response.assignedAdjusterId()).isNull();
    }
}
