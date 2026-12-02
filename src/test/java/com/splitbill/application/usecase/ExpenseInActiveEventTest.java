package com.splitbill.application.usecase;

import com.splitbill.application.dto.CreateExpenseRequest;
import com.splitbill.domain.exception.DomainException;
import com.splitbill.domain.valueobject.EventStatus;
import com.splitbill.infrastructure.persistence.entity.EventJpaEntity;
import com.splitbill.infrastructure.persistence.entity.GroupJpaEntity;
import com.splitbill.infrastructure.persistence.repository.EventJpaRepository;
import com.splitbill.infrastructure.persistence.repository.ExpenseJpaRepository;
import com.splitbill.infrastructure.persistence.repository.GroupJpaRepository;
import com.splitbill.infrastructure.persistence.repository.GroupMemberJpaRepository;
import com.splitbill.infrastructure.persistence.repository.InstallmentGroupJpaRepository;
import com.splitbill.infrastructure.persistence.repository.MonthJpaRepository;
import com.splitbill.infrastructure.persistence.repository.UserJpaRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Despesa só entra em evento vivo de grupo vivo. Caso real: alguém excluiu o
 * evento enquanto outra pessoa lançava uma despesa nele, e a despesa ficou
 * gravada no evento apagado, sem aparecer em lugar nenhum (evento excluído
 * continua com status OPEN, então olhar só o status não bastava).
 */
class ExpenseInActiveEventTest {

    private final ExpenseJpaRepository expenses = mock(ExpenseJpaRepository.class);
    private final EventJpaRepository events = mock(EventJpaRepository.class);
    private final GroupJpaRepository groups = mock(GroupJpaRepository.class);
    private final ExpenseUseCase useCase = new ExpenseUseCase(
            expenses,
            mock(UserJpaRepository.class),
            mock(MonthJpaRepository.class),
            events,
            mock(InstallmentGroupJpaRepository.class),
            groups,
            mock(GroupMemberJpaRepository.class),
            mock(EntityManager.class),
            mock(InstallmentRolloverService.class),
            mock(GroupUseCase.class)
    );

    private final GroupJpaEntity group = new GroupJpaEntity();
    private final EventJpaEntity event = new EventJpaEntity();

    @BeforeEach
    void setUp() {
        group.setId(UUID.randomUUID());
        group.setActive(true);
        event.setId(UUID.randomUUID());
        event.setGroup(group);
        event.setStatus(EventStatus.OPEN);
        when(events.findByIdForUpdate(event.getId())).thenReturn(Optional.of(event));
        when(groups.findByIdForUpdate(group.getId())).thenReturn(Optional.of(group));
    }

    @Test
    void expenseIsRefusedInDeletedEventEvenIfItIsStillOpen() {
        event.setDeletedAt(LocalDateTime.now());

        assertThatThrownBy(() -> useCase.create(request(), UUID.randomUUID()))
                .isInstanceOf(DomainException.class)
                .hasMessage("Este evento foi excluído. A despesa não foi salva.");
        verify(expenses, never()).save(any());
    }

    @Test
    void expenseIsRefusedInDeletedGroup() {
        group.setActive(false);

        assertThatThrownBy(() -> useCase.create(request(), UUID.randomUUID()))
                .isInstanceOf(DomainException.class)
                .hasMessage("Este grupo foi excluído. A despesa não foi salva.");
        verify(expenses, never()).save(any());
    }

    @Test
    void eventIsReadLockingTheRow() {
        event.setDeletedAt(LocalDateTime.now());

        assertThatThrownBy(() -> useCase.create(request(), UUID.randomUUID()))
                .hasMessage("Este evento foi excluído. A despesa não foi salva.");
        // O evento é lido travando a linha (espera quem estiver excluindo).
        verify(events).findByIdForUpdate(event.getId());
        verify(events, never()).findById(any());
    }

    private CreateExpenseRequest request() {
        return new CreateExpenseRequest(
                "Mercado",
                new BigDecimal("50.00"),
                LocalDate.now(),
                "Geral",
                null,
                null,
                event.getId(),
                List.of(),
                null,
                null,
                null,
                null,
                null
        );
    }
}
