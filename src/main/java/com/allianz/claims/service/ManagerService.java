package com.allianz.claims.service;

import com.allianz.claims.api.dto.response.*;
import com.allianz.claims.domain.entity.*;
import com.allianz.claims.domain.enums.ActivityEventType;
import com.allianz.claims.domain.enums.ClaimStatus;
import com.allianz.claims.domain.enums.SettlementApprovalStatus;
import com.allianz.claims.domain.enums.UserRole;
import com.allianz.claims.exception.BusinessException;
import com.allianz.claims.exception.ConflictException;
import com.allianz.claims.exception.ResourceNotFoundException;
import com.allianz.claims.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class ManagerService {

    private static final int PRIORITY_DAYS_THRESHOLD = 3;

    private final ClaimRepository claimRepository;
    private final UserRepository userRepository;
    private final ActivityService activityService;
    private final ClaimService claimService;
    private final ClaimPartiesRepository claimPartiesRepository;
    private final SettlementRepository settlementRepository;
    private final AdjusterService adjusterService;
    private final FraudFlagRepository fraudFlagRepository;
    private final PaymentRepository paymentRepository;

    @Transactional(readOnly = true)
    public PageResponse<TriageClaimResponse> getTriageQueue(Pageable pageable) {
        Page<Claim> page = claimRepository.findByStatus(ClaimStatus.NEW_SUBMITTED, pageable);
        return new PageResponse<>(
                page.getContent().stream().map(this::toTriageResponse).toList(),
                new PageResponse.PageInfo(page.getNumber(), page.getSize(),
                        page.getTotalElements(), page.getTotalPages())
        );
    }

    @Transactional
    public ClaimResponse assignAdjuster(UUID claimId, UUID adjusterId, User manager) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (claim.getStatus() != ClaimStatus.NEW_SUBMITTED) {
            throw new ConflictException("Claim is not in NEW_SUBMITTED status; cannot assign adjuster");
        }

        User adjuster = userRepository.findById(adjusterId)
                .orElseThrow(() -> new ResourceNotFoundException("Adjuster not found: " + adjusterId));

        if (adjuster.getRole() != UserRole.CLAIMS_ADJUSTER) {
            throw new BusinessException("User is not a Claims Adjuster");
        }

        claim.setAssignedAdjuster(adjuster);
        claim.setStatus(ClaimStatus.UNDER_REVIEW);
        claim = claimRepository.save(claim);

        activityService.recordEvent(claim, ActivityEventType.ADJUSTER_ASSIGNED, manager,
                "Adjuster assigned: " + adjuster.getDisplayName() + " by manager " + manager.getDisplayName());

        log.info("Adjuster {} assigned to claim {} by manager {}", adjusterId, claimId, manager.getId());
        return claimService.toClaimResponse(claim);
    }

    @Transactional(readOnly = true)
    public PageResponse<AdjusterResponse> listAdjusters(Pageable pageable) {
        Page<User> page = userRepository.findByRole(UserRole.CLAIMS_ADJUSTER, pageable);
        return new PageResponse<>(
                page.getContent().stream().map(this::toAdjusterResponse).toList(),
                new PageResponse.PageInfo(page.getNumber(), page.getSize(),
                        page.getTotalElements(), page.getTotalPages())
        );
    }

    private TriageClaimResponse toTriageResponse(Claim claim) {
        int daysOpen = (int) ChronoUnit.DAYS.between(claim.getCreatedAt().toLocalDate(), LocalDate.now());

        boolean injuriesFlag = claimPartiesRepository
                .findByClaimId(claim.getId())
                .map(ClaimParties::getInjuriesReported)
                .orElse(false);

        String priority;
        String reason;

        if (injuriesFlag && daysOpen > PRIORITY_DAYS_THRESHOLD) {
            priority = "CRITICAL";
            reason = "Injuries reported and claim aged beyond " + PRIORITY_DAYS_THRESHOLD + " days";
        } else if (injuriesFlag) {
            priority = "HIGH";
            reason = "Injuries reported";
        } else if (daysOpen > PRIORITY_DAYS_THRESHOLD) {
            priority = "MEDIUM";
            reason = "Claim has been open for " + daysOpen + " days (beyond " + PRIORITY_DAYS_THRESHOLD + "-day threshold)";
        } else {
            priority = "LOW";
            reason = "Standard claim — no injuries, within processing window";
        }

        return new TriageClaimResponse(
                claim.getId(),
                claim.getClaimNumber(),
                claim.getPolicyholderUser().getDisplayName(),
                claim.getPolicy().getVehicleRegistration(),
                claim.getIncidentDate(),
                claim.getIncidentLocation(),
                claim.getCreatedAt(),
                priority,
                reason,
                daysOpen,
                0,
                injuriesFlag
        );
    }

    // ── US-06-003: Approval Queue ─────────────────────────────────────────────

    @Transactional(readOnly = true)
    public PageResponse<ApprovalQueueItemResponse> getApprovalQueue(Pageable pageable) {
        Page<Settlement> page = settlementRepository.findByApprovalStatus(SettlementApprovalStatus.PENDING, pageable);
        return new PageResponse<>(
                page.getContent().stream().map(this::toApprovalQueueItem).toList(),
                new PageResponse.PageInfo(page.getNumber(), page.getSize(),
                        page.getTotalElements(), page.getTotalPages())
        );
    }

    // ── US-06-004: Approve / Reject Settlement ────────────────────────────────

    @Transactional
    public SettlementResponse approveSettlement(UUID claimId, User manager) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (claim.getStatus() != ClaimStatus.PENDING_MANAGER_APPROVAL) {
            throw new BusinessException("Claim is not awaiting manager approval");
        }

        Settlement settlement = settlementRepository.findTopByClaimIdOrderBySubmittedAtDesc(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("No settlement found for claim: " + claimId));

        settlement.setApprovalStatus(SettlementApprovalStatus.APPROVED);
        settlement.setManagerDecision("APPROVED");
        settlement.setDecidedAt(OffsetDateTime.now());
        settlement.setDecidedByManager(manager);
        settlement = settlementRepository.save(settlement);

        claim.setStatus(ClaimStatus.APPROVED);
        claimRepository.save(claim);

        activityService.recordEvent(claim, ActivityEventType.SETTLEMENT_APPROVED, manager,
                "Settlement approved by manager " + manager.getDisplayName());

        log.info("Settlement approved for claimId={} by manager {}", claimId, manager.getId());
        return adjusterService.toSettlementResponse(settlement);
    }

    @Transactional
    public SettlementResponse rejectSettlement(UUID claimId, String rejectionReason, User manager) {
        if (rejectionReason == null || rejectionReason.isBlank()) {
            throw new BusinessException("Rejection reason is required");
        }

        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (claim.getStatus() != ClaimStatus.PENDING_MANAGER_APPROVAL) {
            throw new BusinessException("Claim is not awaiting manager approval");
        }

        Settlement settlement = settlementRepository.findTopByClaimIdOrderBySubmittedAtDesc(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("No settlement found for claim: " + claimId));

        settlement.setApprovalStatus(SettlementApprovalStatus.REJECTED);
        settlement.setManagerDecision("REJECTED");
        settlement.setRejectionReason(rejectionReason);
        settlement.setDecidedAt(OffsetDateTime.now());
        settlement.setDecidedByManager(manager);
        settlement = settlementRepository.save(settlement);

        claim.setStatus(ClaimStatus.REJECTED_BY_MANAGER);
        claimRepository.save(claim);

        activityService.recordEvent(claim, ActivityEventType.SETTLEMENT_REJECTED, manager,
                "Settlement rejected by manager " + manager.getDisplayName()
                        + " — reason: " + rejectionReason);

        log.info("Settlement rejected for claimId={} by manager {}", claimId, manager.getId());
        return adjusterService.toSettlementResponse(settlement);
    }

    // ── OQ-06: Return to Adjuster ─────────────────────────────────────────────

    @Transactional
    public ClaimResponse returnToAdjuster(UUID claimId, User manager) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (claim.getStatus() != ClaimStatus.ESCALATED) {
            throw new BusinessException("Claim must be in ESCALATED status to return to adjuster");
        }

        claim.setStatus(ClaimStatus.UNDER_REVIEW);
        claim = claimRepository.save(claim);

        activityService.recordEvent(claim, ActivityEventType.ADJUSTER_ASSIGNED, manager,
                "Claim returned to adjuster by manager " + manager.getDisplayName());

        log.info("Claim {} returned to adjuster by manager {}", claimId, manager.getId());
        return claimService.toClaimResponse(claim);
    }

    // ── US-08-001: KPI Cards ──────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public KPIResponse getKpis() {
        Double averageCycleTimeDays = claimRepository.findAverageCycleTimeDays();
        BigDecimal averagePayout = paymentRepository.findAveragePayoutForSettledOrClosedClaims();

        long totalClaims = claimRepository.count();
        long claimsWithFraud = fraudFlagRepository.countDistinctClaimsWithFlags();
        double fraudFlagRatePct = totalClaims > 0
                ? BigDecimal.valueOf(claimsWithFraud * 100.0 / totalClaims)
                        .setScale(1, RoundingMode.HALF_UP).doubleValue()
                : 0.0;

        return new KPIResponse(
                averageCycleTimeDays != null
                        ? BigDecimal.valueOf(averageCycleTimeDays).setScale(1, RoundingMode.HALF_UP).doubleValue()
                        : 0.0,
                averagePayout != null ? averagePayout.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO,
                fraudFlagRatePct
        );
    }

    // ── US-08-002: Claims by Status Chart ────────────────────────────────────

    @Transactional(readOnly = true)
    public ClaimsByStatusResponse getClaimsByStatus() {
        // Seed all 9 statuses with 0 so chart always shows complete x-axis
        Map<String, Long> counts = new LinkedHashMap<>();
        for (ClaimStatus s : ClaimStatus.values()) {
            counts.put(s.name(), 0L);
        }
        List<Object[]> rows = claimRepository.findClaimCountsByStatus();
        for (Object[] row : rows) {
            String status = (String) row[0];
            long count = ((Number) row[1]).longValue();
            counts.put(status, count);
        }

        List<ClaimsByStatusResponse.StatusCount> data = counts.entrySet().stream()
                .map(e -> new ClaimsByStatusResponse.StatusCount(e.getKey(), toLabel(e.getKey()), e.getValue()))
                .toList();

        return new ClaimsByStatusResponse(data);
    }

    // ── US-08-003: Claims Submitted Over Time Chart ───────────────────────────

    @Transactional(readOnly = true)
    public ClaimsOverTimeResponse getClaimsOverTime() {
        List<Object[]> rows = claimRepository.findClaimsSubmittedByDay();
        List<ClaimsOverTimeResponse.TimePeriodCount> data = rows.stream()
                .map(row -> new ClaimsOverTimeResponse.TimePeriodCount(
                        (String) row[0],
                        ((Number) row[1]).longValue()))
                .toList();
        return new ClaimsOverTimeResponse("day", data);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private AdjusterResponse toAdjusterResponse(User adjuster) {
        long activeCount = userRepository.countActiveClaimsByAdjusterId(adjuster.getId());
        return new AdjusterResponse(
                adjuster.getId(),
                adjuster.getDisplayName(),
                adjuster.getEmail(),
                activeCount
        );
    }

    private ApprovalQueueItemResponse toApprovalQueueItem(Settlement s) {
        Claim claim = s.getClaim();
        List<SettlementLineItemResponse> lineItems = buildSettlementLineItems(s);
        return new ApprovalQueueItemResponse(
                claim.getId(),
                claim.getClaimNumber(),
                claim.getPolicy().getPolicyholderName(),
                claim.getPolicy().getVehicleRegistration(),
                s.getFinalPayout(),
                s.getSubmittedAt(),
                s.getId(),
                lineItems,
                s.getOverrideAmount(),
                s.getOverrideJustification()
        );
    }

    private List<SettlementLineItemResponse> buildSettlementLineItems(Settlement s) {
        List<SettlementLineItemResponse> items = new ArrayList<>();
        if (s.getRepairCostEstimate() != null) {
            items.add(new SettlementLineItemResponse("Repair Cost Estimate", s.getRepairCostEstimate(), true));
        }
        if (s.getDeductibleApplied() != null) {
            items.add(new SettlementLineItemResponse("Deductible", s.getDeductibleApplied().negate(), true));
        }
        if (s.getDepreciationAdjustment() != null) {
            items.add(new SettlementLineItemResponse("Depreciation Adjustment", s.getDepreciationAdjustment().negate(), true));
        }
        boolean capped = Boolean.TRUE.equals(s.getCoverageCapApplied());
        items.add(new SettlementLineItemResponse("Coverage Limit Cap Applied", null, capped));
        items.add(new SettlementLineItemResponse("Recommended Payout", s.getRecommendedPayout(), true));
        return items;
    }

    private String toLabel(String status) {
        return switch (status) {
            case "NEW_SUBMITTED" -> "New - Submitted";
            case "UNDER_REVIEW" -> "Under Review";
            case "ESCALATED" -> "Escalated";
            case "ASSESSED" -> "Assessed";
            case "PENDING_MANAGER_APPROVAL" -> "Pending Manager Approval";
            case "APPROVED" -> "Approved";
            case "REJECTED_BY_MANAGER" -> "Rejected by Manager";
            case "SETTLED" -> "Settled";
            case "CLOSED" -> "Closed";
            default -> status;
        };
    }
}
