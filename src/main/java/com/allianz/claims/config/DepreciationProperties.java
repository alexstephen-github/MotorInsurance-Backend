package com.allianz.claims.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.depreciation")
@Data
public class DepreciationProperties {

    private int rate0to2 = 10;
    private int rate3to5 = 20;
    private int rate6to10 = 30;
    private int rate11plus = 40;

    public int getRateForAge(int vehicleAgeYears) {
        if (vehicleAgeYears <= 2) return rate0to2;
        if (vehicleAgeYears <= 5) return rate3to5;
        if (vehicleAgeYears <= 10) return rate6to10;
        return rate11plus;
    }
}
