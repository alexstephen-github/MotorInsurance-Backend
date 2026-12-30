package com.allianz.claims.api.controller;

import com.allianz.claims.api.dto.response.EvidenceResponse;
import com.allianz.claims.service.EvidenceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(value = EvidenceController.class,
        excludeAutoConfiguration = {SecurityAutoConfiguration.class, UserDetailsServiceAutoConfiguration.class})
class EvidenceControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private EvidenceService evidenceService;
    @MockBean private com.allianz.claims.security.JwtUtil jwtUtil;
    @MockBean private com.allianz.claims.security.UserDetailsServiceImpl userDetailsService;

    private final UUID claimId = UUID.randomUUID();
    private final UUID evidenceId = UUID.randomUUID();

    @Test
    void testListEvidence_Returns200WithItems() throws Exception {
        EvidenceResponse item = new EvidenceResponse(
                evidenceId, claimId, "photo.jpg", "image/jpeg", 1024L,
                "/claims/" + claimId + "/evidence/" + evidenceId + "/download",
                OffsetDateTime.now());

        when(evidenceService.listEvidence(claimId)).thenReturn(List.of(item));

        mockMvc.perform(get("/claims/{claimId}/evidence", claimId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.items[0].fileName").value("photo.jpg"))
                .andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void testListEvidence_Empty_Returns200() throws Exception {
        when(evidenceService.listEvidence(claimId)).thenReturn(List.of());

        mockMvc.perform(get("/claims/{claimId}/evidence", claimId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void testUploadEvidence_ValidFile_Returns201() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "photo.jpg", "image/jpeg", "jpeg-data".getBytes());

        EvidenceResponse response = new EvidenceResponse(
                evidenceId, claimId, "photo.jpg", "image/jpeg", 9L,
                "/claims/" + claimId + "/evidence/" + evidenceId + "/download",
                OffsetDateTime.now());

        when(evidenceService.uploadEvidence(any(), any(), any())).thenReturn(response);

        mockMvc.perform(multipart("/claims/{claimId}/evidence", claimId).file(file))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("photo.jpg"));
    }
}
