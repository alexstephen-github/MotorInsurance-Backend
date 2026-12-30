package com.allianz.claims.service;

import com.allianz.claims.api.dto.request.PaymentRequest;
import com.allianz.claims.api.dto.response.PaymentResponse;
import com.allianz.claims.domain.entity.Claim;
import com.allianz.claims.domain.entity.Payment;
import com.allianz.claims.domain.entity.User;
import com.allianz.claims.domain.enums.ActivityEventType;
import com.allianz.claims.domain.enums.ClaimStatus;
import com.allianz.claims.exception.BusinessException;
import com.allianz.claims.exception.ResourceNotFoundException;
import com.allianz.claims.repository.ClaimRepository;
import com.allianz.claims.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private final ClaimRepository claimRepository;
    private final PaymentRepository paymentRepository;
    private final ActivityService activityService;

    /**
     * Process payment for an APPROVED claim. Transitions: APPROVED → SETTLED → CLOSED.
     * All three status transitions and all three activity events run within a single
     * @Transactional boundary (OQ-H02). Failure at any point rolls back all changes.
     */
    @Transactional
    public PaymentResponse processPayment(User adjuster, UUID claimId, PaymentRequest request) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (claim.getAssignedAdjuster() == null
                || !claim.getAssignedAdjuster().getId().equals(adjuster.getId())) {
            throw new AccessDeniedException("Claim is not assigned to you");
        }

        if (claim.getStatus() != ClaimStatus.APPROVED) {
            throw new BusinessException("Payment can only be processed for claims in APPROVED status");
        }

        if (paymentRepository.findByClaimId(claimId).isPresent()) {
            throw new BusinessException("Payment has already been recorded for this claim");
        }

        OffsetDateTime processedAt = OffsetDateTime.now();

        // Create payment record (Event 10)
        Payment payment = Payment.builder()
                .claim(claim)
                .paymentReference(request.paymentReference())
                .paymentAmount(request.paymentAmount())
                .paymentDate(request.paymentDate())
                .processedByAdjuster(adjuster)
                .processedAt(processedAt)
                .build();
        payment = paymentRepository.save(payment);

        activityService.recordEvent(claim, ActivityEventType.PAYMENT_RECORDED, adjuster,
                "Payment recorded — reference: " + request.paymentReference()
                        + ", amount: £" + request.paymentAmount()
                        + " by " + adjuster.getDisplayName());

        // Transition APPROVED → SETTLED (Event 11)
        claim.setStatus(ClaimStatus.SETTLED);
        claimRepository.save(claim);

        activityService.recordEvent(claim, ActivityEventType.CLAIM_SETTLED, adjuster,
                "Claim settled after payment processing by " + adjuster.getDisplayName());

        // Transition SETTLED → CLOSED (Event 12)
        claim.setStatus(ClaimStatus.CLOSED);
        claim.setClosedAt(processedAt);
        claim = claimRepository.save(claim);

        activityService.recordEvent(claim, ActivityEventType.CLAIM_CLOSED, adjuster,
                "Claim closed by " + adjuster.getDisplayName());

        log.info("Payment processed for claimId={} by adjusterId={}, claim now CLOSED", claimId, adjuster.getId());

        return new PaymentResponse(
                payment.getId(),
                claim.getId(),
                claim.getClaimNumber(),
                claim.getStatus(),
                payment.getPaymentReference(),
                payment.getPaymentAmount(),
                payment.getPaymentDate(),
                payment.getProcessedAt()
        );
    }
}
