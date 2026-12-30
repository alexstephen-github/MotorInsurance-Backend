package com.allianz.claims.api.controller;

import com.allianz.claims.api.dto.response.*;
import com.allianz.claims.domain.enums.*;
import com.allianz.claims.service.AdjusterService;
import com.allianz.claims.service.ClaimService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(value = AdjusterController.class,
        excludeAutoConfiguration = {SecurityAutoConfiguration.class, UserDetailsServiceAutoConfiguration.class})
class AdjusterControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @MockBean AdjusterService adjusterService;
    @MockBean ClaimService claimService;
    @MockBean com.allianz.claims.service.PaymentService paymentService;
    @MockBean com.allianz.claims.security.JwtUtil jwtUtil;
    @MockBean com.allianz.claims.security.UserDetailsServiceImpl userDetailsService;

    @Test
    void testGetMyAssignedClaims_ReturnsPage() throws Exception {
        PageResponse<ClaimSummaryResponse> page = new PageResponse<>(
                Collections.emptyList(),
                new PageResponse.PageInfo(0, 20, 0L, 0));
        when(claimService.listClaims(any(), any(), any())).thenReturn(page);

        mockMvc.perform(get("/adjuster/claims"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    void testGetWorkbench_ReturnsWorkbench() throws Exception {
        UUID claimId = UUID.randomUUID();
        AdjusterWorkbenchResponse workbench = new AdjusterWorkbenchResponse(
                claimId, "CLM-2026-00001", "ALZ-2026-00123", "John Smith",
                "AB12 CDE", "Comprehensive", ClaimStatus.UNDER_REVIEW,
                LocalDate.now().minusDays(2), LocalTime.of(10, 0), "M6", "Collision",
                null, null, null, Collections.emptyList(), null,
                new FraudSignalsResponse(claimId, 0, Collections.emptyList()),
                null, OffsetDateTime.now(), OffsetDateTime.now());

        when(adjusterService.getWorkbench(any(), eq(claimId))).thenReturn(workbench);

        mockMvc.perform(get("/adjuster/claims/{id}", claimId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.claimId").value(claimId.toString()))
                .andExpect(jsonPath("$.claimNumber").value("CLM-2026-00001"));
    }

    @Test
    void testGetFraudSignals_NoSignals_ReturnsZeroCount() throws Exception {
        UUID claimId = UUID.randomUUID();
        FraudSignalsResponse response = new FraudSignalsResponse(claimId, 0, Collections.emptyList());
        when(adjusterService.getFraudSignals(any(), eq(claimId))).thenReturn(response);

        mockMvc.perform(get("/adjuster/claims/{id}/fraud-signals", claimId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.triggeredCount").value(0))
                .andExpect(jsonPath("$.signals").isEmpty());
    }

    @Test
    void testCalculateSettlement_ReturnsCalculation() throws Exception {
        UUID claimId = UUID.randomUUID();
        SettlementCalculationResponse calc = new SettlementCalculationResponse(
                claimId, BigDecimal.valueOf(10000), BigDecimal.valueOf(500),
                BigDecimal.valueOf(2000), 20, false, BigDecimal.valueOf(50000),
                BigDecimal.valueOf(7500));
        when(adjusterService.calculateSettlement(any(), eq(claimId))).thenReturn(calc);

        mockMvc.perform(get("/adjuster/claims/{id}/settlement/calculate", claimId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendedPayout").value(7500))
                .andExpect(jsonPath("$.coverageLimitCapApplied").value(false));
    }

    @Test
    void testMarkAssessed_ReturnsClaimResponse() throws Exception {
        UUID claimId = UUID.randomUUID();
        ClaimResponse response = new ClaimResponse(
                claimId, "CLM-2026-00001", UUID.randomUUID(), "ALZ-2026-00123",
                ClaimStatus.ASSESSED, LocalDate.now().minusDays(2), "M6",
                UUID.randomUUID(), UUID.randomUUID(), OffsetDateTime.now(), OffsetDateTime.now());
        when(adjusterService.markAssessed(any(), eq(claimId))).thenReturn(response);

        mockMvc.perform(post("/adjuster/claims/{id}/assessment/mark-assessed", claimId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSESSED"));
    }

    @Test
    void testEscalateClaim_ReturnsEscalatedClaim() throws Exception {
        UUID claimId = UUID.randomUUID();
        ClaimResponse response = new ClaimResponse(
                claimId, "CLM-2026-00001", UUID.randomUUID(), "ALZ-2026-00123",
                ClaimStatus.ESCALATED, LocalDate.now().minusDays(2), "M6",
                UUID.randomUUID(), UUID.randomUUID(), OffsetDateTime.now(), OffsetDateTime.now());
        when(adjusterService.escalateClaim(any(), eq(claimId))).thenReturn(response);

        mockMvc.perform(post("/adjuster/claims/{id}/escalate", claimId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ESCALATED"));
    }

    @Test
    void testSubmitSettlement_NoOverride_ReturnsSettlement() throws Exception {
        UUID claimId = UUID.randomUUID();
        SettlementResponse response = new SettlementResponse(
                UUID.randomUUID(), claimId, BigDecimal.valueOf(7500), null, null,
                BigDecimal.valueOf(7500), SettlementApprovalStatus.AUTO_APPROVED,
                null, OffsetDateTime.now(), null);
        when(adjusterService.submitSettlement(any(), eq(claimId), any())).thenReturn(response);

        mockMvc.perform(post("/adjuster/claims/{id}/settlement", claimId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("AUTO_APPROVED"));
    }

    @Test
    void testGetFraudSignals_MultipleSignals_ReturnsAll() throws Exception {
        UUID claimId = UUID.randomUUID();
        List<FraudSignalResponse> signals = List.of(
                new FraudSignalResponse("RULE_1_MULTIPLE_CLAIMS", "Multiple claims for same vehicle", OffsetDateTime.now()),
                new FraudSignalResponse("RULE_3_DELAYED_REPORTING", "Delayed reporting — 15 days", OffsetDateTime.now())
        );
        FraudSignalsResponse response = new FraudSignalsResponse(claimId, 2, signals);
        when(adjusterService.getFraudSignals(any(), eq(claimId))).thenReturn(response);

        mockMvc.perform(get("/adjuster/claims/{id}/fraud-signals", claimId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.triggeredCount").value(2))
                .andExpect(jsonPath("$.signals").isArray())
                .andExpect(jsonPath("$.signals[0].ruleCode").value("RULE_1_MULTIPLE_CLAIMS"));
    }
}
