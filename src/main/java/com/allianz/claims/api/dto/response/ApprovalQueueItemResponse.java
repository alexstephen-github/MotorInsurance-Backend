package com.allianz.claims.api.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record ApprovalQueueItemResponse(
        UUID claimId,
        String claimNumber,
        String policyholderName,
        String vehicleRegistration,
        BigDecimal settlementAmount,
        OffsetDateTime submittedAt,
        UUID settlementId,
        List<SettlementLineItemResponse> lineItems,
        BigDecimal overrideAmount,
        String overrideJustification
) {}
