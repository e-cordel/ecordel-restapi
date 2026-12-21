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
import br.com.itsmemario.ecordel.user.InvalidUserVerificationException;
import br.com.itsmemario.ecordel.user.PasswordService;
import br.com.itsmemario.ecordel.user.UserRepository;
import br.com.itsmemario.ecordel.user.UserVerification;
import br.com.itsmemario.ecordel.user.UserVerificationService;
import br.com.itsmemario.ecordel.user.UserVerificationType;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

  private static final Pattern RESET_LINK_PATTERN =
      Pattern.compile("resetId=([0-9a-f-]+)&token=([A-Za-z0-9_-]+)");
  private static final Duration TTL = Duration.ofMinutes(30);

  @Mock
  private UserRepository userRepository;

  @Mock
  private UserVerificationService userVerificationService;

  @Mock
  private PasswordService passwordService;

  @Mock
  private ApplicationEventPublisher eventPublisher;

  @Spy
  private EmailVerificationService emailVerificationService =
      new EmailVerificationService(null, null, null);

  @InjectMocks
  private PasswordResetService passwordResetService;

  private ListAppender<ILoggingEvent> logAppender;
  private Logger serviceLogger;

  @BeforeEach
  void configureService() {
    ReflectionTestUtils.setField(passwordResetService, "frontendUrl", "https://ecordel.test");
    ReflectionTestUtils.setField(passwordResetService, "resetTokenTtl", TTL);
  }

  @BeforeEach
  void attachLogAppender() {
    serviceLogger = (Logger) LoggerFactory.getLogger(PasswordResetService.class);
    logAppender = new ListAppender<>();
    logAppender.start();
    serviceLogger.addAppender(logAppender);
  }

  @AfterEach
  void detachLogAppender() {
    serviceLogger.detachAppender(logAppender);
  }

  private CordelUser verifiedUser() {
    CordelUser user = new CordelUser("reader@example.com", "encoded", "Reader");
    user.setEmailVerified(true);
    ReflectionTestUtils.setField(user, "id", 42L);
    return user;
  }

  private UserVerification resetRow(CordelUser user, String token) {
    return new UserVerification(
        UUID.randomUUID(), user, UserVerificationType.PASSWORD_RESET,
        VerificationTokenUtil.hashToken(token), Instant.now().plusSeconds(60));
  }

  @Test
  void requestResetIssuesTokenAndPublishesResetLink() {
    CordelUser user = verifiedUser();
    String token = "raw-token";
    UserVerificationService.IssuedVerification issued = new UserVerificationService.IssuedVerification(
        resetRow(user, token), token);
    when(userRepository.findByUsernameIgnoreCase("reader@example.com"))
        .thenReturn(Optional.of(user));
    when(userVerificationService.issue(user, UserVerificationType.PASSWORD_RESET, TTL))
        .thenReturn(issued);

    passwordResetService.requestReset(" Reader@Example.com ");

    verify(userVerificationService).issue(user, UserVerificationType.PASSWORD_RESET, TTL);
    ArgumentCaptor<PasswordResetRequestedEvent> eventCaptor =
        ArgumentCaptor.forClass(PasswordResetRequestedEvent.class);
    verify(eventPublisher).publishEvent(eventCaptor.capture());
    PasswordResetRequestedEvent event = eventCaptor.getValue();
    assertThat(event.user()).isSameAs(user);
    Matcher matcher = RESET_LINK_PATTERN.matcher(event.resetLink());
    assertThat(matcher.find()).isTrue();
    assertThat(matcher.group(1)).isEqualTo(issued.verification().getId().toString());
    assertThat(matcher.group(2)).isEqualTo(token);
    assertThat(logAppender.list)
        .anySatisfy(logEvent -> {
          String message = logEvent.getFormattedMessage();
          assertThat(message).contains("user id 42");
          assertThat(message).doesNotContain("@");
        });
  }

  @Test
  void requestResetForUnknownEmailDoesNothing() {
    when(userRepository.findByUsernameIgnoreCase("ghost@example.com"))
        .thenReturn(Optional.empty());

    passwordResetService.requestReset("Ghost@Example.com");

    verifyNoInteractions(userVerificationService, passwordService, eventPublisher);
    assertThat(logAppender.list)
        .anySatisfy(event -> {
          String message = event.getFormattedMessage();
          assertThat(message).contains("unknown");
          assertThat(message).doesNotContain("ghost@example.com");
        });
  }

  @Test
  void requestResetForUnverifiedAccountDoesNotIssueToken() {
    CordelUser user = new CordelUser("reader@example.com", "encoded", "Reader");
    ReflectionTestUtils.setField(user, "id", 42L);
    when(userRepository.findByUsernameIgnoreCase("reader@example.com"))
        .thenReturn(Optional.of(user));

    passwordResetService.requestReset("reader@example.com");

    verifyNoInteractions(userVerificationService, eventPublisher);
  }

  @Test
  void requestResetForDisabledAccountDoesNotIssueToken() {
    CordelUser user = verifiedUser();
    ReflectionTestUtils.setField(user, "enabled", false);
    when(userRepository.findByUsernameIgnoreCase("reader@example.com"))
        .thenReturn(Optional.of(user));

    passwordResetService.requestReset("reader@example.com");

    verifyNoInteractions(userVerificationService, eventPublisher);
  }

  @Test
  void repeatRequestIssuesAndPublishesAgain() {
    CordelUser user = verifiedUser();
    when(userRepository.findByUsernameIgnoreCase("reader@example.com"))
        .thenReturn(Optional.of(user));
    when(userVerificationService.issue(user, UserVerificationType.PASSWORD_RESET, TTL))
        .thenReturn(new UserVerificationService.IssuedVerification(
            resetRow(user, "token-1"), "token-1"))
        .thenReturn(new UserVerificationService.IssuedVerification(
            resetRow(user, "token-2"), "token-2"));

    passwordResetService.requestReset("reader@example.com");
    passwordResetService.requestReset("reader@example.com");

    verify(userVerificationService, times(2))
        .issue(user, UserVerificationType.PASSWORD_RESET, TTL);
    verify(eventPublisher, times(2)).publishEvent(any(PasswordResetRequestedEvent.class));
  }

  @Test
  void validTokenChangesPasswordAndCannotBeReused() {
    CordelUser user = verifiedUser();
    UUID resetId = UUID.randomUUID();
    UserVerification reset = resetRow(user, "valid-token");
    when(userVerificationService.requireValid(
        resetId, UserVerificationType.PASSWORD_RESET, "valid-token"))
        .thenReturn(reset)
        .thenThrow(new InvalidUserVerificationException());

    passwordResetService.resetPassword(resetId, "valid-token", "new-password");

    verify(passwordService).applyNewPassword(user, "new-password");
    assertThat(reset.isConsumed()).isTrue();
    assertThatThrownBy(
        () -> passwordResetService.resetPassword(resetId, "valid-token", "new-password"))
        .isInstanceOf(InvalidUserVerificationException.class);
    verify(passwordService, times(1)).applyNewPassword(user, "new-password");
  }

  @Test
  void expiredTokenIsRejected() {
    CordelUser user = verifiedUser();
    UUID resetId = UUID.randomUUID();
    when(userVerificationService.requireValid(
        resetId, UserVerificationType.PASSWORD_RESET, "token"))
        .thenThrow(new InvalidUserVerificationException());

    assertThatThrownBy(() -> passwordResetService.resetPassword(resetId, "token", "new-password"))
        .isInstanceOf(InvalidUserVerificationException.class);
    verifyNoInteractions(passwordService);
  }

  @Test
  void wrongTokenIsRejected() {
    CordelUser user = verifiedUser();
    UUID resetId = UUID.randomUUID();
    when(userVerificationService.requireValid(
        resetId, UserVerificationType.PASSWORD_RESET, "other-token"))
        .thenThrow(new InvalidUserVerificationException());

    assertThatThrownBy(
        () -> passwordResetService.resetPassword(resetId, "other-token", "new-password")
    ).isInstanceOf(InvalidUserVerificationException.class);
    verifyNoInteractions(passwordService);
  }

  @Test
  void resetPasswordLogsUserIdWithoutTokensOrAddress() {
    CordelUser user = verifiedUser();
    UUID resetId = UUID.randomUUID();
    UserVerification reset = resetRow(user, "valid-token");
    when(userVerificationService.requireValid(
        resetId, UserVerificationType.PASSWORD_RESET, "valid-token"))
        .thenReturn(reset);

    passwordResetService.resetPassword(resetId, "valid-token", "new-password");

    assertThat(logAppender.list)
        .anySatisfy(event -> {
          String message = event.getFormattedMessage();
          assertThat(message).contains("user id 42");
          assertThat(message).doesNotContain("valid-token");
          assertThat(message).doesNotContain("@");
        });
  }
}
