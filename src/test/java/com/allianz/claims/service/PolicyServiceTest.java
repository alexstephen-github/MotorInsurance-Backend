package com.allianz.claims.service;

import com.allianz.claims.api.dto.response.PolicyValidationResponse;
import com.allianz.claims.domain.entity.Policy;
import com.allianz.claims.domain.enums.PolicyStatus;
import com.allianz.claims.repository.PolicyRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PolicyServiceTest {

    @Mock
    private PolicyRepository policyRepository;

    @InjectMocks
    private PolicyService policyService;

    private Policy activePolicy() {
        return Policy.builder()
                .id(UUID.randomUUID())
                .policyNumber("ALZ-2026-00123")
                .vehicleRegistration("AB12 CDE")
                .policyholderName("John Smith")
                .coverageType("Comprehensive")
                .coverageLimit(new BigDecimal("50000.00"))
                .deductible(new BigDecimal("500.00"))
                .status(PolicyStatus.ACTIVE)
                .build();
    }

    @Test
    void testValidatePolicy_ValidActivePolicy_ReturnsValid() {
        Policy policy = activePolicy();
        when(policyRepository.findByPolicyNumberAndVehicleRegistrationIgnoreCaseAndStatus(
                "ALZ-2026-00123", "AB12 CDE", PolicyStatus.ACTIVE))
                .thenReturn(Optional.of(policy));

        PolicyValidationResponse result = policyService.validatePolicy("ALZ-2026-00123", "AB12 CDE");

        assertThat(result.valid()).isTrue();
        assertThat(result.policyholderName()).isEqualTo("John Smith");
        assertThat(result.coverageType()).isEqualTo("Comprehensive");
        assertThat(result.coverageLimit()).isEqualByComparingTo("50000.00");
        assertThat(result.status()).isEqualTo("ACTIVE");
    }

    // AL-91 / RC-1 regression: response must carry policyNumber and vehicleRegistration
    @Test
    void testValidatePolicy_ValidPolicy_ResponseIncludesPolicyNumberAndVehicleRegistration() {
        Policy policy = activePolicy();
        when(policyRepository.findByPolicyNumberAndVehicleRegistrationIgnoreCaseAndStatus(
                "ALZ-2026-00123", "AB12 CDE", PolicyStatus.ACTIVE))
                .thenReturn(Optional.of(policy));

        PolicyValidationResponse result = policyService.validatePolicy("ALZ-2026-00123", "AB12 CDE");

        assertThat(result.policyNumber()).isEqualTo("ALZ-2026-00123");
        assertThat(result.vehicleRegistration()).isEqualTo("AB12 CDE");
    }

    @Test
    void testValidatePolicy_InvalidPolicy_PolicyNumberAndVehicleRegistrationAreNull() {
        when(policyRepository.findByPolicyNumberAndVehicleRegistrationIgnoreCaseAndStatus(
                "UNKNOWN", "AB12 CDE", PolicyStatus.ACTIVE))
                .thenReturn(Optional.empty());
        when(policyRepository.findByPolicyNumber("UNKNOWN")).thenReturn(Optional.empty());

        PolicyValidationResponse result = policyService.validatePolicy("UNKNOWN", "AB12 CDE");

        assertThat(result.valid()).isFalse();
        assertThat(result.policyNumber()).isNull();
        assertThat(result.vehicleRegistration()).isNull();
    }

    @Test
    void testValidatePolicy_UnknownPolicy_ReturnsInvalid() {
        when(policyRepository.findByPolicyNumberAndVehicleRegistrationIgnoreCaseAndStatus(
                "UNKNOWN", "AB12 CDE", PolicyStatus.ACTIVE))
                .thenReturn(Optional.empty());
        when(policyRepository.findByPolicyNumber("UNKNOWN")).thenReturn(Optional.empty());

        PolicyValidationResponse result = policyService.validatePolicy("UNKNOWN", "AB12 CDE");

        assertThat(result.valid()).isFalse();
        assertThat(result.policyId()).isNull();
    }

    @Test
    void testValidatePolicy_VehicleMismatch_ReturnsInvalid() {
        when(policyRepository.findByPolicyNumberAndVehicleRegistrationIgnoreCaseAndStatus(
                "ALZ-2026-00123", "WRONG-REG", PolicyStatus.ACTIVE))
                .thenReturn(Optional.empty());
        when(policyRepository.findByPolicyNumber("ALZ-2026-00123")).thenReturn(Optional.empty());

        PolicyValidationResponse result = policyService.validatePolicy("ALZ-2026-00123", "WRONG-REG");

        assertThat(result.valid()).isFalse();
    }

    @Test
    void testValidatePolicy_InactivePolicy_ReturnsInvalid() {
        Policy inactivePolicy = activePolicy();
        inactivePolicy.setStatus(PolicyStatus.INACTIVE);

        when(policyRepository.findByPolicyNumberAndVehicleRegistrationIgnoreCaseAndStatus(
                "ALZ-2026-00123", "AB12 CDE", PolicyStatus.ACTIVE))
                .thenReturn(Optional.empty());
        when(policyRepository.findByPolicyNumber("ALZ-2026-00123"))
                .thenReturn(Optional.of(inactivePolicy));

        PolicyValidationResponse result = policyService.validatePolicy("ALZ-2026-00123", "AB12 CDE");

        assertThat(result.valid()).isFalse();
    }
}
