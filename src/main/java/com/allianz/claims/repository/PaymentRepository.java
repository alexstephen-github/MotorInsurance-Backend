package com.allianz.claims.repository;

import com.allianz.claims.domain.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByClaimId(UUID claimId);

    @Query(value = "SELECT AVG(p.payment_amount) FROM payment p " +
            "JOIN claim c ON p.claim_id = c.id " +
            "WHERE c.status IN ('SETTLED', 'CLOSED')", nativeQuery = true)
    BigDecimal findAveragePayoutForSettledOrClosedClaims();
}
