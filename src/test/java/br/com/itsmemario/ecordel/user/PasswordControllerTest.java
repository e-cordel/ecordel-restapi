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

import br.com.itsmemario.ecordel.AbstractIntegrationTest;
import br.com.itsmemario.ecordel.security.TokenDto;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.Duration;
import java.util.Properties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PasswordControllerTest extends AbstractIntegrationTest {

    private static final String OLD_PASSWORD = "old-secure-password";
    private static final String NEW_PASSWORD = "new-secure-password";

    @Autowired
    UserRepository repository;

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
        repository.deleteAll();
    }

    private CordelUser seedVerifiedUser() {
        CordelUser user = new CordelUser(
                "reader@example.com",
                new BCryptPasswordEncoder().encode(OLD_PASSWORD),
                "Reader"
        );
        user.setEmailVerified(true);
        return repository.save(user);
    }

    private HttpHeaders bearerHeaders(TokenDto tokenDto) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(tokenDto.token());
        return headers;
    }

    private ResponseEntity<String> changePassword(TokenDto tokenDto, String currentPassword,
            String newPassword) {
        ChangePasswordRequest request = new ChangePasswordRequest();
        request.setCurrentPassword(currentPassword);
        request.setNewPassword(newPassword);
        return restTemplate.exchange(
                apiUrl("/me/password"),
                HttpMethod.PUT,
                new HttpEntity<>(request, bearerHeaders(tokenDto)),
                String.class
        );
    }

    @Test
    void changePasswordWithCorrectCurrentPasswordChangesCredentialsAndSendsNotification()
            throws Exception {
        seedVerifiedUser();
        TokenDto tokenDto = login("reader@example.com", OLD_PASSWORD);

        ResponseEntity<String> response = changePassword(tokenDto, OLD_PASSWORD, NEW_PASSWORD);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(login("reader@example.com", OLD_PASSWORD)).isNull();
        assertThat(login("reader@example.com", NEW_PASSWORD)).isNotNull();

        ArgumentCaptor<MimeMessage> mailCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> verify(mailSender).send(mailCaptor.capture()));
        assertThat(mailCaptor.getValue().getSubject())
                .isEqualTo("Sua senha foi alterada - e-cordel");
    }

    @Test
    void wrongCurrentPasswordReturns400AndChangesNothing() {
        seedVerifiedUser();
        TokenDto tokenDto = login("reader@example.com", OLD_PASSWORD);

        ResponseEntity<String> response = changePassword(tokenDto, "wrong-current", NEW_PASSWORD);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("currentPassword");
        assertThat(login("reader@example.com", OLD_PASSWORD)).isNotNull();
    }

    @Test
    void weakNewPasswordReturns400AndChangesNothing() {
        seedVerifiedUser();
        TokenDto tokenDto = login("reader@example.com", OLD_PASSWORD);

        ResponseEntity<String> response = changePassword(tokenDto, OLD_PASSWORD, "short");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(login("reader@example.com", OLD_PASSWORD)).isNotNull();
    }

    @Test
    void requestWithoutBearerTokenReturns403() {
        ChangePasswordRequest request = new ChangePasswordRequest();
        request.setCurrentPassword(OLD_PASSWORD);
        request.setNewPassword(NEW_PASSWORD);

        ResponseEntity<String> response = restTemplate.exchange(
                apiUrl("/me/password"),
                HttpMethod.PUT,
                new HttpEntity<>(request),
                String.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
