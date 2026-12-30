package com.allianz.claims.api.dto.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AssignAdjusterRequest(
        @NotNull UUID adjusterId
) {}
