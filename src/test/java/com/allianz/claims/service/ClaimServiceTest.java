package com.allianz.claims.service;

import com.allianz.claims.api.dto.request.ClaimPartiesRequest;
import com.allianz.claims.api.dto.request.CreateClaimRequest;
import com.allianz.claims.api.dto.response.ClaimResponse;
import com.allianz.claims.domain.entity.Claim;
import com.allianz.claims.domain.entity.Policy;
import com.allianz.claims.domain.entity.User;
import com.allianz.claims.domain.enums.ClaimStatus;
import com.allianz.claims.domain.enums.PolicyStatus;
import com.allianz.claims.domain.enums.UserRole;
import com.allianz.claims.exception.BusinessException;
import com.allianz.claims.exception.ResourceNotFoundException;
import com.allianz.claims.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ClaimServiceTest {

    @Mock
    private ClaimRepository claimRepository;
    @Mock
    private ClaimPartiesRepository claimPartiesRepository;
    @Mock
    private PolicyRepository policyRepository;
    @Mock
    private EvidenceRepository evidenceRepository;
    @Mock
    private ActivityService activityService;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private ClaimService claimService;

    private User policyholder;
    private Policy policy;
    private final UUID policyId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        policyholder = User.builder()
                .id(userId)
                .email("user@test.com")
                .role(UserRole.POLICYHOLDER)
                .displayName("Test User")
                .build();

        policy = Policy.builder()
                .id(policyId)
                .policyNumber("ALZ-2026-00123")
                .vehicleRegistration("AB12 CDE")
                .coverageType("Comprehensive")
                .coverageLimit(new BigDecimal("50000.00"))
                .deductible(new BigDecimal("500.00"))
                .status(PolicyStatus.ACTIVE)
                .policyholderName("Test User")
                .build();
    }

    private CreateClaimRequest validRequest() {
        return new CreateClaimRequest(
                policyId,
                LocalDate.now().minusDays(1),
                "14:30:00",
                "M6 Motorway, Junction 12",
                "Rear-end collision",
                "Light rain",
                "Wet",
                new ClaimPartiesRequest(false, false, null, null, null, null),
                null
        );
    }

    private Claim buildSavedClaim() {
        return Claim.builder()
                .id(UUID.randomUUID())
                .claimNumber("CLM-2026-00001")
                .policy(policy)
                .policyholderUser(policyholder)
                .submittedByUser(policyholder)
                .status(ClaimStatus.NEW_SUBMITTED)
                .incidentDate(LocalDate.now().minusDays(1))
                .incidentLocation("M6 Motorway, Junction 12")
                .incidentDescription("Rear-end collision")
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();
    }

    @Test
    void testSubmitClaim_ValidRequest_ReturnsClaimResponse() {
        when(policyRepository.findById(policyId)).thenReturn(Optional.of(policy));
        when(claimRepository.findMaxClaimSequence()).thenReturn(0);
        when(claimRepository.save(any(Claim.class))).thenReturn(buildSavedClaim());
        when(claimPartiesRepository.save(any())).thenReturn(null);
        doNothing().when(activityService).recordEvent(any(), any(), any(), any());

        ClaimResponse response = claimService.submitClaim(policyholder, validRequest());

        assertThat(response).isNotNull();
        assertThat(response.claimNumber()).isEqualTo("CLM-2026-00001");
        assertThat(response.status()).isEqualTo(ClaimStatus.NEW_SUBMITTED);
    }

    @Test
    void testSubmitClaim_FutureDate_ThrowsBusinessException() {
        CreateClaimRequest request = new CreateClaimRequest(
                policyId,
                LocalDate.now().plusDays(1),
                "14:30:00",
                "M6 Motorway",
                "Collision",
                null, null,
                new ClaimPartiesRequest(false, false, null, null, null, null),
                null
        );

        assertThatThrownBy(() -> claimService.submitClaim(policyholder, request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("future");
    }

    @Test
    void testSubmitClaim_UnknownPolicy_ThrowsResourceNotFoundException() {
        when(policyRepository.findById(policyId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> claimService.submitClaim(policyholder, validRequest()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void testSubmitClaim_PoliceReportFiledWithoutNumber_ThrowsBusinessException() {
        CreateClaimRequest request = new CreateClaimRequest(
                policyId,
                LocalDate.now().minusDays(1),
                "14:30:00",
                "M6 Motorway",
                "Collision",
                null, null,
                new ClaimPartiesRequest(false, true, null, null, null, null),
                null
        );
        when(policyRepository.findById(policyId)).thenReturn(Optional.of(policy));

        assertThatThrownBy(() -> claimService.submitClaim(policyholder, request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Police report number");
    }

    @Test
    void testGetClaimDetail_NonExistentClaim_ThrowsResourceNotFoundException() {
        UUID claimId = UUID.randomUUID();
        when(claimRepository.findById(claimId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> claimService.getClaimDetail(policyholder, claimId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
