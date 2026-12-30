package com.allianz.claims.api.dto.response;

import com.allianz.claims.domain.enums.ClaimStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record PaymentResponse(
        UUID paymentId,
        UUID claimId,
        String claimNumber,
        ClaimStatus claimStatus,
        String paymentReference,
        BigDecimal paymentAmount,
        LocalDate paymentDate,
        OffsetDateTime processedAt
) {}
