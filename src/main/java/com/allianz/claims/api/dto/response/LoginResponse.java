package com.allianz.claims.api.dto.response;

import java.util.UUID;

public record LoginResponse(
        String token,
        String role,
        UUID userId,
        String displayName
) {}
