package com.allianz.claims.api.controller;

import com.allianz.claims.api.dto.response.ClaimDetailResponse;
import com.allianz.claims.api.dto.response.ClaimSummaryResponse;
import com.allianz.claims.api.dto.response.PageResponse;
import com.allianz.claims.domain.entity.User;
import com.allianz.claims.domain.enums.ClaimStatus;
import com.allianz.claims.domain.enums.UserRole;
import com.allianz.claims.exception.ResourceNotFoundException;
import com.allianz.claims.service.ActivityService;
import com.allianz.claims.service.ClaimService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(value = ClaimController.class, excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
class ClaimControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ClaimService claimService;

    @MockBean
    private ActivityService activityService;

    @MockBean
    private com.allianz.claims.security.JwtUtil jwtUtil;

    @MockBean
    private com.allianz.claims.security.UserDetailsServiceImpl userDetailsService;

    @Test
    @WithMockUser(roles = "POLICYHOLDER")
    void testListClaims_ReturnsPagedResponse() throws Exception {
        ClaimSummaryResponse summary = new ClaimSummaryResponse(
                UUID.randomUUID(), "CLM-2026-00001", "ALZ-2026-00123",
                "John Smith", "AB12 CDE",
                ClaimStatus.NEW_SUBMITTED, LocalDate.now(), "M6 Motorway", OffsetDateTime.now());

        PageResponse<ClaimSummaryResponse> page = new PageResponse<>(
                List.of(summary), new PageResponse.PageInfo(0, 20, 1, 1));

        when(claimService.listClaims(any(), any(), any())).thenReturn(page);

        mockMvc.perform(get("/claims"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content[0].claimNumber").value("CLM-2026-00001"));
    }

    @Test
    @WithMockUser(roles = "POLICYHOLDER")
    void testGetClaimById_NotFound_Returns404() throws Exception {
        UUID claimId = UUID.randomUUID();
        when(claimService.getClaimDetail(any(), any()))
                .thenThrow(new ResourceNotFoundException("Claim not found: " + claimId));

        mockMvc.perform(get("/claims/{id}", claimId))
                .andExpect(status().isNotFound());
    }

    @Test
    void testListClaims_Unauthenticated_Returns401() throws Exception {
        mockMvc.perform(get("/claims"))
                .andExpect(status().isUnauthorized());
    }

    // ── Malformed input → 400 (OpenAPI #/components/responses/BadRequest), not 500 ──────────

    @Test
    @WithMockUser(roles = "POLICYHOLDER")
    void testGetClaimById_MalformedId_Returns400ProblemDetail() throws Exception {
        mockMvc.perform(get("/claims/{id}", "undefined"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Validation Error"))
                .andExpect(jsonPath("$.type").value("https://api.allianz.com/problems/validation-error"))
                .andExpect(jsonPath("$.detail").value("Invalid value for 'id'"))
                .andExpect(jsonPath("$.errors[0].field").value("id"))
                .andExpect(jsonPath("$.errors[0].message").value("must be a valid UUID"))
                .andExpect(jsonPath("$.errors[0].rejectedValue").value("undefined"));
    }

    @Test
    @WithMockUser(roles = "POLICYHOLDER")
    void testGetClaimById_MalformedId_NeverReachesService() throws Exception {
        mockMvc.perform(get("/claims/{id}", "not-a-uuid")).andExpect(status().isBadRequest());
        org.mockito.Mockito.verifyNoInteractions(claimService);
    }

    @Test
    @WithMockUser(roles = "POLICYHOLDER")
    void testGetClaimById_VeryLongMalformedId_RejectedValueIsTruncated() throws Exception {
        String longId = "x".repeat(500);
        mockMvc.perform(get("/claims/{id}", longId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].rejectedValue").value("x".repeat(100) + "…"));
    }

    @Test
    @WithMockUser(roles = "POLICYHOLDER")
    void testListClaims_UnknownStatusFilter_Returns400() throws Exception {
        mockMvc.perform(get("/claims").param("status", "NOT_A_STATUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("status"));
    }

    @Test
    @WithMockUser(roles = "POLICYHOLDER")
    void testSubmitClaim_UnparseableJson_Returns400NotLeakingParserDetails() throws Exception {
        mockMvc.perform(post("/claims")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ this is not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Malformed request body"))
                .andExpect(jsonPath("$.title").value("Validation Error"));
    }

    @Test
    @WithMockUser(roles = "POLICYHOLDER")
    void testSubmitClaim_UnparseableDate_Returns400() throws Exception {
        mockMvc.perform(post("/claims")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"policyId\":\"" + UUID.randomUUID() + "\",\"incidentDate\":\"not-a-date\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Malformed request body"));
    }

    @Test
    @WithMockUser(roles = "POLICYHOLDER")
    void testGetClaimById_WellFormedId_StillRoutesToService() throws Exception {
        UUID claimId = UUID.randomUUID();
        when(claimService.getClaimDetail(any(), any())).thenReturn(new ClaimDetailResponse(
                claimId, "CLM-2026-00001", UUID.randomUUID(), "POL-123456",
                "John Smith", "AB12 CDE", "Comprehensive",
                ClaimStatus.NEW_SUBMITTED, LocalDate.now(), java.time.LocalTime.of(10, 30), "Main St", "Rear-ended",
                null, null, null, 0, OffsetDateTime.now(), OffsetDateTime.now(), null, null));

        mockMvc.perform(get("/claims/{id}", claimId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.claimId").value(claimId.toString()))
                .andExpect(jsonPath("$.policyholderName").value("John Smith"))
                .andExpect(jsonPath("$.vehicleRegistration").value("AB12 CDE"))
                .andExpect(jsonPath("$.coverageType").value("Comprehensive"));
    }
}
