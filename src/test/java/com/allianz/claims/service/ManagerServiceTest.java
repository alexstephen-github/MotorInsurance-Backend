package com.allianz.claims.service;

import com.allianz.claims.api.dto.response.ClaimResponse;
import com.allianz.claims.domain.entity.Claim;
import com.allianz.claims.domain.entity.Policy;
import com.allianz.claims.domain.entity.User;
import com.allianz.claims.domain.enums.ClaimStatus;
import com.allianz.claims.domain.enums.PolicyStatus;
import com.allianz.claims.domain.enums.UserRole;
import com.allianz.claims.exception.BusinessException;
import com.allianz.claims.exception.ConflictException;
import com.allianz.claims.exception.ResourceNotFoundException;
import com.allianz.claims.repository.ClaimRepository;
import com.allianz.claims.repository.UserRepository;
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
class ManagerServiceTest {

    @Mock private ClaimRepository claimRepository;
    @Mock private UserRepository userRepository;
    @Mock private ActivityService activityService;
    @Mock private ClaimService claimService;

    @InjectMocks
    private ManagerService managerService;

    private User manager;
    private User adjuster;
    private Claim newSubmittedClaim;
    private final UUID claimId = UUID.randomUUID();
    private final UUID adjusterId = UUID.randomUUID();
    private final UUID managerId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        manager = User.builder().id(managerId).role(UserRole.CLAIMS_MANAGER)
                .displayName("Manager Bob").email("mgr@test.com").build();

        adjuster = User.builder().id(adjusterId).role(UserRole.CLAIMS_ADJUSTER)
                .displayName("Alice Chen").email("alice@test.com").build();

        Policy policy = Policy.builder()
                .id(UUID.randomUUID()).policyNumber("ALZ-2026-00123")
                .vehicleRegistration("AB12 CDE").policyholderName("John")
                .coverageType("Comprehensive").coverageLimit(BigDecimal.valueOf(50000))
                .deductible(BigDecimal.valueOf(500)).status(PolicyStatus.ACTIVE).build();

        User policyholder = User.builder().id(UUID.randomUUID()).role(UserRole.POLICYHOLDER)
                .displayName("John Smith").email("john@test.com").build();

        newSubmittedClaim = Claim.builder()
                .id(claimId).claimNumber("CLM-2026-00001")
                .policy(policy).policyholderUser(policyholder).submittedByUser(policyholder)
                .status(ClaimStatus.NEW_SUBMITTED)
                .incidentDate(LocalDate.now().minusDays(1))
                .incidentLocation("M6 Motorway").incidentDescription("Collision")
                .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now())
                .build();
    }

    @Test
    void testAssignAdjuster_ValidRequest_TransitionsToUnderReview() {
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(newSubmittedClaim));
        when(userRepository.findById(adjusterId)).thenReturn(Optional.of(adjuster));
        when(claimRepository.save(any(Claim.class))).thenReturn(newSubmittedClaim);
        ClaimResponse mockResponse = new ClaimResponse(claimId, "CLM-2026-00001",
                UUID.randomUUID(), "ALZ-2026-00123", ClaimStatus.UNDER_REVIEW,
                LocalDate.now(), "M6", UUID.randomUUID(), adjusterId,
                OffsetDateTime.now(), OffsetDateTime.now());
        when(claimService.toClaimResponse(any())).thenReturn(mockResponse);
        doNothing().when(activityService).recordEvent(any(), any(), any(), any());

        ClaimResponse result = managerService.assignAdjuster(claimId, adjusterId, manager);

        assertThat(result.status()).isEqualTo(ClaimStatus.UNDER_REVIEW);
        assertThat(newSubmittedClaim.getStatus()).isEqualTo(ClaimStatus.UNDER_REVIEW);
        assertThat(newSubmittedClaim.getAssignedAdjuster()).isEqualTo(adjuster);
    }

    @Test
    void testAssignAdjuster_ClaimNotNewSubmitted_ThrowsConflict() {
        newSubmittedClaim.setStatus(ClaimStatus.UNDER_REVIEW);
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(newSubmittedClaim));

        assertThatThrownBy(() -> managerService.assignAdjuster(claimId, adjusterId, manager))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("NEW_SUBMITTED");
    }

    @Test
    void testAssignAdjuster_AdjusterNotFound_ThrowsNotFound() {
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(newSubmittedClaim));
        when(userRepository.findById(adjusterId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> managerService.assignAdjuster(claimId, adjusterId, manager))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void testAssignAdjuster_UserNotAdjuster_ThrowsBusiness() {
        User nonAdjuster = User.builder().id(adjusterId).role(UserRole.POLICYHOLDER)
                .displayName("Not Adjuster").build();
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(newSubmittedClaim));
        when(userRepository.findById(adjusterId)).thenReturn(Optional.of(nonAdjuster));

        assertThatThrownBy(() -> managerService.assignAdjuster(claimId, adjusterId, manager))
                .isInstanceOf(BusinessException.class);
    }
}
