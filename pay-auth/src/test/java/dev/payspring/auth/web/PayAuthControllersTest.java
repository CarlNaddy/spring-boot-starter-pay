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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.payspring.auth.AuthFixtures;
import dev.payspring.auth.exception.AuthExceptions.EmailAlreadyRegisteredException;
import dev.payspring.auth.exception.AuthExceptions.IncorrectPasswordException;
import dev.payspring.auth.exception.AuthExceptions.InvalidTokenException;
import dev.payspring.auth.exception.AuthExceptions.WeakPasswordException;
import dev.payspring.auth.service.PayAccountService;
import dev.payspring.auth.service.PayEmailVerificationService;
import dev.payspring.auth.service.PayPasswordResetService;
import dev.payspring.auth.service.PayRegistrationService;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class PayAuthControllersTest {

    private final PayRegistrationService registration = mock(PayRegistrationService.class);
    private final PayEmailVerificationService verification = mock(PayEmailVerificationService.class);
    private final PayPasswordResetService reset = mock(PayPasswordResetService.class);
    private final PayAccountService account = mock(PayAccountService.class);

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(
                        new PayAuthControllers.RegistrationController(registration),
                        new PayAuthControllers.EmailVerificationController(verification, AuthFixtures.settings()),
                        new PayAuthControllers.PasswordResetController(reset),
                        new PayAuthControllers.AccountController(account))
                .setControllerAdvice(new PayAuthExceptionHandler())
                .build();
    }

    @Test
    void registerReturns201() throws Exception {
        mvc.perform(post("/pay/auth/register").contentType("application/json")
                        .content("{\"email\":\"ada@example.com\",\"password\":\"a-strong-passphrase\"}"))
                .andExpect(status().isCreated());
        verify(registration).register("ada@example.com", "a-strong-passphrase");
    }

    @Test
    void malformedRegistrationBodyIs400WithFieldErrors() throws Exception {
        mvc.perform(post("/pay/auth/register").contentType("application/json")
                        .content("{\"email\":\"not-an-email\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void duplicateEmailIs409() throws Exception {
        doThrow(new EmailAlreadyRegisteredException()).when(registration).register(any(), any());
        mvc.perform(post("/pay/auth/register").contentType("application/json")
                        .content("{\"email\":\"ada@example.com\",\"password\":\"a-strong-passphrase\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void weakPasswordIs422() throws Exception {
        doThrow(new WeakPasswordException("too common")).when(registration).register(any(), any());
        mvc.perform(post("/pay/auth/register").contentType("application/json")
                        .content("{\"email\":\"ada@example.com\",\"password\":\"a-strong-passphrase\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void verifyRedirectsOnSuccessAndIs400OnBadToken() throws Exception {
        mvc.perform(get("/pay/auth/verify").param("token", "good"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/login?verified"));

        doThrow(new InvalidTokenException()).when(verification).verify("bad");
        mvc.perform(get("/pay/auth/verify").param("token", "bad")).andExpect(status().isBadRequest());
    }

    @Test
    void resendVerificationAlwaysReturns202() throws Exception {
        mvc.perform(post("/pay/auth/verify/resend").contentType("application/json")
                .content("{\"email\":\"ghost@example.com\"}")).andExpect(status().isAccepted());
        verify(verification).resend("ghost@example.com");
    }

    @Test
    void passwordResetRequestAlwaysAcceptsAndConfirmIs204Or400() throws Exception {
        mvc.perform(post("/pay/auth/password-reset/request").contentType("application/json")
                .content("{\"email\":\"ghost@example.com\"}")).andExpect(status().isAccepted());

        mvc.perform(post("/pay/auth/password-reset/confirm").contentType("application/json")
                        .content("{\"token\":\"t\",\"newPassword\":\"a-strong-new-passphrase\"}"))
                .andExpect(status().isNoContent());

        doThrow(new InvalidTokenException()).when(reset).resetPassword(any(), any());
        mvc.perform(post("/pay/auth/password-reset/confirm").contentType("application/json")
                        .content("{\"token\":\"t\",\"newPassword\":\"a-strong-new-passphrase\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void meReturnsTheAccountViewAndChangePasswordIs204() throws Exception {
        org.mockito.Mockito.when(account.currentAccount("ada@example.com"))
                .thenReturn(new PayAccountService.AccountView("ada@example.com", "Ada", true, Set.of("USER")));

        mvc.perform(get("/pay/auth/me").principal(() -> "ada@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ada@example.com"))
                .andExpect(jsonPath("$.emailVerified").value(true));

        mvc.perform(post("/pay/auth/change-password").principal(() -> "ada@example.com")
                        .contentType("application/json")
                        .content("{\"currentPassword\":\"old-passphrase\",\"newPassword\":\"a-strong-new-passphrase\"}"))
                .andExpect(status().isNoContent());

        doThrow(new IncorrectPasswordException()).when(account).changePassword(any(), any(), any());
        mvc.perform(post("/pay/auth/change-password").principal(() -> "ada@example.com")
                        .contentType("application/json")
                        .content("{\"currentPassword\":\"wrong\",\"newPassword\":\"a-strong-new-passphrase\"}"))
                .andExpect(status().isBadRequest());
    }
}
