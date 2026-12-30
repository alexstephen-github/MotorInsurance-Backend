package com.allianz.claims.domain.entity;

import com.allianz.claims.domain.enums.SettlementApprovalStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "settlement")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Settlement {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "claim_id", nullable = false)
    private Claim claim;

    @Column(name = "recommended_payout", nullable = false, precision = 12, scale = 2)
    private BigDecimal recommendedPayout;

    @Column(name = "override_amount", precision = 12, scale = 2)
    private BigDecimal overrideAmount;

    @Column(name = "override_justification", columnDefinition = "TEXT")
    private String overrideJustification;

    @Column(name = "final_payout", nullable = false, precision = 12, scale = 2)
    private BigDecimal finalPayout;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "submitted_by_adjuster_id", nullable = false)
    private User submittedByAdjuster;

    @Column(name = "submitted_at", nullable = false)
    private OffsetDateTime submittedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false, length = 25)
    @Builder.Default
    private SettlementApprovalStatus approvalStatus = SettlementApprovalStatus.PENDING;

    @Column(name = "manager_decision", length = 20)
    private String managerDecision;

    @Column(name = "rejection_reason", columnDefinition = "TEXT")
    private String rejectionReason;

    @Column(name = "decided_at")
    private OffsetDateTime decidedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by_manager_id")
    private User decidedByManager;

    // Breakdown components stored at submission time for manager approval view (US-06-004)
    @Column(name = "repair_cost_estimate", precision = 12, scale = 2)
    private BigDecimal repairCostEstimate;

    @Column(name = "deductible_applied", precision = 12, scale = 2)
    private BigDecimal deductibleApplied;

    @Column(name = "depreciation_adjustment", precision = 12, scale = 2)
    private BigDecimal depreciationAdjustment;

    @Column(name = "coverage_cap_applied")
    @Builder.Default
    private Boolean coverageCapApplied = false;

    @PrePersist
    protected void onCreate() {
        if (submittedAt == null) {
            submittedAt = OffsetDateTime.now();
        }
    }
}
