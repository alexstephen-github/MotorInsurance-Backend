package com.allianz.claims.api.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record EvidenceResponse(
        UUID evidenceId,
        UUID claimId,
        String fileName,
        String fileType,
        long fileSize,
        String downloadUrl,
        OffsetDateTime uploadedAt
) {}
