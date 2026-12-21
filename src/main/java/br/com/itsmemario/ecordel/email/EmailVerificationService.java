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

import br.com.itsmemario.ecordel.user.CordelUser;
import br.com.itsmemario.ecordel.user.UserRepository;
import br.com.itsmemario.ecordel.user.UserVerification;
import br.com.itsmemario.ecordel.user.UserVerificationService;
import br.com.itsmemario.ecordel.user.UserVerificationType;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EmailVerificationService {

  private final UserRepository userRepository;
  private final UserVerificationService userVerificationService;
  private final ApplicationEventPublisher eventPublisher;

  @Value("${registration.frontend-url}")
  private String frontendUrl;

  @Value("${registration.verification-token-ttl}")
  private Duration verificationTokenTtl;

  @Transactional
  public void issueVerification(CordelUser user) {
    UserVerificationService.IssuedVerification issued = userVerificationService.issue(
        user, UserVerificationType.EMAIL_VERIFICATION, verificationTokenTtl);
    eventPublisher.publishEvent(new VerificationEmailRequestedEvent(
        user,
        buildVerificationLink(issued.verification().getId(), issued.token())
    ));
  }

  @Transactional
  public void resendVerification(String emailAddress) {
    userRepository.findByUsernameIgnoreCase(normalizeEmail(emailAddress))
        .filter(user -> !user.isEmailVerified())
        .ifPresent(this::issueVerification);
  }

  @Transactional
  public void confirmVerification(UUID verificationId, String token) {
    UserVerification verification = userVerificationService.requireValid(
        verificationId, UserVerificationType.EMAIL_VERIFICATION, token);
    verification.getUser().setEmailVerified(true);
    verification.consume(Instant.now());
  }

  private String buildVerificationLink(UUID verificationId, String token) {
    String baseUrl = frontendUrl.replaceAll("/+$", "");
    return baseUrl + "/verify-email#verificationId=" + verificationId + "&token=" + token;
  }

  public String normalizeEmail(String emailAddress) {
    return emailAddress.trim().toLowerCase(Locale.ROOT);
  }
}
