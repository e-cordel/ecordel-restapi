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
import br.com.itsmemario.ecordel.user.UserRepository;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceTest {

  private static final Pattern VERIFICATION_LINK_PATTERN =
      Pattern.compile("verificationId=([0-9a-f-]+)&token=([A-Za-z0-9_-]+)");

  @Mock
  private UserRepository userRepository;

  @Mock
  private EmailVerificationRepository verificationRepository;

  @Mock
  private ApplicationEventPublisher eventPublisher;

  @InjectMocks
  private EmailVerificationService emailVerificationService;

  @BeforeEach
  void configureVerificationProperties() {
    ReflectionTestUtils.setField(emailVerificationService, "frontendUrl", "https://ecordel.test");
    ReflectionTestUtils.setField(
        emailVerificationService,
        "verificationTokenTtl",
        Duration.ofHours(24)
    );
  }

  @Test
  void issueVerificationPersistsOnlyTokenHashAndPublishesVerificationLink() {
    CordelUser user = new CordelUser("reader@example.com", "encoded", "Reader");
    ReflectionTestUtils.setField(user, "id", 42L);
    when(verificationRepository.findByUserId(user.getId())).thenReturn(Optional.empty());

    emailVerificationService.issueVerification(user);

    ArgumentCaptor<EmailVerification> verificationCaptor =
        ArgumentCaptor.forClass(EmailVerification.class);
    verify(verificationRepository).saveAndFlush(verificationCaptor.capture());
    EmailVerification verification = verificationCaptor.getValue();
    ArgumentCaptor<VerificationEmailRequestedEvent> eventCaptor =
        ArgumentCaptor.forClass(VerificationEmailRequestedEvent.class);
    verify(eventPublisher).publishEvent(eventCaptor.capture());
    String verificationLink = eventCaptor.getValue().verificationLink();

    Matcher matcher = VERIFICATION_LINK_PATTERN.matcher(verificationLink);
    assertThat(matcher.find()).isTrue();
    UUID verificationId = UUID.fromString(matcher.group(1));
    String token = matcher.group(2);
    assertThat(eventCaptor.getValue().user()).isSameAs(user);
    assertThat(verification.getId()).isEqualTo(verificationId);
    assertThat(verification.getTokenHash()).isNotEqualTo(token);
    assertThat(verification.getTokenHash()).hasSize(64);
    assertThat(verification.getExpiresAt()).isAfter(Instant.now().plus(Duration.ofHours(23)));
  }

  @Test
  void resendRenewsExistingVerificationWithoutInsertingAnotherRow() {
    CordelUser user = new CordelUser("reader@example.com", "encoded", "Reader");
    ReflectionTestUtils.setField(user, "id", 42L);
    EmailVerification existing = new EmailVerification(
        UUID.randomUUID(),
        user,
        "old-token-hash",
        Instant.now().plusSeconds(10)
    );
    when(userRepository.findByUsernameIgnoreCase("reader@example.com"))
        .thenReturn(Optional.of(user));
    when(verificationRepository.findByUserId(user.getId())).thenReturn(Optional.of(existing));

    emailVerificationService.resendVerification("Reader@Example.com");

    assertThat(existing.getTokenHash()).isNotEqualTo("old-token-hash");
    assertThat(existing.getExpiresAt()).isAfter(Instant.now().plus(Duration.ofHours(23)));
    assertThat(existing.isConsumed()).isFalse();
    verify(verificationRepository).findByUserId(user.getId());
    verify(verificationRepository).saveAndFlush(existing);
    verify(eventPublisher).publishEvent(
        org.mockito.ArgumentMatchers.any(VerificationEmailRequestedEvent.class)
    );
  }

  @Test
  void validVerificationActivatesAccountAndCannotBeReused() {
    CordelUser user = new CordelUser("reader@example.com", "encoded", "Reader");
    UUID verificationId = UUID.randomUUID();
    String token = "valid-token";
    EmailVerification verification = new EmailVerification(
        verificationId,
        user,
        VerificationTokenUtil.hashToken(token),
        Instant.now().plusSeconds(60)
    );
    when(verificationRepository.findById(verificationId)).thenReturn(Optional.of(verification));

    emailVerificationService.confirmVerification(verificationId, token);

    assertThat(user.isEmailVerified()).isTrue();
    assertThat(verification.isConsumed()).isTrue();
    assertThatThrownBy(() -> emailVerificationService.confirmVerification(verificationId, token))
        .isInstanceOf(InvalidEmailVerificationException.class);
  }

  @Test
  void expiredVerificationCannotActivateAccount() {
    CordelUser user = new CordelUser("reader@example.com", "encoded", "Reader");
    UUID verificationId = UUID.randomUUID();
    EmailVerification verification = new EmailVerification(
        verificationId,
        user,
        VerificationTokenUtil.hashToken("token"),
        Instant.now().minusSeconds(1)
    );
    when(verificationRepository.findById(verificationId)).thenReturn(Optional.of(verification));

    assertThatThrownBy(
        () -> emailVerificationService.confirmVerification(verificationId, "token")
    ).isInstanceOf(InvalidEmailVerificationException.class);
    assertThat(user.isEmailVerified()).isFalse();
  }
}
