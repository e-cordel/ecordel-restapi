package br.com.itsmemario.ecordel.email;

import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.itsmemario.ecordel.user.UserRegistrationService;

@RestController
@RequestMapping("/email-verifications")
@RequiredArgsConstructor
public class EmailVerificationController {

  private final UserRegistrationService registrationService;

  @RateLimiter(name = "default")
  @PostMapping
  public ResponseEntity<Void> resend(@Valid @RequestBody EmailVerificationRequest request) {
    registrationService.resendVerification(request.getEmail());
    return ResponseEntity.accepted().build();
  }

  @RateLimiter(name = "default")
  @PutMapping("/{verificationId}")
  public ResponseEntity<Void> confirm(
      @PathVariable UUID verificationId,
      @Valid @RequestBody ConfirmEmailVerificationRequest request
  ) {
    registrationService.confirmVerification(verificationId, request.getToken());
    return ResponseEntity.noContent().build();
  }
}
