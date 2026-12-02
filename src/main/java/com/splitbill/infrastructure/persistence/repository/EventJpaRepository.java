package com.splitbill.infrastructure.persistence.repository;

import com.splitbill.domain.valueobject.EventType;
import com.splitbill.infrastructure.persistence.entity.EventJpaEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface EventJpaRepository extends JpaRepository<EventJpaEntity, UUID> {

    Optional<EventJpaEntity> findFirstByMonthIdAndTypeOrderByCreatedAtAsc(UUID monthId, EventType type);

    Optional<EventJpaEntity> findByMonthIdAndTypeAndGroupIdAndDeletedAtIsNull(UUID monthId, EventType type, UUID groupId);

    List<EventJpaEntity> findByGroupIdAndDeletedAtIsNull(UUID groupId);

    List<EventJpaEntity> findByGroupIdInAndDeletedAtIsNull(List<UUID> groupIds);

    /**
     * Le o evento travando a linha (select ... for update) ate o fim da
     * transacao. Lancar despesa e excluir o evento passam por aqui: um espera o
     * outro, e quem chega depois ve o evento ja excluido (ou a despesa nova,
     * que sai junto com ele). Sem isso, uma despesa lancada no mesmo instante
     * da exclusao ficava viva num evento apagado, sem aparecer em lugar nenhum.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from EventJpaEntity e where e.id = :id")
    Optional<EventJpaEntity> findByIdForUpdate(@Param("id") UUID id);
}
