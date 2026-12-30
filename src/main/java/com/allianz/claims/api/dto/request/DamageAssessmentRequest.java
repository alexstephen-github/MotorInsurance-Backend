package com.allianz.claims.api.dto.request;

import com.allianz.claims.domain.enums.DamageSeverity;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record DamageAssessmentRequest(
        @NotNull(message = "Damage areas are required")
        @Size(min = 1, message = "At least one damage area must be selected")
        List<String> damageAreas,

        DamageSeverity severity,

        String assessmentNotes,

        @DecimalMin(value = "0.0", inclusive = true, message = "Repair cost estimate must be a positive value")
        BigDecimal repairCostEstimate
) {}
