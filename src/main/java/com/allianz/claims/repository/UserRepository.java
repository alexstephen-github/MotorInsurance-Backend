package com.allianz.claims.repository;

import com.allianz.claims.domain.entity.User;
import com.allianz.claims.domain.enums.UserRole;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    Page<User> findByRole(UserRole role, Pageable pageable);

    @Query("SELECT COUNT(c) FROM Claim c WHERE c.assignedAdjuster.id = :adjusterId AND c.status NOT IN ('SETTLED','CLOSED','REJECTED_BY_MANAGER')")
    long countActiveClaimsByAdjusterId(UUID adjusterId);
}
