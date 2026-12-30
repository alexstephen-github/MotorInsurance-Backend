package com.allianz.claims.api.dto.request;

import java.math.BigDecimal;

public record SettlementSubmitRequest(
        BigDecimal overrideAmount,
        String overrideJustification
) {}
