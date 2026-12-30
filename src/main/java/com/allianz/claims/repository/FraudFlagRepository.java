package com.allianz.claims.repository;

import com.allianz.claims.domain.entity.FraudFlag;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface FraudFlagRepository extends JpaRepository<FraudFlag, UUID> {

    List<FraudFlag> findByClaimId(UUID claimId);

    void deleteByClaimId(UUID claimId);

    @Query("SELECT COUNT(DISTINCT f.claim.id) FROM FraudFlag f")
    long countDistinctClaimsWithFlags();
}
