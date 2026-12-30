package com.allianz.claims.api.controller;

import com.allianz.claims.api.dto.response.PolicyValidationResponse;
import com.allianz.claims.service.PolicyService;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/policies")
@RequiredArgsConstructor
public class PolicyController {

    private final PolicyService policyService;

    @GetMapping("/validate")
    @PreAuthorize("hasAnyRole('POLICYHOLDER','CLAIMS_HANDLER','CLAIMS_ADJUSTER','CLAIMS_MANAGER')")
    public ResponseEntity<PolicyValidationResponse> validatePolicy(
            @RequestParam @NotBlank String policyNumber,
            @RequestParam @NotBlank String vehicleRegistration) {

        PolicyValidationResponse result = policyService.validatePolicy(policyNumber, vehicleRegistration);
        if (!result.valid()) {
            return ResponseEntity.ok(result);
        }
        return ResponseEntity.ok(result);
    }
}
