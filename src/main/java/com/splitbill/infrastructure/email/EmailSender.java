package com.splitbill.infrastructure.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Envia e-mail pela API HTTP do Resend (o plano gratuito do Render bloqueia
 * SMTP). Sem RESEND_API_KEY o envio fica desligado.
 */
@Component
public class EmailSender {

    private static final Logger log = LoggerFactory.getLogger(EmailSender.class);

    private final RestClient client;
    private final String apiKey;
    private final String from;

    public EmailSender(
            @Value("${split-bill.email.resend-api-key:}") String apiKey,
            @Value("${split-bill.email.resend-url:https://api.resend.com}") String baseUrl,
            @Value("${split-bill.email.from:DividiAí <nao-responda@dividiai.com>}") String from
    ) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(20));
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.apiKey = apiKey.trim();
        this.from = from;
        log.info(isEnabled() ? "E-mail ligado." : "E-mail desligado (sem RESEND_API_KEY).");
    }

    public boolean isEnabled() {
        return !apiKey.isEmpty();
    }

    public void send(String to, String subject, String html, String text) {
        client.post()
                .uri("/emails")
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("from", from, "to", List.of(to), "subject", subject, "html", html, "text", text))
                .retrieve()
                .toBodilessEntity();
    }
}
