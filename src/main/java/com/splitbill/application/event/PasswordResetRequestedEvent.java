package com.splitbill.application.event;

/** O e-mail com o codigo so sai depois do commit, fora da thread da requisicao. */
public record PasswordResetRequestedEvent(String email, String nickname, String code, long validMinutes) {

    /** O codigo nunca pode ir parar num log. */
    @Override
    public String toString() {
        return "PasswordResetRequestedEvent";
    }
}
