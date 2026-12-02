package com.splitbill.infrastructure.persistence.repository;

import com.splitbill.infrastructure.persistence.entity.PasswordResetCodeJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface PasswordResetCodeJpaRepository extends JpaRepository<PasswordResetCodeJpaEntity, UUID> {

    List<PasswordResetCodeJpaEntity> findByUserIdAndCreatedAtAfterOrderByCreatedAtDesc(UUID userId, Instant after);

    void deleteByUserIdAndCreatedAtBefore(UUID userId, Instant before);
}
