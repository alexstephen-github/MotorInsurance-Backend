package com.allianz.claims.api.controller;

import com.allianz.claims.api.dto.request.DamageAssessmentRequest;
import com.allianz.claims.api.dto.request.PaymentRequest;
import com.allianz.claims.api.dto.request.SettlementSubmitRequest;
import com.allianz.claims.api.dto.response.*;
import com.allianz.claims.domain.entity.User;
import com.allianz.claims.domain.enums.ClaimStatus;
import com.allianz.claims.service.AdjusterService;
import com.allianz.claims.service.ClaimService;
import com.allianz.claims.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class AdjusterController {

    private final AdjusterService adjusterService;
    private final ClaimService claimService;
    private final PaymentService paymentService;

    // ── US-05-001: My Assigned Claims ────────────────────────────────────────

    @GetMapping("/adjuster/claims")
    @PreAuthorize("hasRole('CLAIMS_ADJUSTER')")
    public ResponseEntity<PageResponse<ClaimSummaryResponse>> getMyAssignedClaims(
            @AuthenticationPrincipal User adjuster,
            @RequestParam(defaultValue = "0") int pageNumber,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) ClaimStatus status) {

        Sort sort = Sort.by("createdAt").descending();
        PageRequest pageable = PageRequest.of(pageNumber, Math.min(pageSize, 100), sort);
        return ResponseEntity.ok(claimService.listClaims(adjuster, status, pageable));
    }

    // ── US-05-002: Adjuster Workbench ────────────────────────────────────────

    @GetMapping("/adjuster/claims/{id}")
    @PreAuthorize("hasRole('CLAIMS_ADJUSTER')")
    public ResponseEntity<AdjusterWorkbenchResponse> getWorkbench(
            @AuthenticationPrincipal User adjuster,
            @PathVariable UUID id) {

        return ResponseEntity.ok(adjusterService.getWorkbench(adjuster, id));
    }

    // ── US-05-003: Save Damage Assessment ────────────────────────────────────

    @PutMapping("/adjuster/claims/{id}/assessment")
    @PreAuthorize("hasRole('CLAIMS_ADJUSTER')")
    public ResponseEntity<DamageAssessmentResponse> saveAssessment(
            @AuthenticationPrincipal User adjuster,
            @PathVariable UUID id,
            @Valid @RequestBody DamageAssessmentRequest request) {

        return ResponseEntity.ok(adjusterService.saveAssessment(adjuster, id, request));
    }

    // ── US-05-004: Mark as Assessed ──────────────────────────────────────────

    @PostMapping("/adjuster/claims/{id}/assessment/mark-assessed")
    @PreAuthorize("hasRole('CLAIMS_ADJUSTER')")
    public ResponseEntity<ClaimResponse> markAssessed(
            @AuthenticationPrincipal User adjuster,
            @PathVariable UUID id) {

        return ResponseEntity.ok(adjusterService.markAssessed(adjuster, id));
    }

    // ── US-05-005: Fraud Signals ─────────────────────────────────────────────

    @GetMapping("/adjuster/claims/{id}/fraud-signals")
    @PreAuthorize("hasRole('CLAIMS_ADJUSTER')")
    public ResponseEntity<FraudSignalsResponse> getFraudSignals(
            @AuthenticationPrincipal User adjuster,
            @PathVariable UUID id) {

        return ResponseEntity.ok(adjusterService.getFraudSignals(adjuster, id));
    }

    // ── US-05-006: Escalate Claim ─────────────────────────────────────────────

    @PostMapping("/adjuster/claims/{id}/escalate")
    @PreAuthorize("hasRole('CLAIMS_ADJUSTER')")
    public ResponseEntity<ClaimResponse> escalateClaim(
            @AuthenticationPrincipal User adjuster,
            @PathVariable UUID id) {

        return ResponseEntity.ok(adjusterService.escalateClaim(adjuster, id));
    }

    // ── US-06-001: Calculate Settlement ──────────────────────────────────────

    @GetMapping("/adjuster/claims/{id}/settlement/calculate")
    @PreAuthorize("hasRole('CLAIMS_ADJUSTER')")
    public ResponseEntity<SettlementCalculationResponse> calculateSettlement(
            @AuthenticationPrincipal User adjuster,
            @PathVariable UUID id) {

        return ResponseEntity.ok(adjusterService.calculateSettlement(adjuster, id));
    }

    // ── US-06-002: Submit Settlement ──────────────────────────────────────────

    @PostMapping("/adjuster/claims/{id}/settlement")
    @PreAuthorize("hasRole('CLAIMS_ADJUSTER')")
    public ResponseEntity<SettlementResponse> submitSettlement(
            @AuthenticationPrincipal User adjuster,
            @PathVariable UUID id,
            @RequestBody(required = false) SettlementSubmitRequest request) {

        SettlementSubmitRequest req = request != null ? request : new SettlementSubmitRequest(null, null);
        return ResponseEntity.ok(adjusterService.submitSettlement(adjuster, id, req));
    }

    // ── US-07-001: Process Payment ────────────────────────────────────────────

    @PostMapping("/adjuster/claims/{id}/payment")
    @PreAuthorize("hasRole('CLAIMS_ADJUSTER')")
    public ResponseEntity<PaymentResponse> processPayment(
            @AuthenticationPrincipal User adjuster,
            @PathVariable UUID id,
            @Valid @RequestBody PaymentRequest request) {

        return ResponseEntity.ok(paymentService.processPayment(adjuster, id, request));
    }
}
