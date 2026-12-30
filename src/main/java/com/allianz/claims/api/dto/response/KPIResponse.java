package com.allianz.claims.api.dto.response;

import java.math.BigDecimal;

public record KPIResponse(
        Double averageCycleTimeDays,
        BigDecimal averagePayoutAmount,
        Double fraudFlagRatePct
) {}
