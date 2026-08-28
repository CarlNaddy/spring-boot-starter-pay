/*
 * Copyright 2026 Carl Naddy
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package dev.payspring.auth.web;

import dev.payspring.auth.PayAuthSettings;
import dev.payspring.auth.service.PayAccountService;
import dev.payspring.auth.service.PayEmailVerificationService;
import dev.payspring.auth.service.PayPasswordResetService;
import dev.payspring.auth.service.PayRegistrationService;
import dev.payspring.auth.web.dto.AuthDtos.ChangePasswordRequest;
import dev.payspring.auth.web.dto.AuthDtos.PasswordResetConfirmBody;
import dev.payspring.auth.web.dto.AuthDtos.PasswordResetRequestBody;
import dev.payspring.auth.web.dto.AuthDtos.RegisterRequest;
import dev.payspring.auth.web.dto.AuthDtos.ResendVerificationBody;
import jakarta.validation.Valid;
import java.net.URI;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The session-based auth endpoints under {@code /pay/auth}. Responses never
 * disclose whether an account exists — see {@link PayAuthExceptionHandler} for
 * the status mapping.
 */
public class PayAuthControllers {

    private PayAuthControllers() {
    }

    /** {@code POST /pay/auth/register} → {@code 201}. */
    @RestController
    public static class RegistrationController {

        private final PayRegistrationService registration;

        public RegistrationController(PayRegistrationService registration) {
            this.registration = registration;
        }

        @PostMapping("/pay/auth/register")
        public ResponseEntity<Void> register(@Valid @RequestBody RegisterRequest request) {
            registration.register(request.email(), request.password());
            return ResponseEntity.status(HttpStatus.CREATED).build();
        }
    }

    /** {@code GET /pay/auth/verify?token=} → {@code 302}; {@code POST /pay/auth/verify/resend} → {@code 202}. */
    @RestController
    public static class EmailVerificationController {

        private final PayEmailVerificationService verification;
        private final PayAuthSettings settings;

        public EmailVerificationController(PayEmailVerificationService verification, PayAuthSettings settings) {
            this.verification = verification;
            this.settings = settings;
        }

        @GetMapping("/pay/auth/verify")
        public ResponseEntity<Void> verify(@RequestParam("token") String token) {
            verification.verify(token);
            return ResponseEntity.status(HttpStatus.FOUND)
                    .location(URI.create(settings.postVerificationRedirect()))
                    .build();
        }

        @PostMapping("/pay/auth/verify/resend")
        public ResponseEntity<Void> resend(@Valid @RequestBody ResendVerificationBody body) {
            verification.resend(body.email());
            return ResponseEntity.accepted().build();
        }
    }

    /** {@code POST /pay/auth/password-reset/request} → {@code 202}; {@code .../confirm} → {@code 204}. */
    @RestController
    public static class PasswordResetController {

        private final PayPasswordResetService reset;

        public PasswordResetController(PayPasswordResetService reset) {
            this.reset = reset;
        }

        @PostMapping("/pay/auth/password-reset/request")
        public ResponseEntity<Void> request(@Valid @RequestBody PasswordResetRequestBody body) {
            reset.requestReset(body.email());
            return ResponseEntity.accepted().build();
        }

        @PostMapping("/pay/auth/password-reset/confirm")
        public ResponseEntity<Void> confirm(@Valid @RequestBody PasswordResetConfirmBody body) {
            reset.resetPassword(body.token(), body.newPassword());
            return ResponseEntity.noContent().build();
        }
    }

    /** {@code GET /pay/auth/me} and {@code POST /pay/auth/change-password} — authenticated. */
    @RestController
    public static class AccountController {

        private final PayAccountService account;

        public AccountController(PayAccountService account) {
            this.account = account;
        }

        @GetMapping("/pay/auth/me")
        public PayAccountService.AccountView me(Principal principal) {
            return account.currentAccount(principal.getName());
        }

        @PostMapping("/pay/auth/change-password")
        public ResponseEntity<Void> changePassword(Principal principal,
                @Valid @RequestBody ChangePasswordRequest request) {
            account.changePassword(principal.getName(), request.currentPassword(), request.newPassword());
            return ResponseEntity.noContent().build();
        }
    }
}
