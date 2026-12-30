package com.allianz.claims.repository;

import com.allianz.claims.domain.entity.Settlement;
import com.allianz.claims.domain.enums.SettlementApprovalStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface SettlementRepository extends JpaRepository<Settlement, UUID> {

    Optional<Settlement> findTopByClaimIdOrderBySubmittedAtDesc(UUID claimId);

    Page<Settlement> findByApprovalStatus(SettlementApprovalStatus status, Pageable pageable);
}
