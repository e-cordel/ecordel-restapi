/*
 * Copyright 2026 Projeto e-cordel (http://ecordel.com.br)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *  http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */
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

@RestController
@RequestMapping("/password-resets")
@RequiredArgsConstructor
public class PasswordResetController {

  private final PasswordResetService passwordResetService;

  @RateLimiter(name = "default")
  @PostMapping
  public ResponseEntity<Void> request(@Valid @RequestBody PasswordResetRequest request) {
    passwordResetService.requestReset(request.getEmail());
    return ResponseEntity.accepted().build();
  }

  @RateLimiter(name = "default")
  @PutMapping("/{resetId}")
  public ResponseEntity<Void> reset(
      @PathVariable UUID resetId,
      @Valid @RequestBody ConfirmPasswordResetRequest request
  ) {
    passwordResetService.resetPassword(resetId, request.getToken(), request.getNewPassword());
    return ResponseEntity.noContent().build();
  }
}
