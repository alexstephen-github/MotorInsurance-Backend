package com.allianz.claims.api.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record PolicyValidationResponse(
        boolean valid,
        UUID policyId,
        String policyNumber,
        String vehicleRegistration,
        String policyholderName,
        String coverageType,
        BigDecimal coverageLimit,
        BigDecimal deductible,
        String status
) {}
