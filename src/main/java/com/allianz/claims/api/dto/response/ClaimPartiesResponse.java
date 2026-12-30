package com.allianz.claims.api.dto.response;

public record ClaimPartiesResponse(
        boolean injuriesReported,
        boolean policeReportFiled,
        String policeReportNumber,
        String otherDriverName,
        String otherVehicleReg,
        String otherInsurer
) {}
