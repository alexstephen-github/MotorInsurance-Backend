package com.allianz.claims.api.dto.response;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record TriageClaimResponse(
        UUID claimId,
        String claimNumber,
        String policyholderName,
        String vehicleRegistration,
        LocalDate incidentDate,
        String incidentLocation,
        OffsetDateTime submittedAt,
        String priorityIndicator,
        String priorityReason,
        int daysOpen,
        int fraudFlagCount,
        boolean injuriesReported
) {}
