package com.allianz.claims.api.dto.response;

import java.math.BigDecimal;

public record SettlementLineItemResponse(
        String label,
        BigDecimal amount,
        boolean applied
) {}
