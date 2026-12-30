package com.allianz.claims.api.dto.response;

import java.util.UUID;

public record AdjusterResponse(
        UUID adjusterId,
        String displayName,
        String email,
        long activeClaimCount
) {}
