package br.com.itsmemario.ecordel.user;

import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.itsmemario.ecordel.email.EmailAlreadyRegisteredException;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserRegistrationController {

  private final UserRegistrationService registrationService;

  @RateLimiter(name = "default")
  @PostMapping
  public ResponseEntity<Void> register(@Valid @RequestBody RegistrationRequest request) {
    try {
      registrationService.register(request);
    } catch (DataIntegrityViolationException exception) {
      if (!registrationService.isRegistered(request.getEmail())) {
        throw exception;
      }
      throw new EmailAlreadyRegisteredException();
    }
    return ResponseEntity.accepted().build();
  }
}
