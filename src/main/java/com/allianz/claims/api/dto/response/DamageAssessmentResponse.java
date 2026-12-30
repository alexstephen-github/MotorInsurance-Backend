package com.allianz.claims.api.dto.response;

import com.allianz.claims.domain.enums.DamageSeverity;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record DamageAssessmentResponse(
        UUID id,
        List<String> damageAreas,
        DamageSeverity severity,
        String assessmentNotes,
        BigDecimal repairCostEstimate,
        OffsetDateTime savedAt
) {}
