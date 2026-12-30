package com.allianz.claims.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.fraud.rules")
@Data
public class FraudRulesProperties {

    private int multipleClaimsWindowDays = 30;
    private int coverageLimitProximityPct = 90;
    private int delayedReportingThresholdDays = 10;
}
