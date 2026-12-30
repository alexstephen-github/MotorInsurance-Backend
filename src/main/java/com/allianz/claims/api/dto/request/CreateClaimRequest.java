package com.allianz.claims.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

public record CreateClaimRequest(
        @NotNull UUID policyId,
        @NotNull LocalDate incidentDate,
        @NotBlank String incidentTime,
        @NotBlank @Size(max = 255) String incidentLocation,
        @NotBlank @Size(max = 5000) String incidentDescription,
        @Size(max = 100) String weatherConditions,
        @Size(max = 100) String roadConditions,
        @NotNull @Valid ClaimPartiesRequest parties,
        UUID policyholderUserId
) {}
