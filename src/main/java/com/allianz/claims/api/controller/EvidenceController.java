package com.allianz.claims.api.controller;

import com.allianz.claims.api.dto.response.EvidenceResponse;
import com.allianz.claims.domain.entity.User;
import com.allianz.claims.service.EvidenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/claims/{claimId}/evidence")
@RequiredArgsConstructor
public class EvidenceController {

    private final EvidenceService evidenceService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('POLICYHOLDER','CLAIMS_ADJUSTER','CLAIMS_HANDLER')")
    public ResponseEntity<EvidenceResponse> uploadEvidence(
            @PathVariable UUID claimId,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal User currentUser) {

        EvidenceResponse response = evidenceService.uploadEvidence(claimId, file, currentUser);
        return ResponseEntity.status(201).body(response);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('POLICYHOLDER','CLAIMS_ADJUSTER','CLAIMS_MANAGER','CLAIMS_HANDLER')")
    public ResponseEntity<Map<String, Object>> listEvidence(@PathVariable UUID claimId) {
        List<EvidenceResponse> items = evidenceService.listEvidence(claimId);
        return ResponseEntity.ok(Map.of("items", items, "total", items.size()));
    }

    @GetMapping("/{evidenceId}/download")
    @PreAuthorize("hasAnyRole('POLICYHOLDER','CLAIMS_ADJUSTER','CLAIMS_MANAGER','CLAIMS_HANDLER')")
    public ResponseEntity<Resource> downloadEvidence(
            @PathVariable UUID claimId,
            @PathVariable UUID evidenceId) {

        Resource resource = evidenceService.downloadEvidence(claimId, evidenceId);
        String fileName = evidenceService.getFileName(claimId, evidenceId);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .body(resource);
    }
}
