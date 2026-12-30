package com.allianz.claims.api.dto.response;

import java.util.List;

public record ClaimsOverTimeResponse(
        String granularity,
        List<TimePeriodCount> data
) {
    public record TimePeriodCount(String period, long count) {}
}
