package com.allianz.claims.service;

import com.allianz.claims.api.dto.request.PaymentRequest;
import com.allianz.claims.api.dto.response.PaymentResponse;
import com.allianz.claims.domain.entity.*;
import com.allianz.claims.domain.enums.ClaimStatus;
import com.allianz.claims.domain.enums.PolicyStatus;
import com.allianz.claims.domain.enums.UserRole;
import com.allianz.claims.exception.BusinessException;
import com.allianz.claims.exception.ResourceNotFoundException;
import com.allianz.claims.repository.ClaimRepository;
import com.allianz.claims.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock private ClaimRepository claimRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private ActivityService activityService;

    @InjectMocks private PaymentService paymentService;

    private User adjuster;
    private Policy policy;
    private Claim claim;
    private final UUID claimId = UUID.randomUUID();
    private final UUID adjId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        adjuster = User.builder().id(adjId).email("adj@test.com")
                .role(UserRole.CLAIMS_ADJUSTER).displayName("Alice Chen").build();

        policy = Policy.builder()
                .id(UUID.randomUUID()).policyNumber("ALZ-2026-00123")
                .vehicleRegistration("AB12 CDE").policyholderName("John Smith")
                .coverageType("Comprehensive").coverageLimit(BigDecimal.valueOf(50000))
                .deductible(BigDecimal.valueOf(500)).status(PolicyStatus.ACTIVE).build();

        claim = Claim.builder()
                .id(claimId).claimNumber("CLM-2026-00001")
                .policy(policy)
                .policyholderUser(User.builder().id(UUID.randomUUID()).role(UserRole.POLICYHOLDER).build())
                .submittedByUser(User.builder().id(UUID.randomUUID()).role(UserRole.POLICYHOLDER).build())
                .assignedAdjuster(adjuster)
                .status(ClaimStatus.APPROVED)
                .incidentDate(LocalDate.now().minusDays(10))
                .incidentTime(LocalTime.of(14, 30))
                .incidentLocation("M6 Motorway")
                .incidentDescription("Rear-end collision")
                .createdAt(OffsetDateTime.now().minusDays(5))
                .updatedAt(OffsetDateTime.now())
                .build();
    }

    // ── US-07-001: Process Payment ────────────────────────────────────────────

    @Test
    void testProcessPayment_ApprovedClaim_CreatesPaymentAndTransitionsToClose() {
        PaymentRequest request = new PaymentRequest("PAY-REF-001", BigDecimal.valueOf(7500), LocalDate.now());

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(paymentRepository.findByClaimId(claimId)).thenReturn(Optional.empty());

        Payment savedPayment = Payment.builder()
                .id(UUID.randomUUID()).claim(claim)
                .paymentReference("PAY-REF-001")
                .paymentAmount(BigDecimal.valueOf(7500))
                .paymentDate(LocalDate.now())
                .processedByAdjuster(adjuster)
                .processedAt(OffsetDateTime.now())
                .build();
        when(paymentRepository.save(any())).thenReturn(savedPayment);
        when(claimRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse result = paymentService.processPayment(adjuster, claimId, request);

        assertThat(result).isNotNull();
        assertThat(result.paymentReference()).isEqualTo("PAY-REF-001");
        assertThat(result.paymentAmount()).isEqualByComparingTo(BigDecimal.valueOf(7500));
        assertThat(result.claimStatus()).isEqualTo(ClaimStatus.CLOSED);
    }

    @Test
    void testProcessPayment_TransactionBoundary_AllThreeEventsRecorded() {
        PaymentRequest request = new PaymentRequest("PAY-REF-002", BigDecimal.valueOf(5000), LocalDate.now());

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(paymentRepository.findByClaimId(claimId)).thenReturn(Optional.empty());

        Payment savedPayment = Payment.builder().id(UUID.randomUUID()).claim(claim)
                .paymentReference("PAY-REF-002").paymentAmount(BigDecimal.valueOf(5000))
                .paymentDate(LocalDate.now()).processedByAdjuster(adjuster)
                .processedAt(OffsetDateTime.now()).build();
        when(paymentRepository.save(any())).thenReturn(savedPayment);
        when(claimRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        paymentService.processPayment(adjuster, claimId, request);

        // Verify all 3 activity events recorded in order
        verify(activityService).recordEvent(any(), eq(com.allianz.claims.domain.enums.ActivityEventType.PAYMENT_RECORDED), eq(adjuster), any());
        verify(activityService).recordEvent(any(), eq(com.allianz.claims.domain.enums.ActivityEventType.CLAIM_SETTLED), eq(adjuster), any());
        verify(activityService).recordEvent(any(), eq(com.allianz.claims.domain.enums.ActivityEventType.CLAIM_CLOSED), eq(adjuster), any());
    }

    @Test
    void testProcessPayment_ClaimNotApproved_ThrowsBusinessException() {
        claim.setStatus(ClaimStatus.PENDING_MANAGER_APPROVAL);
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));

        PaymentRequest request = new PaymentRequest("PAY-REF-003", BigDecimal.valueOf(5000), LocalDate.now());

        assertThatThrownBy(() -> paymentService.processPayment(adjuster, claimId, request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("APPROVED");
    }

    @Test
    void testProcessPayment_ClaimNotAssignedToAdjuster_ThrowsAccessDenied() {
        User otherAdjuster = User.builder().id(UUID.randomUUID()).role(UserRole.CLAIMS_ADJUSTER)
                .displayName("Other Adjuster").build();
        PaymentRequest request = new PaymentRequest("PAY-REF-004", BigDecimal.valueOf(5000), LocalDate.now());

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));

        assertThatThrownBy(() -> paymentService.processPayment(otherAdjuster, claimId, request))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testProcessPayment_ClaimNotFound_ThrowsResourceNotFoundException() {
        when(claimRepository.findById(claimId)).thenReturn(Optional.empty());
        PaymentRequest request = new PaymentRequest("PAY-REF-005", BigDecimal.valueOf(5000), LocalDate.now());

        assertThatThrownBy(() -> paymentService.processPayment(adjuster, claimId, request))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void testProcessPayment_AlreadyProcessed_ThrowsBusinessException() {
        Payment existing = Payment.builder().id(UUID.randomUUID()).claim(claim).build();
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(paymentRepository.findByClaimId(claimId)).thenReturn(Optional.of(existing));

        PaymentRequest request = new PaymentRequest("PAY-REF-006", BigDecimal.valueOf(5000), LocalDate.now());

        assertThatThrownBy(() -> paymentService.processPayment(adjuster, claimId, request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("already been recorded");
    }

    @Test
    void testProcessPayment_SetsClosedAt_OnClaim() {
        PaymentRequest request = new PaymentRequest("PAY-REF-007", BigDecimal.valueOf(7500), LocalDate.now());

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(paymentRepository.findByClaimId(claimId)).thenReturn(Optional.empty());

        Payment savedPayment = Payment.builder().id(UUID.randomUUID()).claim(claim)
                .paymentReference("PAY-REF-007").paymentAmount(BigDecimal.valueOf(7500))
                .paymentDate(LocalDate.now()).processedByAdjuster(adjuster)
                .processedAt(OffsetDateTime.now()).build();
        when(paymentRepository.save(any())).thenReturn(savedPayment);

        ArgumentCaptor<Claim> claimCaptor = ArgumentCaptor.forClass(Claim.class);
        when(claimRepository.save(claimCaptor.capture())).thenAnswer(inv -> inv.getArgument(0));

        paymentService.processPayment(adjuster, claimId, request);

        // The last saved claim should have closedAt set and status CLOSED
        Claim lastSaved = claimCaptor.getValue();
        assertThat(lastSaved.getStatus()).isEqualTo(ClaimStatus.CLOSED);
        assertThat(lastSaved.getClosedAt()).isNotNull();
    }

    // ── US-07-002: Claim remains CLOSED (terminal state) ─────────────────────

    @Test
    void testProcessPayment_ClosedClaimIsTerminal_CannotProcessPaymentAgain() {
        claim.setStatus(ClaimStatus.CLOSED);
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));

        PaymentRequest request = new PaymentRequest("PAY-REF-008", BigDecimal.valueOf(5000), LocalDate.now());

        assertThatThrownBy(() -> paymentService.processPayment(adjuster, claimId, request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("APPROVED");
    }
}
