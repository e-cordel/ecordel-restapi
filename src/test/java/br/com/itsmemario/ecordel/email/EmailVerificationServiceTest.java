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
import br.com.itsmemario.ecordel.user.InvalidUserVerificationException;
import br.com.itsmemario.ecordel.user.UserRepository;
import br.com.itsmemario.ecordel.user.UserVerification;
import br.com.itsmemario.ecordel.user.UserVerificationService;
import br.com.itsmemario.ecordel.user.UserVerificationType;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceTest {

  private static final Pattern VERIFICATION_LINK_PATTERN =
      Pattern.compile("verificationId=([0-9a-f-]+)&token=([A-Za-z0-9_-]+)");
  private static final Duration TTL = Duration.ofHours(24);

  @Mock
  private UserRepository userRepository;

  @Mock
  private UserVerificationService userVerificationService;

  @Mock
  private ApplicationEventPublisher eventPublisher;

  @InjectMocks
  private EmailVerificationService emailVerificationService;

  @BeforeEach
  void configureVerificationProperties() {
    ReflectionTestUtils.setField(emailVerificationService, "frontendUrl", "https://ecordel.test");
    ReflectionTestUtils.setField(emailVerificationService, "verificationTokenTtl", TTL);
  }

  private CordelUser unverifiedUser() {
    CordelUser user = new CordelUser("reader@example.com", "encoded", "Reader");
    user.setEmailVerified(false);
    return user;
  }

  private UserVerificationService.IssuedVerification issued(CordelUser user, String token) {
    UserVerification verification = new UserVerification(
        UUID.randomUUID(), user, UserVerificationType.EMAIL_VERIFICATION,
        "token-hash", Instant.now().plus(TTL));
    return new UserVerificationService.IssuedVerification(verification, token);
  }

  @Test
  void issueVerificationAsksSharedServiceAndPublishesLinkWithRawToken() {
    CordelUser user = unverifiedUser();
    String token = "raw-token";
    UserVerificationService.IssuedVerification issued = issued(user, token);
    when(userVerificationService.issue(user, UserVerificationType.EMAIL_VERIFICATION, TTL))
        .thenReturn(issued);

    emailVerificationService.issueVerification(user);

    verify(userVerificationService).issue(user, UserVerificationType.EMAIL_VERIFICATION, TTL);
    ArgumentCaptor<VerificationEmailRequestedEvent> eventCaptor =
        ArgumentCaptor.forClass(VerificationEmailRequestedEvent.class);
    verify(eventPublisher).publishEvent(eventCaptor.capture());
    VerificationEmailRequestedEvent event = eventCaptor.getValue();
    assertThat(event.user()).isSameAs(user);
    Matcher matcher = VERIFICATION_LINK_PATTERN.matcher(event.verificationLink());
    assertThat(matcher.find()).isTrue();
    assertThat(matcher.group(1)).isEqualTo(issued.verification().getId().toString());
    assertThat(matcher.group(2)).isEqualTo(token);
  }

  @Test
  void resendVerificationIssuesTokenForUnverifiedUser() {
    CordelUser user = unverifiedUser();
    when(userRepository.findByUsernameIgnoreCase("reader@example.com"))
        .thenReturn(Optional.of(user));
    when(userVerificationService.issue(user, UserVerificationType.EMAIL_VERIFICATION, TTL))
        .thenReturn(issued(user, "raw-token"));

    emailVerificationService.resendVerification(" Reader@Example.com ");

    verify(userVerificationService).issue(user, UserVerificationType.EMAIL_VERIFICATION, TTL);
    verify(eventPublisher).publishEvent(any(VerificationEmailRequestedEvent.class));
  }

  @Test
  void resendVerificationSkipsAlreadyVerifiedUser() {
    CordelUser user = unverifiedUser();
    user.setEmailVerified(true);
    when(userRepository.findByUsernameIgnoreCase("reader@example.com"))
        .thenReturn(Optional.of(user));

    emailVerificationService.resendVerification("reader@example.com");

    verifyNoInteractions(userVerificationService, eventPublisher);
  }

  @Test
  void validVerificationActivatesAccountAndCannotBeReused() {
    CordelUser user = unverifiedUser();
    UUID verificationId = UUID.randomUUID();
    UserVerification verification = new UserVerification(
        verificationId, user, UserVerificationType.EMAIL_VERIFICATION,
        "token-hash", Instant.now().plusSeconds(60));
    when(userVerificationService.requireValid(
        verificationId, UserVerificationType.EMAIL_VERIFICATION, "valid-token"))
        .thenReturn(verification)
        .thenThrow(new InvalidUserVerificationException());

    emailVerificationService.confirmVerification(verificationId, "valid-token");

    assertThat(user.isEmailVerified()).isTrue();
    assertThat(verification.isConsumed()).isTrue();
    assertThatThrownBy(
        () -> emailVerificationService.confirmVerification(verificationId, "valid-token"))
        .isInstanceOf(InvalidUserVerificationException.class);
  }

  @Test
  void invalidVerificationLeavesAccountUnverified() {
    CordelUser user = unverifiedUser();
    UUID verificationId = UUID.randomUUID();
    when(userVerificationService.requireValid(
        verificationId, UserVerificationType.EMAIL_VERIFICATION, "token"))
        .thenThrow(new InvalidUserVerificationException());

    assertThatThrownBy(
        () -> emailVerificationService.confirmVerification(verificationId, "token"))
        .isInstanceOf(InvalidUserVerificationException.class);
    assertThat(user.isEmailVerified()).isFalse();
  }
}
