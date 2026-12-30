package com.allianz.claims.api.dto.response;

import java.util.List;

public record ClaimsByStatusResponse(
        List<StatusCount> data
) {
    public record StatusCount(String status, String label, long count) {}
}
