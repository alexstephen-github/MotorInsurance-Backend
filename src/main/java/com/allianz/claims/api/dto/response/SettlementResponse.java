package com.allianz.claims.api.dto.response;

import com.allianz.claims.domain.enums.SettlementApprovalStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record SettlementResponse(
        UUID id,
        UUID claimId,
        BigDecimal recommendedPayout,
        BigDecimal overrideAmount,
        String overrideJustification,
        BigDecimal finalPayout,
        SettlementApprovalStatus approvalStatus,
        String rejectionReason,
        OffsetDateTime submittedAt,
        OffsetDateTime decidedAt
) {}
