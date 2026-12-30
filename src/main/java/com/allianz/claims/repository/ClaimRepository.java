package com.allianz.claims.repository;

import com.allianz.claims.domain.entity.Claim;
import com.allianz.claims.domain.enums.ClaimStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ClaimRepository extends JpaRepository<Claim, UUID> {

    Page<Claim> findByPolicyholderUserId(UUID policyholderUserId, Pageable pageable);

    Page<Claim> findByPolicyholderUserIdAndStatus(UUID policyholderUserId, ClaimStatus status, Pageable pageable);

    Page<Claim> findByStatus(ClaimStatus status, Pageable pageable);

    Page<Claim> findAll(Pageable pageable);

    Page<Claim> findByAssignedAdjusterId(UUID adjusterId, Pageable pageable);

    Page<Claim> findByAssignedAdjusterIdAndStatus(UUID adjusterId, ClaimStatus status, Pageable pageable);

    Optional<Claim> findByClaimNumber(String claimNumber);

    @Query("SELECT COALESCE(MAX(CAST(SUBSTRING(c.claimNumber, 10) AS int)), 0) FROM Claim c WHERE c.claimNumber LIKE 'CLM-%'")
    int findMaxClaimSequence();

    @Query("SELECT COUNT(c) FROM Claim c WHERE c.policy.vehicleRegistration = :vehicleReg AND c.status NOT IN ('REJECTED_BY_MANAGER','CLOSED') AND c.createdAt >= :since")
    long countRecentClaimsByVehicle(String vehicleReg, java.time.OffsetDateTime since);

    @Query("SELECT COUNT(c) FROM Claim c WHERE c.policy.vehicleRegistration = :vehicleReg AND c.id != :excludeClaimId AND c.status NOT IN ('REJECTED_BY_MANAGER','CLOSED') AND c.createdAt >= :since")
    long countOtherRecentClaimsByVehicle(String vehicleReg, UUID excludeClaimId, java.time.OffsetDateTime since);

    // ── US-08: Reporting queries ──────────────────────────────────────────────

    @Query(value = "SELECT AVG(EXTRACT(EPOCH FROM (c.closed_at - c.created_at)) / 86400.0) " +
            "FROM claim c WHERE c.status = 'CLOSED' AND c.closed_at IS NOT NULL", nativeQuery = true)
    Double findAverageCycleTimeDays();

    @Query(value = "SELECT c.status AS status, COUNT(*) AS cnt FROM claim c GROUP BY c.status", nativeQuery = true)
    List<Object[]> findClaimCountsByStatus();

    @Query(value = "SELECT TO_CHAR(DATE(c.created_at), 'YYYY-MM-DD') AS period, COUNT(*) AS cnt " +
            "FROM claim c GROUP BY DATE(c.created_at) ORDER BY DATE(c.created_at) ASC", nativeQuery = true)
    List<Object[]> findClaimsSubmittedByDay();
}
