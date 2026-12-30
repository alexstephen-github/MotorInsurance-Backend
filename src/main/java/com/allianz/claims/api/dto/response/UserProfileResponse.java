package com.allianz.claims.api.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record UserProfileResponse(
        UUID userId,
        String email,
        String displayName,
        String role,
        OffsetDateTime createdAt
) {}
