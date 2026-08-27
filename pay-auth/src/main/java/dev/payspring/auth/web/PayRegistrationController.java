package dev.payspring.auth.web;

import dev.payspring.auth.service.PayRegistrationService;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PayRegistrationController {

    private final PayRegistrationService registrationService;

    public PayRegistrationController(PayRegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @PostMapping("/pay/auth/register")
    public ResponseEntity<Void> register(@org.springframework.validation.annotation.Validated @RequestBody RegisterRequest request) {
        registrationService.register(request.email(), request.password());
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @ExceptionHandler(PayRegistrationService.EmailAlreadyRegisteredException.class)
    public ResponseEntity<String> handleDuplicate(PayRegistrationService.EmailAlreadyRegisteredException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
    }

    public record RegisterRequest(
            @Email @NotBlank String email,
            @NotBlank @Size(min = 8, message = "Password must be at least 8 characters") String password
    ) {}
}
