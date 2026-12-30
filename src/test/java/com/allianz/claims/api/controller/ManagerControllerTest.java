package com.allianz.claims.api.controller;

import com.allianz.claims.api.dto.request.AssignAdjusterRequest;
import com.allianz.claims.api.dto.response.*;
import com.allianz.claims.domain.enums.ClaimStatus;
import com.allianz.claims.exception.BusinessException;
import com.allianz.claims.exception.ConflictException;
import com.allianz.claims.service.ManagerService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(value = ManagerController.class,
        excludeAutoConfiguration = {SecurityAutoConfiguration.class, UserDetailsServiceAutoConfiguration.class})
class ManagerControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockBean private ManagerService managerService;
    @MockBean private com.allianz.claims.security.JwtUtil jwtUtil;
    @MockBean private com.allianz.claims.security.UserDetailsServiceImpl userDetailsService;

    @Test
    void testGetTriageQueue_Returns200WithContent() throws Exception {
        UUID claimId = UUID.randomUUID();
        TriageClaimResponse triage = new TriageClaimResponse(
                claimId, "CLM-2026-00001", "John Smith", "AB12 CDE",
                LocalDate.now().minusDays(1), "M6", OffsetDateTime.now(),
                "LOW", "Standard claim — no injuries, within processing window", 1, 0, false);

        PageResponse<TriageClaimResponse> page = new PageResponse<>(
                List.of(triage), new PageResponse.PageInfo(0, 20, 1, 1));

        when(managerService.getTriageQueue(any())).thenReturn(page);

        mockMvc.perform(get("/manager/claims/triage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content[0].claimNumber").value("CLM-2026-00001"))
                .andExpect(jsonPath("$.content[0].priorityIndicator").value("LOW"));
    }

    @Test
    void testGetTriageQueue_WithSortParam_Returns200() throws Exception {
        PageResponse<TriageClaimResponse> page = new PageResponse<>(
                List.of(), new PageResponse.PageInfo(0, 20, 0, 0));
        when(managerService.getTriageQueue(any())).thenReturn(page);

        mockMvc.perform(get("/manager/claims/triage")
                        .param("sort", "createdAt,desc"))
                .andExpect(status().isOk());
    }

    @Test
    void testAssignAdjuster_ValidRequest_Returns200() throws Exception {
        UUID claimId = UUID.randomUUID();
        UUID adjusterId = UUID.randomUUID();
        AssignAdjusterRequest request = new AssignAdjusterRequest(adjusterId);

        ClaimResponse response = new ClaimResponse(
                claimId, "CLM-2026-00001", UUID.randomUUID(), "ALZ-2026-00123",
                ClaimStatus.UNDER_REVIEW, LocalDate.now().minusDays(1), "M6",
                UUID.randomUUID(), adjusterId, OffsetDateTime.now(), OffsetDateTime.now());

        when(managerService.assignAdjuster(any(), any(), any())).thenReturn(response);

        mockMvc.perform(post("/manager/claims/{id}/assign", claimId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_REVIEW"));
    }

    @Test
    void testListAdjusters_Returns200WithContent() throws Exception {
        UUID adjId = UUID.randomUUID();
        AdjusterResponse adj = new AdjusterResponse(adjId, "Alice Chen", "alice@test.com", 2L);
        PageResponse<AdjusterResponse> page = new PageResponse<>(
                List.of(adj), new PageResponse.PageInfo(0, 20, 1, 1));

        when(managerService.listAdjusters(any())).thenReturn(page);

        mockMvc.perform(get("/manager/adjusters"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].displayName").value("Alice Chen"))
                .andExpect(jsonPath("$.content[0].activeClaimCount").value(2));
    }

    @Test
    void testAssignAdjuster_ConflictException_Returns409() throws Exception {
        UUID claimId = UUID.randomUUID();
        AssignAdjusterRequest request = new AssignAdjusterRequest(UUID.randomUUID());
        when(managerService.assignAdjuster(any(), any(), any()))
                .thenThrow(new ConflictException("Claim is not in NEW_SUBMITTED status"));

        mockMvc.perform(post("/manager/claims/{id}/assign", claimId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict());
    }

    @Test
    void testAssignAdjuster_BusinessException_Returns400() throws Exception {
        UUID claimId = UUID.randomUUID();
        AssignAdjusterRequest request = new AssignAdjusterRequest(UUID.randomUUID());
        when(managerService.assignAdjuster(any(), any(), any()))
                .thenThrow(new BusinessException("User is not a Claims Adjuster"));

        mockMvc.perform(post("/manager/claims/{id}/assign", claimId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testGetTriageQueue_UnhandledException_Returns500() throws Exception {
        when(managerService.getTriageQueue(any()))
                .thenThrow(new RuntimeException("Unexpected database error"));

        mockMvc.perform(get("/manager/claims/triage"))
                .andExpect(status().isInternalServerError());
    }
}
