package com.allianz.claims.api.dto.response;

import java.util.List;

public record PageResponse<T>(
        List<T> content,
        PageInfo page
) {
    public record PageInfo(
            int number,
            int size,
            long totalElements,
            int totalPages
    ) {}
}
