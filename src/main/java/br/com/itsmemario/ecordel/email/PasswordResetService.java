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

import br.com.itsmemario.ecordel.security.VerificationTokenUtil;
import br.com.itsmemario.ecordel.user.CordelUser;
import br.com.itsmemario.ecordel.user.PasswordService;
import br.com.itsmemario.ecordel.user.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordResetService {

  private final UserRepository userRepository;
  private final PasswordResetRepository resetRepository;
  private final EmailVerificationService emailVerificationService;
  private final PasswordService passwordService;
  private final ApplicationEventPublisher eventPublisher;

  @Value("${registration.frontend-url}")
  private String frontendUrl;

  @Value("${registration.password-reset-token-ttl}")
  private Duration resetTokenTtl;

  @Transactional
  public void requestReset(String emailAddress) {
    Optional<CordelUser> user = userRepository.findByUsernameIgnoreCase(
        emailVerificationService.normalizeEmail(emailAddress));
    if (user.isPresent()) {
      log.info("Password recovery requested for user id {}", user.get().getId());
      user.filter(CordelUser::isEnabled).ifPresent(this::issueResetToken);
    } else {
      log.info("Password recovery requested for unknown e-mail address");
    }
  }

  private void issueResetToken(CordelUser user) {
    String token = VerificationTokenUtil.createToken();
    String tokenHash = VerificationTokenUtil.hashToken(token);
    Instant expiresAt = Instant.now().plus(resetTokenTtl);
    PasswordReset reset = resetRepository.findByUserId(user.getId())
        .map(existing -> {
          existing.renew(tokenHash, expiresAt);
          return existing;
        })
        .orElseGet(() -> new PasswordReset(UUID.randomUUID(), user, tokenHash, expiresAt));
    resetRepository.saveAndFlush(reset);
    eventPublisher.publishEvent(new PasswordResetRequestedEvent(
        user,
        buildResetLink(reset.getId(), token)
    ));
  }

  @Transactional
  public void resetPassword(UUID resetId, String token, String newPassword) {
    PasswordReset reset = resetRepository.findById(resetId)
        .orElseThrow(InvalidPasswordResetException::new);
    String submittedTokenHash = VerificationTokenUtil.hashToken(token);
    if (reset.isConsumed()
        || reset.isExpired(Instant.now())
        || !VerificationTokenUtil.isEqual(reset.getTokenHash(), submittedTokenHash)) {
      throw new InvalidPasswordResetException();
    }
    passwordService.applyNewPassword(reset.getUser(), newPassword);
    reset.consume(Instant.now());
    log.info("Password changed via recovery link for user id {}", reset.getUser().getId());
  }

  private String buildResetLink(UUID resetId, String token) {
    String baseUrl = frontendUrl.replaceAll("/+$", "");
    return baseUrl + "/reset-password#resetId=" + resetId + "&token=" + token;
  }
}
