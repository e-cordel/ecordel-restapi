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
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserVerificationServiceTest {

  private static final Duration TTL = Duration.ofMinutes(30);

  @Mock
  private UserVerificationRepository verificationRepository;

  @InjectMocks
  private UserVerificationService userVerificationService;

  private CordelUser user() {
    CordelUser user = new CordelUser("reader@example.com", "encoded", "Reader");
    ReflectionTestUtils.setField(user, "id", 42L);
    return user;
  }

  private UserVerification verification(CordelUser user, UserVerificationType type,
      String tokenHash, Instant expiresAt) {
    return new UserVerification(UUID.randomUUID(), user, type, tokenHash, expiresAt);
  }

  @Test
  void issueCreatesRowWithTokenTypeAndPersistsOnlyHash() {
    CordelUser user = user();
    when(verificationRepository.findByUserIdAndType(42L, UserVerificationType.PASSWORD_RESET))
        .thenReturn(Optional.empty());

    UserVerificationService.IssuedVerification issued =
        userVerificationService.issue(user, UserVerificationType.PASSWORD_RESET, TTL);

    ArgumentCaptor<UserVerification> captor = ArgumentCaptor.forClass(UserVerification.class);
    verify(verificationRepository).saveAndFlush(captor.capture());
    UserVerification saved = captor.getValue();
    assertThat(saved.getType()).isEqualTo(UserVerificationType.PASSWORD_RESET);
    assertThat(saved.getUser()).isSameAs(user);
    assertThat(issued.verification()).isSameAs(saved);
    assertThat(issued.token()).isNotBlank();
    assertThat(saved.getTokenHash()).isNotEqualTo(issued.token());
    assertThat(saved.getTokenHash()).hasSize(64);
    assertThat(saved.getExpiresAt()).isAfter(Instant.now().plus(TTL.minusSeconds(1)));
    assertThat(saved.isConsumed()).isFalse();
  }

  @Test
  void issueRenewsExistingRowInsteadOfInsertingAnother() {
    CordelUser user = user();
    UserVerification existing = verification(
        user, UserVerificationType.EMAIL_VERIFICATION, "old-hash", Instant.now().plusSeconds(10));
    existing.consume(Instant.now());
    when(verificationRepository.findByUserIdAndType(42L, UserVerificationType.EMAIL_VERIFICATION))
        .thenReturn(Optional.of(existing));

    UserVerificationService.IssuedVerification issued =
        userVerificationService.issue(user, UserVerificationType.EMAIL_VERIFICATION, TTL);

    verify(verificationRepository).saveAndFlush(existing);
    assertThat(issued.verification()).isSameAs(existing);
    assertThat(existing.getTokenHash()).isNotEqualTo("old-hash");
    assertThat(existing.getTokenHash()).isEqualTo(VerificationTokenUtil.hashToken(issued.token()));
    assertThat(existing.getExpiresAt()).isAfter(Instant.now().plus(TTL.minusSeconds(1)));
    assertThat(existing.isConsumed()).isFalse();
  }

  @Test
  void requireValidReturnsMatchingUnconsumedUnexpiredRow() {
    CordelUser user = user();
    String token = "valid-token";
    UserVerification verification = verification(
        user, UserVerificationType.PASSWORD_RESET, VerificationTokenUtil.hashToken(token),
        Instant.now().plusSeconds(60));
    when(verificationRepository.findByIdAndType(
        verification.getId(), UserVerificationType.PASSWORD_RESET))
        .thenReturn(Optional.of(verification));

    assertThat(userVerificationService.requireValid(
        verification.getId(), UserVerificationType.PASSWORD_RESET, token))
        .isSameAs(verification);
  }

  @Test
  void requireValidRejectsUnknownId() {
    UUID unknownId = UUID.randomUUID();
    when(verificationRepository.findByIdAndType(unknownId, UserVerificationType.PASSWORD_RESET))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> userVerificationService.requireValid(
        unknownId, UserVerificationType.PASSWORD_RESET, "token"))
        .isInstanceOf(InvalidUserVerificationException.class);
  }

  @Test
  void requireValidRejectsRowOfAnotherType() {
    CordelUser user = user();
    String token = "valid-token";
    UserVerification verification = verification(
        user, UserVerificationType.PASSWORD_RESET, VerificationTokenUtil.hashToken(token),
        Instant.now().plusSeconds(60));
    when(verificationRepository.findByIdAndType(
        verification.getId(), UserVerificationType.EMAIL_VERIFICATION))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> userVerificationService.requireValid(
        verification.getId(), UserVerificationType.EMAIL_VERIFICATION, token))
        .isInstanceOf(InvalidUserVerificationException.class);
  }

  @Test
  void requireValidRejectsConsumedRow() {
    CordelUser user = user();
    String token = "valid-token";
    UserVerification verification = verification(
        user, UserVerificationType.PASSWORD_RESET, VerificationTokenUtil.hashToken(token),
        Instant.now().plusSeconds(60));
    verification.consume(Instant.now());
    when(verificationRepository.findByIdAndType(
        verification.getId(), UserVerificationType.PASSWORD_RESET))
        .thenReturn(Optional.of(verification));

    assertThatThrownBy(() -> userVerificationService.requireValid(
        verification.getId(), UserVerificationType.PASSWORD_RESET, token))
        .isInstanceOf(InvalidUserVerificationException.class);
  }

  @Test
  void requireValidRejectsExpiredRow() {
    CordelUser user = user();
    String token = "valid-token";
    UserVerification verification = verification(
        user, UserVerificationType.PASSWORD_RESET, VerificationTokenUtil.hashToken(token),
        Instant.now().minusSeconds(1));
    when(verificationRepository.findByIdAndType(
        verification.getId(), UserVerificationType.PASSWORD_RESET))
        .thenReturn(Optional.of(verification));

    assertThatThrownBy(() -> userVerificationService.requireValid(
        verification.getId(), UserVerificationType.PASSWORD_RESET, token))
        .isInstanceOf(InvalidUserVerificationException.class);
  }

  @Test
  void requireValidRejectsWrongToken() {
    CordelUser user = user();
    UserVerification verification = verification(
        user, UserVerificationType.PASSWORD_RESET, VerificationTokenUtil.hashToken("token"),
        Instant.now().plusSeconds(60));
    when(verificationRepository.findByIdAndType(
        verification.getId(), UserVerificationType.PASSWORD_RESET))
        .thenReturn(Optional.of(verification));

    assertThatThrownBy(() -> userVerificationService.requireValid(
        verification.getId(), UserVerificationType.PASSWORD_RESET, "other-token"))
        .isInstanceOf(InvalidUserVerificationException.class);
    assertThat(verification.isConsumed()).isFalse();
  }
}
