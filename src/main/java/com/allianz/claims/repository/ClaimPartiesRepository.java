package com.allianz.claims.repository;

import com.allianz.claims.domain.entity.ClaimParties;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface ClaimPartiesRepository extends JpaRepository<ClaimParties, UUID> {

    Optional<ClaimParties> findByClaimId(UUID claimId);
}
