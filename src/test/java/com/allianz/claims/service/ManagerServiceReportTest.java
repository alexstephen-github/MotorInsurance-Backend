package com.allianz.claims.service;

import com.allianz.claims.api.dto.response.*;
import com.allianz.claims.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ManagerServiceReportTest {

    @Mock private ClaimRepository claimRepository;
    @Mock private UserRepository userRepository;
    @Mock private ActivityService activityService;
    @Mock private ClaimService claimService;
    @Mock private ClaimPartiesRepository claimPartiesRepository;
    @Mock private SettlementRepository settlementRepository;
    @Mock private AdjusterService adjusterService;
    @Mock private FraudFlagRepository fraudFlagRepository;
    @Mock private PaymentRepository paymentRepository;

    @InjectMocks private ManagerService managerService;

    // ── US-08-001: KPI Cards ──────────────────────────────────────────────────

    @Test
    void testGetKpis_WithData_ReturnsCorrectKpis() {
        when(claimRepository.findAverageCycleTimeDays()).thenReturn(14.5);
        when(paymentRepository.findAveragePayoutForSettledOrClosedClaims()).thenReturn(BigDecimal.valueOf(7500));
        when(claimRepository.count()).thenReturn(100L);
        when(fraudFlagRepository.countDistinctClaimsWithFlags()).thenReturn(15L);

        KPIResponse result = managerService.getKpis();

        assertThat(result.averageCycleTimeDays()).isEqualTo(14.5);
        assertThat(result.averagePayoutAmount()).isEqualByComparingTo(BigDecimal.valueOf(7500));
        assertThat(result.fraudFlagRatePct()).isEqualTo(15.0);
    }

    @Test
    void testGetKpis_NoClosedClaims_ReturnsCycleTimeZero() {
        when(claimRepository.findAverageCycleTimeDays()).thenReturn(null);
        when(paymentRepository.findAveragePayoutForSettledOrClosedClaims()).thenReturn(null);
        when(claimRepository.count()).thenReturn(0L);
        when(fraudFlagRepository.countDistinctClaimsWithFlags()).thenReturn(0L);

        KPIResponse result = managerService.getKpis();

        assertThat(result.averageCycleTimeDays()).isEqualTo(0.0);
        assertThat(result.averagePayoutAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(result.fraudFlagRatePct()).isEqualTo(0.0);
    }

    @Test
    void testGetKpis_FraudFlagRate_CalculatedCorrectly() {
        when(claimRepository.findAverageCycleTimeDays()).thenReturn(10.0);
        when(paymentRepository.findAveragePayoutForSettledOrClosedClaims()).thenReturn(BigDecimal.valueOf(5000));
        when(claimRepository.count()).thenReturn(200L);
        when(fraudFlagRepository.countDistinctClaimsWithFlags()).thenReturn(50L);

        KPIResponse result = managerService.getKpis();

        // 50/200 * 100 = 25.0%
        assertThat(result.fraudFlagRatePct()).isEqualTo(25.0);
    }

    // ── US-08-002: Claims by Status ───────────────────────────────────────────

    @Test
    void testGetClaimsByStatus_ReturnsAllNineStatuses() {
        // Return data for only 2 statuses from the DB
        Object[] row1 = new Object[]{"NEW_SUBMITTED", 10L};
        Object[] row2 = new Object[]{"CLOSED", 5L};
        when(claimRepository.findClaimCountsByStatus()).thenReturn(List.of(row1, row2));

        ClaimsByStatusResponse result = managerService.getClaimsByStatus();

        assertThat(result.data()).hasSize(9); // All 9 statuses always present
        assertThat(result.data().stream()
                .filter(d -> d.status().equals("NEW_SUBMITTED"))
                .findFirst().orElseThrow().count()).isEqualTo(10L);
        assertThat(result.data().stream()
                .filter(d -> d.status().equals("UNDER_REVIEW"))
                .findFirst().orElseThrow().count()).isEqualTo(0L);
    }

    @Test
    void testGetClaimsByStatus_NoClaims_AllStatusesShowZero() {
        when(claimRepository.findClaimCountsByStatus()).thenReturn(Collections.emptyList());

        ClaimsByStatusResponse result = managerService.getClaimsByStatus();

        assertThat(result.data()).hasSize(9);
        assertThat(result.data().stream().mapToLong(ClaimsByStatusResponse.StatusCount::count).sum()).isEqualTo(0L);
    }

    @Test
    void testGetClaimsByStatus_Labels_AreBusinessFriendly() {
        when(claimRepository.findClaimCountsByStatus()).thenReturn(Collections.emptyList());

        ClaimsByStatusResponse result = managerService.getClaimsByStatus();

        assertThat(result.data().stream()
                .filter(d -> d.status().equals("NEW_SUBMITTED"))
                .findFirst().orElseThrow().label()).isEqualTo("New - Submitted");
        assertThat(result.data().stream()
                .filter(d -> d.status().equals("PENDING_MANAGER_APPROVAL"))
                .findFirst().orElseThrow().label()).isEqualTo("Pending Manager Approval");
    }

    // ── US-08-003: Claims Over Time ───────────────────────────────────────────

    @Test
    void testGetClaimsOverTime_WithData_ReturnsDailyBuckets() {
        Object[] day1 = new Object[]{"2026-11-01", 5L};
        Object[] day2 = new Object[]{"2026-11-02", 3L};
        when(claimRepository.findClaimsSubmittedByDay()).thenReturn(List.of(day1, day2));

        ClaimsOverTimeResponse result = managerService.getClaimsOverTime();

        assertThat(result.granularity()).isEqualTo("day");
        assertThat(result.data()).hasSize(2);
        assertThat(result.data().get(0).period()).isEqualTo("2026-11-01");
        assertThat(result.data().get(0).count()).isEqualTo(5L);
    }

    @Test
    void testGetClaimsOverTime_NoData_ReturnsEmptyList() {
        when(claimRepository.findClaimsSubmittedByDay()).thenReturn(Collections.emptyList());

        ClaimsOverTimeResponse result = managerService.getClaimsOverTime();

        assertThat(result.data()).isEmpty();
        assertThat(result.granularity()).isEqualTo("day");
    }

    @Test
    void testGetClaimsOverTime_SingleDay_NorenderError() {
        Object[] day = new Object[]{"2026-11-06", 1L};
        when(claimRepository.findClaimsSubmittedByDay()).thenReturn(List.<Object[]>of(day));

        ClaimsOverTimeResponse result = managerService.getClaimsOverTime();

        assertThat(result.data()).hasSize(1);
        assertThat(result.data().get(0).count()).isEqualTo(1L);
    }
}
