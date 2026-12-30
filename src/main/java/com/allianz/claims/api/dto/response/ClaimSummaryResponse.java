package com.allianz.claims.api.dto.response;

import com.allianz.claims.domain.enums.ClaimStatus;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ClaimSummaryResponse(
        UUID claimId,
        String claimNumber,
        String policyNumber,
        String policyholderName,
        String vehicleRegistration,
        ClaimStatus status,
        LocalDate incidentDate,
        String incidentLocation,
        OffsetDateTime createdAt
) {}
