package com.splitbill.adapters.input.rest;

import com.splitbill.application.dto.AuthResponse;
import com.splitbill.application.dto.ForgotPasswordRequest;
import com.splitbill.application.dto.LoginRequest;
import com.splitbill.application.dto.ResetForgottenPasswordRequest;
import com.splitbill.application.dto.UserResponse;
import com.splitbill.application.usecase.AuthUseCase;
import com.splitbill.application.usecase.PasswordResetUseCase;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthUseCase auth;
    private final PasswordResetUseCase passwordReset;

    public AuthController(AuthUseCase auth, PasswordResetUseCase passwordReset) {
        this.auth = auth;
        this.passwordReset = passwordReset;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return auth.login(request);
    }

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        passwordReset.requestCode(request);
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody ResetForgottenPasswordRequest request) {
        passwordReset.reset(request);
    }

    @GetMapping("/me")
    public UserResponse me(@RequestHeader("Authorization") String authorization) {
        return auth.me(authorization.replaceFirst("(?i)^Bearer\\s+", ""));
    }
}
