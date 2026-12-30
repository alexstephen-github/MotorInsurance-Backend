package com.allianz.claims.repository;

import com.allianz.claims.domain.entity.Evidence;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface EvidenceRepository extends JpaRepository<Evidence, UUID> {

    List<Evidence> findByClaimId(UUID claimId);

    Optional<Evidence> findByIdAndClaimId(UUID id, UUID claimId);
}
