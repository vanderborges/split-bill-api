package com.splitbill.infrastructure.persistence.repository;

import com.splitbill.infrastructure.persistence.entity.GroupJpaEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GroupJpaRepository extends JpaRepository<GroupJpaEntity, UUID> {

    List<GroupJpaEntity> findByActiveTrue();

    Optional<GroupJpaEntity> findFirstByActiveTrueOrderByCreatedAtAsc();

    List<GroupJpaEntity> findByActiveTrueAndAutoSettlementDayIsNotNull();

    /**
     * Le o grupo travando a linha ate o fim da transacao (criar evento, lancar
     * despesa e excluir o grupo): quem chega depois ve o grupo ja excluido.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from GroupJpaEntity g where g.id = :id")
    Optional<GroupJpaEntity> findByIdForUpdate(@Param("id") UUID id);
}
