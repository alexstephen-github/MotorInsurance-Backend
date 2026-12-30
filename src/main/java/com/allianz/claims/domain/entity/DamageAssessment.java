package com.allianz.claims.domain.entity;

import com.allianz.claims.domain.converter.StringListConverter;
import com.allianz.claims.domain.enums.DamageSeverity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "damage_assessment")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DamageAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "claim_id", nullable = false, unique = true)
    private Claim claim;

    @Convert(converter = StringListConverter.class)
    @Column(name = "damage_areas", nullable = false, columnDefinition = "TEXT")
    private List<String> damageAreas;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private DamageSeverity severity;

    @Column(name = "assessment_notes", columnDefinition = "TEXT")
    private String assessmentNotes;

    @Column(name = "repair_cost_estimate", precision = 12, scale = 2)
    private BigDecimal repairCostEstimate;

    @Column(name = "saved_at", nullable = false)
    private OffsetDateTime savedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "saved_by_adjuster_id", nullable = false)
    private User savedByAdjuster;

    @PrePersist
    @PreUpdate
    protected void onSave() {
        savedAt = OffsetDateTime.now();
    }
}
