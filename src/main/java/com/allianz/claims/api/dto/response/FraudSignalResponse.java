package com.allianz.claims.api.dto.response;

import java.time.OffsetDateTime;

public record FraudSignalResponse(
        String ruleCode,
        String ruleDescription,
        OffsetDateTime triggeredAt
) {}
