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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

  private static final Pattern RESET_LINK_PATTERN =
      Pattern.compile("resetId=([0-9a-f-]+)&token=([A-Za-z0-9_-]+)");

  @Mock
  private UserRepository userRepository;

  @Mock
  private PasswordResetRepository resetRepository;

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
    ReflectionTestUtils.setField(
        passwordResetService,
        "resetTokenTtl",
        Duration.ofMinutes(30)
    );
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

  @Test
  void requestResetPersistsOnlyTokenHashAndPublishesResetLink() {
    CordelUser user = verifiedUser();
    when(userRepository.findByUsernameIgnoreCase("reader@example.com"))
        .thenReturn(Optional.of(user));
    when(resetRepository.findByUserId(user.getId())).thenReturn(Optional.empty());

    passwordResetService.requestReset(" Reader@Example.com ");

    ArgumentCaptor<PasswordReset> resetCaptor = ArgumentCaptor.forClass(PasswordReset.class);
    verify(resetRepository).saveAndFlush(resetCaptor.capture());
    PasswordReset reset = resetCaptor.getValue();
    ArgumentCaptor<PasswordResetRequestedEvent> eventCaptor =
        ArgumentCaptor.forClass(PasswordResetRequestedEvent.class);
    verify(eventPublisher).publishEvent(eventCaptor.capture());
    PasswordResetRequestedEvent event = eventCaptor.getValue();

    Matcher matcher = RESET_LINK_PATTERN.matcher(event.resetLink());
    assertThat(matcher.find()).isTrue();
    UUID resetId = UUID.fromString(matcher.group(1));
    String token = matcher.group(2);
    assertThat(event.user()).isSameAs(user);
    assertThat(reset.getId()).isEqualTo(resetId);
    assertThat(reset.getTokenHash()).isNotEqualTo(token);
    assertThat(reset.getTokenHash()).hasSize(64);
    assertThat(reset.getExpiresAt()).isAfter(Instant.now().plus(Duration.ofMinutes(29)));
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

    verifyNoInteractions(resetRepository, eventPublisher);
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

    verifyNoInteractions(resetRepository, eventPublisher);
  }

  @Test
  void requestResetForDisabledAccountDoesNotIssueToken() {
    CordelUser user = verifiedUser();
    ReflectionTestUtils.setField(user, "enabled", false);
    when(userRepository.findByUsernameIgnoreCase("reader@example.com"))
        .thenReturn(Optional.of(user));

    passwordResetService.requestReset("reader@example.com");

    verifyNoInteractions(resetRepository, eventPublisher);
  }

  @Test
  void repeatRequestRenewsSingleRowAndRepublishes() {
    CordelUser user = verifiedUser();
    PasswordReset existing = new PasswordReset(
        UUID.randomUUID(),
        user,
        "old-token-hash",
        Instant.now().plusSeconds(10)
    );
    when(userRepository.findByUsernameIgnoreCase("reader@example.com"))
        .thenReturn(Optional.of(user));
    when(resetRepository.findByUserId(user.getId())).thenReturn(Optional.of(existing));

    passwordResetService.requestReset("reader@example.com");

    assertThat(existing.getTokenHash()).isNotEqualTo("old-token-hash");
    assertThat(existing.getTokenHash()).hasSize(64);
    assertThat(existing.getExpiresAt()).isAfter(Instant.now().plus(Duration.ofMinutes(29)));
    assertThat(existing.isConsumed()).isFalse();
    verify(resetRepository).saveAndFlush(existing);
    verify(eventPublisher).publishEvent(
        org.mockito.ArgumentMatchers.any(PasswordResetRequestedEvent.class)
    );
  }

  @Test
  void validTokenChangesPasswordAndCannotBeReused() {
    CordelUser user = verifiedUser();
    UUID resetId = UUID.randomUUID();
    String token = "valid-token";
    PasswordReset reset = new PasswordReset(
        resetId,
        user,
        VerificationTokenUtil.hashToken(token),
        Instant.now().plusSeconds(60)
    );
    when(resetRepository.findById(resetId)).thenReturn(Optional.of(reset));

    passwordResetService.resetPassword(resetId, token, "new-password");

    verify(passwordService).applyNewPassword(user, "new-password");
    assertThat(reset.isConsumed()).isTrue();
    assertThatThrownBy(() -> passwordResetService.resetPassword(resetId, token, "new-password"))
        .isInstanceOf(InvalidPasswordResetException.class);
    verify(passwordService, org.mockito.Mockito.times(1)).applyNewPassword(user, "new-password");
  }

  @Test
  void expiredTokenIsRejected() {
    CordelUser user = verifiedUser();
    UUID resetId = UUID.randomUUID();
    PasswordReset reset = new PasswordReset(
        resetId,
        user,
        VerificationTokenUtil.hashToken("token"),
        Instant.now().minusSeconds(1)
    );
    when(resetRepository.findById(resetId)).thenReturn(Optional.of(reset));

    assertThatThrownBy(() -> passwordResetService.resetPassword(resetId, "token", "new-password"))
        .isInstanceOf(InvalidPasswordResetException.class);
    verifyNoInteractions(passwordService);
  }

  @Test
  void wrongTokenIsRejected() {
    CordelUser user = verifiedUser();
    UUID resetId = UUID.randomUUID();
    PasswordReset reset = new PasswordReset(
        resetId,
        user,
        VerificationTokenUtil.hashToken("token"),
        Instant.now().plusSeconds(60)
    );
    when(resetRepository.findById(resetId)).thenReturn(Optional.of(reset));

    assertThatThrownBy(
        () -> passwordResetService.resetPassword(resetId, "other-token", "new-password")
    ).isInstanceOf(InvalidPasswordResetException.class);
    verifyNoInteractions(passwordService);
    assertThat(reset.isConsumed()).isFalse();
  }

  @Test
  void resetPasswordLogsUserIdWithoutTokensOrAddress() {
    CordelUser user = verifiedUser();
    UUID resetId = UUID.randomUUID();
    String token = "valid-token";
    PasswordReset reset = new PasswordReset(
        resetId,
        user,
        VerificationTokenUtil.hashToken(token),
        Instant.now().plusSeconds(60)
    );
    when(resetRepository.findById(resetId)).thenReturn(Optional.of(reset));

    passwordResetService.resetPassword(resetId, token, "new-password");

    assertThat(logAppender.list)
        .anySatisfy(event -> {
          String message = event.getFormattedMessage();
          assertThat(message).contains("user id 42");
          assertThat(message).doesNotContain(token);
          assertThat(message).doesNotContain("@");
        });
  }
}
