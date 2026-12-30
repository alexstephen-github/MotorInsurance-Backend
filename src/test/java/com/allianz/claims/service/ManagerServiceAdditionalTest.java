package com.allianz.claims.service;

import com.allianz.claims.api.dto.response.AdjusterResponse;
import com.allianz.claims.api.dto.response.PageResponse;
import com.allianz.claims.api.dto.response.TriageClaimResponse;
import com.allianz.claims.domain.entity.Claim;
import com.allianz.claims.domain.entity.Policy;
import com.allianz.claims.domain.entity.User;
import com.allianz.claims.domain.enums.ClaimStatus;
import com.allianz.claims.domain.enums.PolicyStatus;
import com.allianz.claims.domain.enums.UserRole;
import com.allianz.claims.domain.entity.ClaimParties;
import com.allianz.claims.repository.ClaimPartiesRepository;
import com.allianz.claims.repository.ClaimRepository;
import com.allianz.claims.repository.FraudFlagRepository;
import com.allianz.claims.repository.PaymentRepository;
import com.allianz.claims.repository.SettlementRepository;
import com.allianz.claims.repository.UserRepository;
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
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ManagerServiceAdditionalTest {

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

    private User policyholder;
    private Policy policy;
    private Claim newClaim;
    private User adjuster;
    private final UUID claimId = UUID.randomUUID();
    private final UUID adjusterId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        policy = Policy.builder().id(UUID.randomUUID()).policyNumber("ALZ-2026-00123")
                .vehicleRegistration("AB12 CDE").policyholderName("John")
                .coverageType("Comprehensive").coverageLimit(BigDecimal.valueOf(50000))
                .deductible(BigDecimal.valueOf(500)).status(PolicyStatus.ACTIVE).build();

        policyholder = User.builder().id(UUID.randomUUID()).email("user@test.com")
                .role(UserRole.POLICYHOLDER).displayName("John Smith").build();

        adjuster = User.builder().id(adjusterId).email("alice@test.com")
                .role(UserRole.CLAIMS_ADJUSTER).displayName("Alice Chen").build();

        newClaim = Claim.builder().id(claimId).claimNumber("CLM-2026-00001")
                .policy(policy).policyholderUser(policyholder).submittedByUser(policyholder)
                .status(ClaimStatus.NEW_SUBMITTED)
                .incidentDate(LocalDate.now().minusDays(1))
                .incidentLocation("M6 Motorway").incidentDescription("Collision")
                .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now()).build();
    }

    @Test
    void testGetTriageQueue_ReturnsPagedTriageResponses() {
        Page<Claim> page = new PageImpl<>(List.of(newClaim), PageRequest.of(0, 20), 1);
        when(claimRepository.findByStatus(eq(ClaimStatus.NEW_SUBMITTED), any())).thenReturn(page);
        when(claimPartiesRepository.findByClaimId(claimId)).thenReturn(Optional.empty());

        PageResponse<TriageClaimResponse> result = managerService.getTriageQueue(PageRequest.of(0, 20));

        assertThat(result.content()).hasSize(1);
        TriageClaimResponse triage = result.content().get(0);
        assertThat(triage.claimId()).isEqualTo(claimId);
        assertThat(triage.priorityIndicator()).isEqualTo("LOW");
        assertThat(triage.injuriesReported()).isFalse();
        assertThat(triage.policyholderName()).isEqualTo("John Smith");
        assertThat(triage.vehicleRegistration()).isEqualTo("AB12 CDE");
    }

    @Test
    void testGetTriageQueue_AgedClaimWithoutInjuries_MediumPriority() {
        // Claim created 5 days ago → MEDIUM priority (no injuries, but aged > 3 days)
        UUID agedClaimId = UUID.randomUUID();
        Claim agedClaim = Claim.builder().id(agedClaimId).claimNumber("CLM-2026-00002")
                .policy(policy).policyholderUser(policyholder).submittedByUser(policyholder)
                .status(ClaimStatus.NEW_SUBMITTED)
                .incidentDate(LocalDate.now().minusDays(5))
                .incidentLocation("M1").incidentDescription("Collision")
                .createdAt(OffsetDateTime.now().minusDays(5))
                .updatedAt(OffsetDateTime.now()).build();

        Page<Claim> page = new PageImpl<>(List.of(agedClaim), PageRequest.of(0, 20), 1);
        when(claimRepository.findByStatus(eq(ClaimStatus.NEW_SUBMITTED), any())).thenReturn(page);
        when(claimPartiesRepository.findByClaimId(agedClaimId)).thenReturn(Optional.empty());

        PageResponse<TriageClaimResponse> result = managerService.getTriageQueue(PageRequest.of(0, 20));

        assertThat(result.content().get(0).priorityIndicator()).isEqualTo("MEDIUM");
        assertThat(result.content().get(0).daysOpen()).isGreaterThan(3);
        assertThat(result.content().get(0).injuriesReported()).isFalse();
    }

    @Test
    void testGetTriageQueue_EmptyQueue_ReturnsEmptyContent() {
        Page<Claim> emptyPage = new PageImpl<>(List.of(), PageRequest.of(0, 20), 0);
        when(claimRepository.findByStatus(eq(ClaimStatus.NEW_SUBMITTED), any())).thenReturn(emptyPage);

        PageResponse<TriageClaimResponse> result = managerService.getTriageQueue(PageRequest.of(0, 20));

        assertThat(result.content()).isEmpty();
        assertThat(result.page().totalElements()).isZero();
    }

    @Test
    void testListAdjusters_ReturnsAdjusterResponsesWithActiveCount() {
        Page<User> page = new PageImpl<>(List.of(adjuster), PageRequest.of(0, 20), 1);
        when(userRepository.findByRole(eq(UserRole.CLAIMS_ADJUSTER), any())).thenReturn(page);
        when(userRepository.countActiveClaimsByAdjusterId(adjusterId)).thenReturn(3L);

        PageResponse<AdjusterResponse> result = managerService.listAdjusters(PageRequest.of(0, 20));

        assertThat(result.content()).hasSize(1);
        AdjusterResponse adj = result.content().get(0);
        assertThat(adj.displayName()).isEqualTo("Alice Chen");
        assertThat(adj.email()).isEqualTo("alice@test.com");
        assertThat(adj.activeClaimCount()).isEqualTo(3L);
    }

    @Test
    void testListAdjusters_EmptyList_ReturnsEmpty() {
        Page<User> emptyPage = new PageImpl<>(List.of(), PageRequest.of(0, 20), 0);
        when(userRepository.findByRole(eq(UserRole.CLAIMS_ADJUSTER), any())).thenReturn(emptyPage);

        PageResponse<AdjusterResponse> result = managerService.listAdjusters(PageRequest.of(0, 20));

        assertThat(result.content()).isEmpty();
    }

    @Test
    void testGetTriageQueue_InjuriesReported_ReturnsHighPriority() {
        // AC1: injuries = true, daysOpen <= 3 → HIGH priority
        UUID injuryClaimId = UUID.randomUUID();
        Claim injuryClaim = Claim.builder().id(injuryClaimId).claimNumber("CLM-2026-00003")
                .policy(policy).policyholderUser(policyholder).submittedByUser(policyholder)
                .status(ClaimStatus.NEW_SUBMITTED)
                .incidentDate(LocalDate.now().minusDays(1))
                .incidentLocation("A1 Road").incidentDescription("Rear-end collision with injuries")
                .createdAt(OffsetDateTime.now().minusDays(1))
                .updatedAt(OffsetDateTime.now()).build();

        ClaimParties parties = ClaimParties.builder()
                .id(UUID.randomUUID()).claim(injuryClaim).injuriesReported(true).build();

        Page<Claim> page = new PageImpl<>(List.of(injuryClaim), PageRequest.of(0, 20), 1);
        when(claimRepository.findByStatus(eq(ClaimStatus.NEW_SUBMITTED), any())).thenReturn(page);
        when(claimPartiesRepository.findByClaimId(injuryClaimId)).thenReturn(Optional.of(parties));

        PageResponse<TriageClaimResponse> result = managerService.getTriageQueue(PageRequest.of(0, 20));

        TriageClaimResponse triage = result.content().get(0);
        assertThat(triage.priorityIndicator()).isEqualTo("HIGH");
        assertThat(triage.injuriesReported()).isTrue();
        assertThat(triage.daysOpen()).isLessThanOrEqualTo(3);
    }

    @Test
    void testGetTriageQueue_InjuriesAndAged_ReturnsCriticalPriority() {
        // AC2: injuries = true, daysOpen > 3 → CRITICAL priority
        UUID criticalClaimId = UUID.randomUUID();
        Claim criticalClaim = Claim.builder().id(criticalClaimId).claimNumber("CLM-2026-00004")
                .policy(policy).policyholderUser(policyholder).submittedByUser(policyholder)
                .status(ClaimStatus.NEW_SUBMITTED)
                .incidentDate(LocalDate.now().minusDays(5))
                .incidentLocation("M25 Motorway").incidentDescription("Multi-vehicle collision with injuries")
                .createdAt(OffsetDateTime.now().minusDays(5))
                .updatedAt(OffsetDateTime.now()).build();

        ClaimParties parties = ClaimParties.builder()
                .id(UUID.randomUUID()).claim(criticalClaim).injuriesReported(true).build();

        Page<Claim> page = new PageImpl<>(List.of(criticalClaim), PageRequest.of(0, 20), 1);
        when(claimRepository.findByStatus(eq(ClaimStatus.NEW_SUBMITTED), any())).thenReturn(page);
        when(claimPartiesRepository.findByClaimId(criticalClaimId)).thenReturn(Optional.of(parties));

        PageResponse<TriageClaimResponse> result = managerService.getTriageQueue(PageRequest.of(0, 20));

        TriageClaimResponse triage = result.content().get(0);
        assertThat(triage.priorityIndicator()).isEqualTo("CRITICAL");
        assertThat(triage.injuriesReported()).isTrue();
        assertThat(triage.daysOpen()).isGreaterThan(3);
    }
}
