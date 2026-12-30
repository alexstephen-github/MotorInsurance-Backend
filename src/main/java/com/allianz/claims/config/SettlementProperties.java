package com.allianz.claims.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@ConfigurationProperties(prefix = "app.settlement")
@Data
public class SettlementProperties {

    private BigDecimal approvalThreshold = new BigDecimal("5000");
}
