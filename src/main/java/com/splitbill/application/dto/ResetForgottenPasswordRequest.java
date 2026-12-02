package com.splitbill.application.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResetForgottenPasswordRequest(
        @NotBlank(message = "Informe o e-mail.")
        @Email(message = "E-mail inválido.") String email,
        @NotBlank(message = "Informe o código.")
        @Pattern(regexp = "\\d{6}", message = "O código tem 6 números.") String code,
        @NotBlank(message = "Informe a nova senha.")
        @Size(min = 6, max = 64, message = "A senha deve ter de 6 a 64 caracteres.") String newPassword
) {
}
