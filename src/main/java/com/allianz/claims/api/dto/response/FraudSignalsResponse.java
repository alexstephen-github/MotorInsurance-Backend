package com.allianz.claims.api.dto.response;

import java.util.List;
import java.util.UUID;

public record FraudSignalsResponse(
        UUID claimId,
        int triggeredCount,
        List<FraudSignalResponse> signals
) {}
