package com.allianz.claims.api.controller;

import com.allianz.claims.api.dto.request.AssignAdjusterRequest;
import com.allianz.claims.api.dto.request.SettlementRejectRequest;
import com.allianz.claims.api.dto.response.*;
import com.allianz.claims.domain.entity.User;
import com.allianz.claims.service.ManagerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class ManagerController {

    private final ManagerService managerService;

    @GetMapping("/manager/claims/triage")
    @PreAuthorize("hasRole('CLAIMS_MANAGER')")
    public ResponseEntity<PageResponse<TriageClaimResponse>> getTriageQueue(
            @RequestParam(defaultValue = "0") int pageNumber,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) String sort) {

        Sort pageSort = parseSort(sort, "createdAt", "asc");
        PageRequest pageRequest = PageRequest.of(pageNumber, Math.min(pageSize, 100), pageSort);
        return ResponseEntity.ok(managerService.getTriageQueue(pageRequest));
    }

    @PostMapping("/manager/claims/{id}/assign")
    @PreAuthorize("hasRole('CLAIMS_MANAGER')")
    public ResponseEntity<ClaimResponse> assignAdjuster(
            @PathVariable UUID id,
            @Valid @RequestBody AssignAdjusterRequest request,
            @AuthenticationPrincipal User manager) {

        return ResponseEntity.ok(managerService.assignAdjuster(id, request.adjusterId(), manager));
    }

    @GetMapping("/manager/adjusters")
    @PreAuthorize("hasRole('CLAIMS_MANAGER')")
    public ResponseEntity<PageResponse<AdjusterResponse>> listAdjusters(
            @RequestParam(defaultValue = "0") int pageNumber,
            @RequestParam(defaultValue = "20") int pageSize) {

        PageRequest pageRequest = PageRequest.of(pageNumber, Math.min(pageSize, 100));
        return ResponseEntity.ok(managerService.listAdjusters(pageRequest));
    }

    // ── US-06-003: Approval Queue ─────────────────────────────────────────────

    @GetMapping("/manager/claims/approval-queue")
    @PreAuthorize("hasRole('CLAIMS_MANAGER')")
    public ResponseEntity<PageResponse<ApprovalQueueItemResponse>> getApprovalQueue(
            @RequestParam(defaultValue = "0") int pageNumber,
            @RequestParam(defaultValue = "20") int pageSize) {

        PageRequest pageRequest = PageRequest.of(pageNumber, Math.min(pageSize, 100));
        return ResponseEntity.ok(managerService.getApprovalQueue(pageRequest));
    }

    // ── US-06-004: Approve / Reject Settlement ────────────────────────────────

    @PostMapping("/manager/claims/{id}/settlement/approve")
    @PreAuthorize("hasRole('CLAIMS_MANAGER')")
    public ResponseEntity<SettlementResponse> approveSettlement(
            @PathVariable UUID id,
            @AuthenticationPrincipal User manager) {

        return ResponseEntity.ok(managerService.approveSettlement(id, manager));
    }

    @PostMapping("/manager/claims/{id}/settlement/reject")
    @PreAuthorize("hasRole('CLAIMS_MANAGER')")
    public ResponseEntity<SettlementResponse> rejectSettlement(
            @PathVariable UUID id,
            @Valid @RequestBody SettlementRejectRequest request,
            @AuthenticationPrincipal User manager) {

        return ResponseEntity.ok(managerService.rejectSettlement(id, request.rejectionReason(), manager));
    }

    // ── OQ-06: Return Escalated Claim to Adjuster ─────────────────────────────

    @PostMapping("/manager/claims/{id}/return-to-adjuster")
    @PreAuthorize("hasRole('CLAIMS_MANAGER')")
    public ResponseEntity<ClaimResponse> returnToAdjuster(
            @PathVariable UUID id,
            @AuthenticationPrincipal User manager) {

        return ResponseEntity.ok(managerService.returnToAdjuster(id, manager));
    }

    // ── US-08-001: KPI Cards ──────────────────────────────────────────────────

    @GetMapping("/manager/reports/kpis")
    @PreAuthorize("hasRole('CLAIMS_MANAGER')")
    public ResponseEntity<KPIResponse> getKpis() {
        return ResponseEntity.ok(managerService.getKpis());
    }

    // ── US-08-002: Claims by Status Chart ────────────────────────────────────

    @GetMapping("/manager/reports/claims-by-status")
    @PreAuthorize("hasRole('CLAIMS_MANAGER')")
    public ResponseEntity<ClaimsByStatusResponse> getClaimsByStatus() {
        return ResponseEntity.ok(managerService.getClaimsByStatus());
    }

    // ── US-08-003: Claims Submitted Over Time Chart ───────────────────────────

    @GetMapping("/manager/reports/claims-over-time")
    @PreAuthorize("hasRole('CLAIMS_MANAGER')")
    public ResponseEntity<ClaimsOverTimeResponse> getClaimsOverTime() {
        return ResponseEntity.ok(managerService.getClaimsOverTime());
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
