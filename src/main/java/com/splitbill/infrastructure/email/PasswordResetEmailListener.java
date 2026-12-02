package com.splitbill.infrastructure.email;

import com.splitbill.application.event.PasswordResetRequestedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.HtmlUtils;

@Component
public class PasswordResetEmailListener {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetEmailListener.class);

    private final EmailSender email;

    public PasswordResetEmailListener(EmailSender email) {
        this.email = email;
    }

    @Async
    @TransactionalEventListener
    public void onPasswordResetRequested(PasswordResetRequestedEvent event) {
        String intro = "Use este código para criar uma nova senha no DividiAí:";
        String validity = "O código vale por " + event.validMinutes() + " minutos.";
        String ignore = "Se não foi você que pediu, ignore este e-mail. Sua senha continua a mesma.";
        String text = "Olá, " + event.nickname() + ".\n\n" + intro + "\n\n" + event.code()
                + "\n\n" + validity + "\n\n" + ignore;
        String html = """
                <div style="font-family:Arial,sans-serif;font-size:16px;color:#222;max-width:480px">
                <p>Olá, %s.</p><p>%s</p>
                <p style="font-size:32px;font-weight:bold;letter-spacing:6px">%s</p>
                <p>%s</p><p style="color:#666;font-size:14px">%s</p></div>
                """.formatted(HtmlUtils.htmlEscape(event.nickname(), "UTF-8"), intro, event.code(), validity, ignore);
        try {
            email.send(event.email(), "Seu código do DividiAí", html, text);
            log.info("E-mail de recuperacao de senha enviado.");
        } catch (RuntimeException error) {
            log.error("E-mail de recuperacao de senha falhou: {}", error.getMessage());
        }
    }
}
