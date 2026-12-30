package com.allianz.claims.api.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record SettlementCalculationResponse(
        UUID claimId,
        BigDecimal repairCostEstimate,
        BigDecimal deductible,
        BigDecimal depreciationAdjustment,
        int depreciationRatePct,
        boolean coverageLimitCapApplied,
        BigDecimal coverageLimit,
        BigDecimal recommendedPayout
) {}
