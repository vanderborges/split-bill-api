package com.splitbill.application.usecase;

import com.splitbill.application.dto.ForgotPasswordRequest;
import com.splitbill.application.dto.ResetForgottenPasswordRequest;
import com.splitbill.application.event.PasswordResetRequestedEvent;
import com.splitbill.domain.exception.DomainException;
import com.splitbill.infrastructure.email.EmailSender;
import com.splitbill.infrastructure.persistence.entity.PasswordResetCodeJpaEntity;
import com.splitbill.infrastructure.persistence.entity.UserJpaEntity;
import com.splitbill.infrastructure.persistence.repository.DeviceTokenJpaRepository;
import com.splitbill.infrastructure.persistence.repository.PasswordResetCodeJpaRepository;
import com.splitbill.infrastructure.persistence.repository.UserJpaRepository;
import com.splitbill.infrastructure.security.AuthTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PasswordResetUseCaseTest {

    private static final String EMAIL = "ana@exemplo.com";

    private final UserJpaRepository users = mock(UserJpaRepository.class);
    private final PasswordResetCodeJpaRepository codes = mock(PasswordResetCodeJpaRepository.class);
    private final DeviceTokenJpaRepository devices = mock(DeviceTokenJpaRepository.class);
    private final EmailSender email = mock(EmailSender.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
    private final PasswordResetUseCase useCase =
            new PasswordResetUseCase(users, codes, devices, encoder, email, events);
    private final UserJpaEntity user = new UserJpaEntity();

    @BeforeEach
    void setUp() {
        user.setId(UUID.randomUUID());
        user.setEmail(EMAIL);
        user.setNickname("Ana");
        user.setPasswordHash(encoder.encode("antiga"));
        user.setActive(true);
        when(email.isEnabled()).thenReturn(true);
        when(users.findByEmailForUpdate(EMAIL)).thenReturn(Optional.of(user));
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
    }

    @Test
    void sendsSixDigitCodeAndStoresOnlyHash() {
        useCase.requestCode(new ForgotPasswordRequest(EMAIL));

        ArgumentCaptor<PasswordResetRequestedEvent> event = ArgumentCaptor.forClass(PasswordResetRequestedEvent.class);
        ArgumentCaptor<PasswordResetCodeJpaEntity> saved = ArgumentCaptor.forClass(PasswordResetCodeJpaEntity.class);
        verify(events).publishEvent(event.capture());
        verify(codes).save(saved.capture());
        assertThat(event.getValue().code()).matches("\\d{6}");
        assertThat(saved.getValue().getCodeHash()).doesNotContain(event.getValue().code());
        assertThat(encoder.matches(event.getValue().code(), saved.getValue().getCodeHash())).isTrue();
    }

    @Test
    void unknownPlaceholderAndDeletedAccountsSendNothingWithoutError() {
        useCase.requestCode(new ForgotPasswordRequest("ninguem@exemplo.com"));
        user.setPlaceholder(true);
        useCase.requestCode(new ForgotPasswordRequest(EMAIL));
        user.setPlaceholder(false);
        user.setDeletedAt(LocalDateTime.now());
        useCase.requestCode(new ForgotPasswordRequest(EMAIL));

        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void respectsResendIntervalAndDailyLimit() {
        Instant old = Instant.now().minusSeconds(3600);
        existing(code("111111", Instant.now().minusSeconds(10)));
        useCase.requestCode(new ForgotPasswordRequest(EMAIL));
        PasswordResetCodeJpaEntity c = code("111111", old);
        existing(c, c, c, c, c);
        useCase.requestCode(new ForgotPasswordRequest(EMAIL));
        verify(events, never()).publishEvent(any(Object.class));

        existing(c, c, c, c);
        useCase.requestCode(new ForgotPasswordRequest(EMAIL));
        verify(events).publishEvent(any(Object.class));
    }

    @Test
    void emailDisabledIsReported() {
        when(email.isEnabled()).thenReturn(false);
        assertThatThrownBy(() -> useCase.requestCode(new ForgotPasswordRequest(EMAIL)))
                .isInstanceOf(DomainException.class).hasMessageContaining("indisponível");
    }

    @Test
    void correctCodeChangesPasswordOnceAndEndsOldSessions() {
        AuthTokenService tokens = new AuthTokenService(users, "segredo");
        String oldToken = tokens.issue(user);
        existing(code("123456", Instant.now()));

        useCase.reset(request("123456"));

        assertThat(encoder.matches("nova123", user.getPasswordHash())).isTrue();
        assertThatCode(() -> tokens.resolveUser(tokens.issue(user))).doesNotThrowAnyException();
        user.setSessionsValidFrom(user.getSessionsValidFrom() + 5);
        assertThatThrownBy(() -> tokens.resolveUser(oldToken)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> useCase.reset(request("123456"))).isInstanceOf(DomainException.class);
    }

    @Test
    void blocksAfterFiveWrongAttemptsEvenWithCorrectCode() {
        existing(code("123456", Instant.now()));
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> useCase.reset(request("000000"))).isInstanceOf(DomainException.class);
        }
        assertThatThrownBy(() -> useCase.reset(request("123456"))).isInstanceOf(DomainException.class);
        assertThat(encoder.matches("antiga", user.getPasswordHash())).isTrue();
    }

    @Test
    void rejectsExpiredAndSupersededCodes() {
        existing(code("123456", Instant.now().minusSeconds(16 * 60)));
        assertThatThrownBy(() -> useCase.reset(request("123456"))).isInstanceOf(DomainException.class);
        existing(code("222222", Instant.now()), code("123456", Instant.now().minusSeconds(120)));
        assertThatThrownBy(() -> useCase.reset(request("123456"))).isInstanceOf(DomainException.class);
    }

    private ResetForgottenPasswordRequest request(String code) {
        return new ResetForgottenPasswordRequest(EMAIL, code, "nova123");
    }

    private PasswordResetCodeJpaEntity code(String code, Instant createdAt) {
        return new PasswordResetCodeJpaEntity(user.getId(), encoder.encode(code), createdAt,
                createdAt.plus(PasswordResetUseCase.CODE_TTL));
    }

    private void existing(PasswordResetCodeJpaEntity... list) {
        when(codes.findByUserIdAndCreatedAtAfterOrderByCreatedAtDesc(eq(user.getId()), any()))
                .thenReturn(List.of(list));
    }
}
