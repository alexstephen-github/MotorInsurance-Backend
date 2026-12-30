package com.allianz.claims.service;

import com.allianz.claims.api.dto.response.PolicyValidationResponse;
import com.allianz.claims.domain.entity.Policy;
import com.allianz.claims.domain.enums.PolicyStatus;
import com.allianz.claims.repository.PolicyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class PolicyService {

    private final PolicyRepository policyRepository;

    @Transactional(readOnly = true)
    public PolicyValidationResponse validatePolicy(String policyNumber, String vehicleRegistration) {
        Optional<Policy> policyOpt = policyRepository
                .findByPolicyNumberAndVehicleRegistrationIgnoreCaseAndStatus(
                        policyNumber, vehicleRegistration, PolicyStatus.ACTIVE);

        if (policyOpt.isEmpty()) {
            Optional<Policy> byNumber = policyRepository.findByPolicyNumber(policyNumber);
            if (byNumber.isPresent() && byNumber.get().getStatus() == PolicyStatus.INACTIVE) {
                log.debug("Policy {} is inactive", policyNumber);
            } else {
                log.debug("Policy {} not found or vehicle mismatch", policyNumber);
            }
            return new PolicyValidationResponse(false, null, null, null, null, null, null, null, null);
        }

        Policy policy = policyOpt.get();
        return new PolicyValidationResponse(
                true,
                policy.getId(),
                policy.getPolicyNumber(),
                policy.getVehicleRegistration(),
                policy.getPolicyholderName(),
                policy.getCoverageType(),
                policy.getCoverageLimit(),
                policy.getDeductible(),
                policy.getStatus().name()
        );
    }
}
