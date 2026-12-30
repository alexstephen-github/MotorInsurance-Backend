package com.allianz.claims.api.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ClaimPartiesRequest(
        @NotNull Boolean injuriesReported,
        @NotNull Boolean policeReportFiled,
        @Size(max = 50) String policeReportNumber,
        @Size(max = 100) String otherDriverName,
        @Size(max = 20) String otherVehicleReg,
        @Size(max = 100) String otherInsurer
) {}
