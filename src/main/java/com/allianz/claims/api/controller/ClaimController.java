package com.allianz.claims.api.controller;

import com.allianz.claims.api.dto.request.CreateClaimRequest;
import com.allianz.claims.api.dto.response.*;
import com.allianz.claims.domain.entity.User;
import com.allianz.claims.domain.enums.ClaimStatus;
import com.allianz.claims.service.ActivityService;
import com.allianz.claims.service.ClaimService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/claims")
@RequiredArgsConstructor
public class ClaimController {

    private final ClaimService claimService;
    private final ActivityService activityService;

    @GetMapping
    @PreAuthorize("hasAnyRole('POLICYHOLDER','CLAIMS_HANDLER','CLAIMS_ADJUSTER','CLAIMS_MANAGER')")
    public ResponseEntity<PageResponse<ClaimSummaryResponse>> listClaims(
            @AuthenticationPrincipal User currentUser,
            @RequestParam(defaultValue = "0") int pageNumber,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) ClaimStatus status) {

        Sort pageSort = parseSort(sort, "createdAt", "desc");
        PageRequest pageRequest = PageRequest.of(pageNumber, Math.min(pageSize, 100), pageSort);
        return ResponseEntity.ok(claimService.listClaims(currentUser, status, pageRequest));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('POLICYHOLDER','CLAIMS_HANDLER')")
    public ResponseEntity<ClaimResponse> submitClaim(
            @AuthenticationPrincipal User currentUser,
            @Valid @RequestBody CreateClaimRequest request) {

        ClaimResponse response = claimService.submitClaim(currentUser, request);
        URI location = URI.create("/api/v1/claims/" + response.claimId());
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('POLICYHOLDER','CLAIMS_HANDLER','CLAIMS_ADJUSTER','CLAIMS_MANAGER')")
    public ResponseEntity<ClaimDetailResponse> getClaimById(
            @AuthenticationPrincipal User currentUser,
            @PathVariable UUID id) {

        return ResponseEntity.ok(claimService.getClaimDetail(currentUser, id));
    }

    @GetMapping("/{id}/activity")
    @PreAuthorize("hasAnyRole('POLICYHOLDER','CLAIMS_HANDLER','CLAIMS_ADJUSTER','CLAIMS_MANAGER')")
    public ResponseEntity<PageResponse<ActivityEventResponse>> getActivityTimeline(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int pageNumber,
            @RequestParam(defaultValue = "20") int pageSize) {

        PageRequest pageRequest = PageRequest.of(pageNumber, Math.min(pageSize, 100));
        return ResponseEntity.ok(activityService.getTimeline(id, pageRequest));
    }

    private Sort parseSort(String sort, String defaultField, String defaultDir) {
        if (sort == null || sort.isBlank()) {
            return "asc".equalsIgnoreCase(defaultDir)
                    ? Sort.by(defaultField).ascending()
                    : Sort.by(defaultField).descending();
        }
        String[] parts = sort.split(",");
        String field = parts[0].trim();
        String dir = parts.length > 1 ? parts[1].trim() : "asc";
        return "desc".equalsIgnoreCase(dir)
                ? Sort.by(field).descending()
                : Sort.by(field).ascending();
    }
}
