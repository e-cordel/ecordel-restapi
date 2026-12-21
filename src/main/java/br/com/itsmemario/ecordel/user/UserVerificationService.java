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
package br.com.itsmemario.ecordel.user;

import br.com.itsmemario.ecordel.security.VerificationTokenUtil;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Single place where user tokens are created and validated, for every flow backed by
 * {@link UserVerification} (e-mail verification, password recovery, ...).
 */
@Service
@RequiredArgsConstructor
public class UserVerificationService {

  /** Carries the raw token — never log this record (same rule as the e-mail events). */
  public record IssuedVerification(UserVerification verification, String token) {}

  private final UserVerificationRepository verificationRepository;

  @Transactional
  public IssuedVerification issue(CordelUser user, UserVerificationType type, Duration ttl) {
    String token = VerificationTokenUtil.createToken();
    String tokenHash = VerificationTokenUtil.hashToken(token);
    Instant expiresAt = Instant.now().plus(ttl);
    UserVerification verification = verificationRepository.findByUserIdAndType(user.getId(), type)
        .map(existing -> {
          existing.renew(tokenHash, expiresAt);
          return existing;
        })
        .orElseGet(() -> new UserVerification(UUID.randomUUID(), user, type, tokenHash, expiresAt));
    verificationRepository.saveAndFlush(verification);
    return new IssuedVerification(verification, token);
  }

  @Transactional
  public UserVerification requireValid(UUID verificationId, UserVerificationType type,
      String token) {
    UserVerification verification = verificationRepository.findByIdAndType(verificationId, type)
        .orElseThrow(InvalidUserVerificationException::new);
    String submittedTokenHash = VerificationTokenUtil.hashToken(token);
    if (verification.isConsumed()
        || verification.isExpired(Instant.now())
        || !VerificationTokenUtil.isEqual(verification.getTokenHash(), submittedTokenHash)) {
      throw new InvalidUserVerificationException();
    }
    return verification;
  }
}
