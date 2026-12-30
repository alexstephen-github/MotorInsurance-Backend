package com.allianz.claims.api.dto.response;

import com.allianz.claims.domain.enums.ClaimStatus;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ClaimResponse(
        UUID claimId,
        String claimNumber,
        UUID policyId,
        String policyNumber,
        ClaimStatus status,
        LocalDate incidentDate,
        String incidentLocation,
        UUID policyholderUserId,
        UUID assignedAdjusterId,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {}
