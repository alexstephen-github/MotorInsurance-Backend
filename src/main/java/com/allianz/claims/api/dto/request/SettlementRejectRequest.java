package com.allianz.claims.api.dto.request;

import jakarta.validation.constraints.NotBlank;

public record SettlementRejectRequest(
        @NotBlank(message = "Rejection reason is required")
        String rejectionReason
) {}
