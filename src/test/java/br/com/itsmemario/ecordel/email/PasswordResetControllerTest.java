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

import br.com.itsmemario.ecordel.AbstractIntegrationTest;
import br.com.itsmemario.ecordel.security.TokenDto;
import br.com.itsmemario.ecordel.user.CordelUser;
import br.com.itsmemario.ecordel.user.UserRepository;
import br.com.itsmemario.ecordel.user.UserVerificationRepository;
import br.com.itsmemario.ecordel.user.UserVerificationType;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.Duration;
import java.util.Properties;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PasswordResetControllerTest extends AbstractIntegrationTest {

    private static final Pattern RESET_LINK_PATTERN =
            Pattern.compile("resetId=([0-9a-f-]+)&token=([A-Za-z0-9_-]+)");
    private static final String OLD_PASSWORD = "old-secure-password";

    @Autowired
    UserRepository repository;

    @Autowired
    UserVerificationRepository userVerificationRepository;

    @MockitoBean
    org.springframework.mail.javamail.JavaMailSender mailSender;

    @BeforeEach
    void resetMailSender() {
        clearInvocations(mailSender);
        when(mailSender.createMimeMessage())
                .thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
    }

    @AfterEach
    void tearDown() {
        userVerificationRepository.deleteAll();
        repository.deleteAll();
    }

    private CordelUser seedUser(boolean emailVerified) {
        CordelUser user = new CordelUser(
                "reader@example.com",
                new BCryptPasswordEncoder().encode(OLD_PASSWORD),
                "Reader"
        );
        user.setEmailVerified(emailVerified);
        return repository.save(user);
    }

    private PasswordResetRequest resetRequest(String email) {
        PasswordResetRequest request = new PasswordResetRequest();
        request.setEmail(email);
        return request;
    }

    private record ResetLink(UUID resetId, String token) {
    }

    private ResetLink requestResetAndCaptureLink() throws Exception {
        ResponseEntity<Void> requested = restTemplate.postForEntity(
                apiUrl("/password-resets"),
                resetRequest("reader@example.com"),
                Void.class
        );
        assertThat(requested.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);

        ArgumentCaptor<MimeMessage> mailCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> verify(mailSender).send(mailCaptor.capture()));
        Matcher matcher = RESET_LINK_PATTERN.matcher(mailCaptor.getValue().getContent().toString());
        assertThat(matcher.find()).isTrue();
        return new ResetLink(UUID.fromString(matcher.group(1)), matcher.group(2));
    }

    private ResponseEntity<Void> confirmReset(UUID resetId, String token, String newPassword) {
        ConfirmPasswordResetRequest confirmation = new ConfirmPasswordResetRequest();
        confirmation.setToken(token);
        confirmation.setNewPassword(newPassword);
        return restTemplate.exchange(
                apiUrl("/password-resets/" + resetId),
                HttpMethod.PUT,
                new HttpEntity<>(confirmation),
                Void.class
        );
    }

    @Test
    void fullRecoveryFlowChangesPasswordAndSendsBothNotifications() throws Exception {
        seedUser(true);
        ResetLink link = requestResetAndCaptureLink();

        ResponseEntity<Void> reset = confirmReset(
                link.resetId(),
                link.token(),
                "new-secure-password"
        );
        assertThat(reset.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(login("reader@example.com", OLD_PASSWORD)).isNull();
        TokenDto tokenDto = login("reader@example.com", "new-secure-password");
        assertThat(tokenDto).isNotNull();

        ResponseEntity<Void> replay = confirmReset(
                link.resetId(),
                link.token(),
                "new-secure-password"
        );
        assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> verify(mailSender, times(2)).send(any(MimeMessage.class)));
        ArgumentCaptor<MimeMessage> allMails = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(2)).send(allMails.capture());
        assertThat(allMails.getAllValues().get(1).getSubject())
                .isEqualTo("Sua senha foi alterada - e-cordel");
    }

    @Test
    void unknownEmailIsAcceptedSilentlyWithoutSendingMail() {
        ResponseEntity<Void> response = restTemplate.postForEntity(
                apiUrl("/password-resets"),
                resetRequest("ghost@example.com"),
                Void.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void unverifiedAccountIsAcceptedSilentlyWithoutSendingMail() {
        seedUser(false);

        ResponseEntity<Void> response = restTemplate.postForEntity(
                apiUrl("/password-resets"),
                resetRequest("reader@example.com"),
                Void.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void unknownResetIdReturnsBadRequestWithoutSendingNotification() {
        seedUser(true);

        ResponseEntity<Void> response = confirmReset(
                UUID.randomUUID(),
                "any-token",
                "new-secure-password"
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(login("reader@example.com", OLD_PASSWORD)).isNotNull();
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void wrongTokenReturnsBadRequestWithoutChangingPassword() throws Exception {
        seedUser(true);
        ResetLink link = requestResetAndCaptureLink();

        ResponseEntity<Void> response = confirmReset(
                link.resetId(),
                "wrong-" + link.token(),
                "new-secure-password"
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(login("reader@example.com", OLD_PASSWORD)).isNotNull();
        verify(mailSender, times(1)).send(any(MimeMessage.class));
    }

    @Test
    void weakPasswordIsRejectedAndResetIsNotConsumed() throws Exception {
        CordelUser user = seedUser(true);
        ResetLink link = requestResetAndCaptureLink();

        ResponseEntity<Void> response = confirmReset(
                link.resetId(),
                link.token(),
                "short"
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(userVerificationRepository
                .findByUserIdAndType(user.getId(), UserVerificationType.PASSWORD_RESET)
                .orElseThrow().isConsumed())
                .isFalse();
        assertThat(login("reader@example.com", OLD_PASSWORD)).isNotNull();
    }
}
