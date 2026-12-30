package com.allianz.claims.api.dto.response;

import com.allianz.claims.domain.enums.ClaimStatus;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record AdjusterWorkbenchResponse(
        UUID claimId,
        String claimNumber,
        String policyNumber,
        String policyholderName,
        String vehicleRegistration,
        String coverageType,
        ClaimStatus status,

        // Section 1: Incident and Parties
        LocalDate incidentDate,
        LocalTime incidentTime,
        String incidentLocation,
        String incidentDescription,
        String weatherConditions,
        String roadConditions,
        ClaimPartiesResponse parties,

        // Section 2: Evidence
        List<EvidenceResponse> evidence,

        // Section 3: Damage Assessment
        DamageAssessmentResponse damageAssessment,

        // Section 4: Fraud Signals
        FraudSignalsResponse fraudSignals,

        // Section 5: Latest settlement (for rejected state visibility)
        SettlementResponse latestSettlement,

        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {}
