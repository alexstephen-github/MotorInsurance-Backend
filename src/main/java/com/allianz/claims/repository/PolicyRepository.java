package com.allianz.claims.repository;

import com.allianz.claims.domain.entity.Policy;
import com.allianz.claims.domain.enums.PolicyStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface PolicyRepository extends JpaRepository<Policy, UUID> {

    Optional<Policy> findByPolicyNumberAndVehicleRegistrationIgnoreCaseAndStatus(
            String policyNumber, String vehicleRegistration, PolicyStatus status);

    Optional<Policy> findByPolicyNumber(String policyNumber);
}
