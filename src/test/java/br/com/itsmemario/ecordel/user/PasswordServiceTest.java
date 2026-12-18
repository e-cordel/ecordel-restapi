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

import br.com.itsmemario.ecordel.email.PasswordChangedEvent;
import br.com.itsmemario.ecordel.exception.BadRequestException;
import br.com.itsmemario.ecordel.exception.FormError;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordServiceTest {

  @Mock
  private PasswordEncoder passwordEncoder;

  @Mock
  private UserRepository userRepository;

  @Mock
  private ApplicationEventPublisher eventPublisher;

  @Mock
  private CordelUser user;

  @InjectMocks
  private PasswordService passwordService;

  private ListAppender<ILoggingEvent> logAppender;
  private Logger passwordLogger;

  @BeforeEach
  void attachLogAppender() {
    passwordLogger = (Logger) LoggerFactory.getLogger(PasswordService.class);
    logAppender = new ListAppender<>();
    logAppender.start();
    passwordLogger.addAppender(logAppender);
  }

  @AfterEach
  void detachLogAppender() {
    passwordLogger.detachAppender(logAppender);
  }

  @Test
  void changePasswordWithCorrectCurrentPasswordEncodesPublishesAndLogsUserId() {
    when(user.getPassword()).thenReturn("encoded-current");
    when(user.getId()).thenReturn(42L);
    when(passwordEncoder.matches("current", "encoded-current")).thenReturn(true);
    when(passwordEncoder.encode("new-password")).thenReturn("encoded-new");

    passwordService.changePassword(user, "current", "new-password");

    verify(user).updatePassword("encoded-new");
    verify(userRepository).save(user);
    ArgumentCaptor<PasswordChangedEvent> eventCaptor =
        ArgumentCaptor.forClass(PasswordChangedEvent.class);
    verify(eventPublisher).publishEvent(eventCaptor.capture());
    assertThat(eventCaptor.getValue().user()).isSameAs(user);
    assertThat(logAppender.list)
        .anySatisfy(event -> {
          String message = event.getFormattedMessage();
          assertThat(message).contains("user id 42");
          assertThat(message).doesNotContain("@");
        });
  }

  @Test
  void changePasswordWithWrongCurrentPasswordThrowsAndChangesNothing() {
    when(user.getPassword()).thenReturn("encoded-current");
    when(passwordEncoder.matches("wrong", "encoded-current")).thenReturn(false);

    assertThatThrownBy(() -> passwordService.changePassword(user, "wrong", "new-password"))
        .isInstanceOf(BadRequestException.class)
        .extracting("error")
        .isEqualTo(new FormError("currentPassword", "Senha atual incorreta"));

    verify(user, never()).updatePassword(anyString());
    verifyNoInteractions(userRepository, eventPublisher);
    assertThat(logAppender.list).isEmpty();
  }

  @Test
  void applyNewPasswordEncodesPasswordAndPublishesEventWithoutConsultingOldPassword() {
    when(passwordEncoder.encode("new-password")).thenReturn("encoded-new");

    passwordService.applyNewPassword(user, "new-password");

    verify(user).updatePassword("encoded-new");
    verify(userRepository).save(user);
    verify(eventPublisher).publishEvent(any(PasswordChangedEvent.class));
    verify(passwordEncoder, never()).matches(anyString(), anyString());
  }
}
