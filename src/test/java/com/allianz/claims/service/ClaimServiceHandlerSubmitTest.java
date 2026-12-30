package com.allianz.claims.service;

import com.allianz.claims.api.dto.request.ClaimPartiesRequest;
import com.allianz.claims.api.dto.request.CreateClaimRequest;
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
import org.mockito.ArgumentCaptor;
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

/**
 * Regression tests for DEF-03: Claims Handler FNOL — policyholderUserId not set correctly.
 *
 * Before the fix, the DTO had no policyholderUserId field and submitClaim() always assigned
 * policyholderUser = currentUser, so Claims Handler-submitted claims were attributed to the
 * Handler instead of the Policyholder.
 */
@ExtendWith(MockitoExtension.class)
class ClaimServiceHandlerSubmitTest {

    @Mock private ClaimRepository claimRepository;
    @Mock private ClaimPartiesRepository claimPartiesRepository;
    @Mock private PolicyRepository policyRepository;
    @Mock private EvidenceRepository evidenceRepository;
    @Mock private ActivityService activityService;
    @Mock private UserRepository userRepository;
    @Mock private SettlementRepository settlementRepository;

    @InjectMocks private ClaimService claimService;

    private User handler;
    private User policyholder;
    private Policy policy;

    private final UUID handlerId = UUID.randomUUID();
    private final UUID policyholderId = UUID.randomUUID();
    private final UUID policyId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        handler = User.builder()
                .id(handlerId)
                .email("handler@test.com")
                .role(UserRole.CLAIMS_HANDLER)
                .displayName("Jane Handler")
                .build();

        policyholder = User.builder()
                .id(policyholderId)
                .email("ph@test.com")
                .role(UserRole.POLICYHOLDER)
                .displayName("John Policyholder")
                .build();

        policy = Policy.builder()
                .id(policyId)
                .policyNumber("ALZ-2026-00099")
                .vehicleRegistration("XY99 ZZZ")
                .coverageType("Comprehensive")
                .coverageLimit(BigDecimal.valueOf(50000))
                .deductible(BigDecimal.valueOf(500))
                .status(PolicyStatus.ACTIVE)
                .policyholderName("John Policyholder")
                .build();
    }

    private CreateClaimRequest handlerRequest(UUID targetPolicyholderId) {
        return new CreateClaimRequest(
                policyId,
                LocalDate.now().minusDays(1),
                "10:00:00",
                "A1 Motorway",
                "Side-swipe collision",
                null,
                null,
                new ClaimPartiesRequest(false, false, null, null, null, null),
                targetPolicyholderId
        );
    }

    private Claim savedClaim(User policyholderUser, User submittedBy) {
        return Claim.builder()
                .id(UUID.randomUUID())
                .claimNumber("CLM-2026-00010")
                .policy(policy)
                .policyholderUser(policyholderUser)
                .submittedByUser(submittedBy)
                .status(ClaimStatus.NEW_SUBMITTED)
                .incidentDate(LocalDate.now().minusDays(1))
                .incidentLocation("A1 Motorway")
                .incidentDescription("Side-swipe collision")
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();
    }

    // -------------------------------------------------------------------------
    // AC2 + AC3: Handler submits on behalf of a Policyholder
    // policyholderUser must be the Policyholder; submittedByUser must be the Handler
    // -------------------------------------------------------------------------
    @Test
    void testSubmitClaim_HandlerOnBehalfOfPolicyholder_SetsCorrectPolicyholderUser() {
        when(policyRepository.findById(policyId)).thenReturn(Optional.of(policy));
        when(userRepository.findById(policyholderId)).thenReturn(Optional.of(policyholder));
        when(claimRepository.findMaxClaimSequence()).thenReturn(0);
        when(claimRepository.save(any(Claim.class))).thenAnswer(inv -> inv.getArgument(0));
        doNothing().when(activityService).recordEvent(any(), any(), any(), any());

        claimService.submitClaim(handler, handlerRequest(policyholderId));

        ArgumentCaptor<Claim> captor = ArgumentCaptor.forClass(Claim.class);
        verify(claimRepository).save(captor.capture());
        Claim saved = captor.getValue();

        // AC2: policyholderUser must be the actual Policyholder, not the Handler
        assertThat(saved.getPolicyholderUser().getId())
                .as("policyholderUser must be the Policyholder, not the Handler")
                .isEqualTo(policyholderId);

        // AC3: submittedByUser must record the Handler who submitted
        assertThat(saved.getSubmittedByUser().getId())
                .as("submittedByUser must be the Claims Handler")
                .isEqualTo(handlerId);
    }

    // -------------------------------------------------------------------------
    // AC4: Policyholder self-submit — no policyholderUserId in request
    // This path must remain unaffected by the fix (regression guard)
    // -------------------------------------------------------------------------
    @Test
    void testSubmitClaim_PolicyholderSelfSubmit_UsesCurrentUserAsPolicyholder() {
        User selfPolicyholder = User.builder()
                .id(UUID.randomUUID())
                .email("self@test.com")
                .role(UserRole.POLICYHOLDER)
                .displayName("Self Policyholder")
                .build();

        CreateClaimRequest selfRequest = new CreateClaimRequest(
                policyId,
                LocalDate.now().minusDays(1),
                "09:00:00",
                "B4040 Road",
                "Rear-end collision",
                null, null,
                new ClaimPartiesRequest(false, false, null, null, null, null),
                null  // no policyholderUserId — self-submit path
        );

        when(policyRepository.findById(policyId)).thenReturn(Optional.of(policy));
        when(claimRepository.findMaxClaimSequence()).thenReturn(0);
        when(claimRepository.save(any(Claim.class))).thenAnswer(inv -> inv.getArgument(0));
        doNothing().when(activityService).recordEvent(any(), any(), any(), any());

        claimService.submitClaim(selfPolicyholder, selfRequest);

        ArgumentCaptor<Claim> captor = ArgumentCaptor.forClass(Claim.class);
        verify(claimRepository).save(captor.capture());
        Claim saved = captor.getValue();

        assertThat(saved.getPolicyholderUser().getId())
                .as("Self-submit: policyholderUser must be the authenticated Policyholder")
                .isEqualTo(selfPolicyholder.getId());
        assertThat(saved.getSubmittedByUser().getId())
                .isEqualTo(selfPolicyholder.getId());
    }

    // -------------------------------------------------------------------------
    // Authorization guard: non-Handler caller providing policyholderUserId → rejected
    // -------------------------------------------------------------------------
    @Test
    void testSubmitClaim_NonHandlerProvidesPolicyholderUserId_ThrowsBusinessException() {
        User adjuster = User.builder()
                .id(UUID.randomUUID())
                .email("adj@test.com")
                .role(UserRole.CLAIMS_ADJUSTER)
                .displayName("Alice Adjuster")
                .build();

        when(policyRepository.findById(policyId)).thenReturn(Optional.of(policy));

        assertThatThrownBy(() -> claimService.submitClaim(adjuster, handlerRequest(policyholderId)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Claims Handler");
    }

    // -------------------------------------------------------------------------
    // Handler provides a policyholderUserId that does not exist → ResourceNotFoundException
    // -------------------------------------------------------------------------
    @Test
    void testSubmitClaim_HandlerUnknownPolicyholderId_ThrowsResourceNotFoundException() {
        UUID unknownId = UUID.randomUUID();
        when(policyRepository.findById(policyId)).thenReturn(Optional.of(policy));
        when(userRepository.findById(unknownId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> claimService.submitClaim(handler, handlerRequest(unknownId)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Policyholder not found");
    }

    // -------------------------------------------------------------------------
    // Handler provides a policyholderUserId that maps to a non-Policyholder user → rejected
    // -------------------------------------------------------------------------
    @Test
    void testSubmitClaim_HandlerTargetsNonPolicyholderUser_ThrowsBusinessException() {
        User anotherHandler = User.builder()
                .id(UUID.randomUUID())
                .email("other-handler@test.com")
                .role(UserRole.CLAIMS_HANDLER)
                .displayName("Other Handler")
                .build();

        when(policyRepository.findById(policyId)).thenReturn(Optional.of(policy));
        when(userRepository.findById(anotherHandler.getId())).thenReturn(Optional.of(anotherHandler));

        assertThatThrownBy(() -> claimService.submitClaim(handler, handlerRequest(anotherHandler.getId())))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("not a Policyholder");
    }
}
