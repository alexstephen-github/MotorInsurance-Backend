package com.allianz.claims.repository;

import com.allianz.claims.domain.entity.DamageAssessment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface DamageAssessmentRepository extends JpaRepository<DamageAssessment, UUID> {

    Optional<DamageAssessment> findByClaimId(UUID claimId);
}
