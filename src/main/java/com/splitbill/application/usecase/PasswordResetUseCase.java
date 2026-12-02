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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * "Esqueci a senha". A resposta e a mesma com ou sem conta para o e-mail,
 * para nao revelar quem tem cadastro. A linha do usuario fica travada nas
 * duas chamadas, entao os limites valem tambem para chamadas simultaneas.
 */
@Service
public class PasswordResetUseCase {

    static final Duration CODE_TTL = Duration.ofMinutes(15);
    static final Duration RESEND_INTERVAL = Duration.ofSeconds(60);
    static final Duration LIMIT_WINDOW = Duration.ofHours(24);
    static final int MAX_CODES_PER_WINDOW = 5;
    static final int MAX_ATTEMPTS = 5;
    private static final String INVALID_CODE = "Código inválido ou vencido. Confira o e-mail ou peça um novo código.";

    private final UserJpaRepository users;
    private final PasswordResetCodeJpaRepository codes;
    private final DeviceTokenJpaRepository deviceTokens;
    private final PasswordEncoder passwordEncoder;
    private final EmailSender emailSender;
    private final ApplicationEventPublisher events;
    private final SecureRandom random = new SecureRandom();

    public PasswordResetUseCase(
            UserJpaRepository users,
            PasswordResetCodeJpaRepository codes,
            DeviceTokenJpaRepository deviceTokens,
            PasswordEncoder passwordEncoder,
            EmailSender emailSender,
            ApplicationEventPublisher events
    ) {
        this.users = users;
        this.codes = codes;
        this.deviceTokens = deviceTokens;
        this.passwordEncoder = passwordEncoder;
        this.emailSender = emailSender;
        this.events = events;
    }

    @Transactional
    public void requestCode(ForgotPasswordRequest request) {
        if (!emailSender.isEnabled()) {
            throw new DomainException("A recuperação de senha está indisponível no momento. Tente mais tarde.");
        }
        Optional<UserJpaEntity> found = findAccount(request.email());
        if (found.isEmpty()) {
            return;
        }
        UserJpaEntity user = found.get();
        Instant now = Instant.now();
        codes.deleteByUserIdAndCreatedAtBefore(user.getId(), now.minus(LIMIT_WINDOW));
        List<PasswordResetCodeJpaEntity> recent = recentCodes(user, now);
        if (recent.size() >= MAX_CODES_PER_WINDOW
                || (!recent.isEmpty() && recent.get(0).getCreatedAt().isAfter(now.minus(RESEND_INTERVAL)))) {
            return;
        }
        String code = String.format("%06d", random.nextInt(1_000_000));
        codes.save(new PasswordResetCodeJpaEntity(
                user.getId(), passwordEncoder.encode(code), now, now.plus(CODE_TTL)));
        events.publishEvent(new PasswordResetRequestedEvent(
                user.getEmail(), user.getNickname(), code, CODE_TTL.toMinutes()));
    }

    /** noRollbackFor: a tentativa errada precisa ficar gravada. */
    @Transactional(noRollbackFor = DomainException.class)
    public void reset(ResetForgottenPasswordRequest request) {
        UserJpaEntity user = findAccount(request.email())
                .orElseThrow(() -> new DomainException(INVALID_CODE));
        Instant now = Instant.now();
        // So o codigo mais novo vale.
        PasswordResetCodeJpaEntity code = recentCodes(user, now).stream().findFirst()
                .filter(latest -> latest.getUsedAt() == null)
                .filter(latest -> latest.getExpiresAt().isAfter(now))
                .filter(latest -> latest.getAttempts() < MAX_ATTEMPTS)
                .orElseThrow(() -> new DomainException(INVALID_CODE));
        if (!passwordEncoder.matches(request.code(), code.getCodeHash())) {
            code.addAttempt();
            throw new DomainException(INVALID_CODE);
        }
        code.setUsedAt(now);
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        // Derruba as sessoes abertas (inclusive biometria) e o push dos aparelhos.
        user.setSessionsValidFrom(now.getEpochSecond());
        user.setUpdatedAt(LocalDateTime.now());
        deviceTokens.deleteAll(deviceTokens.findByUserId(user.getId()));
    }

    private List<PasswordResetCodeJpaEntity> recentCodes(UserJpaEntity user, Instant now) {
        return codes.findByUserIdAndCreatedAtAfterOrderByCreatedAtDesc(user.getId(), now.minus(LIMIT_WINDOW));
    }

    private Optional<UserJpaEntity> findAccount(String email) {
        return users.findByEmailForUpdate(email.trim())
                .filter(user -> user.getDeletedAt() == null && user.isActive() && !user.isPlaceholder());
    }
}
