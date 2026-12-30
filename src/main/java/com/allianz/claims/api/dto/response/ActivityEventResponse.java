package com.allianz.claims.api.dto.response;

import com.allianz.claims.domain.enums.ActivityEventType;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ActivityEventResponse(
        UUID eventId,
        UUID claimId,
        ActivityEventType eventType,
        UUID actorUserId,
        String actorDisplayName,
        OffsetDateTime timestamp,
        String details
) {}
