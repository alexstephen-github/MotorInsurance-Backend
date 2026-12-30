package com.allianz.claims.api.dto.response;

import com.allianz.claims.domain.enums.ClaimStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ClaimDetailResponse(
        UUID claimId,
        String claimNumber,
        UUID policyId,
        String policyNumber,
        // Policy summary for the claim detail's "Policy & Vehicle" section (US-03-002 AC1)
        String policyholderName,
        String vehicleRegistration,
        String coverageType,
        ClaimStatus status,
        LocalDate incidentDate,
        LocalTime incidentTime,
        String incidentLocation,
        String incidentDescription,
        String weatherConditions,
        String roadConditions,
        ClaimPartiesResponse parties,
        int evidenceCount,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        // US-07-003: Policyholder final outcome (null until claim is Settled/Closed)
        BigDecimal settlementAmount,
        String outcomeMessage
) {}
