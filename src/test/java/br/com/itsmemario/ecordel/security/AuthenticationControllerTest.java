/*
 * Copyright 2021 Projeto e-cordel (http://ecordel.com.br)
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

package br.com.itsmemario.ecordel.security;

import br.com.itsmemario.ecordel.AbstractIntegrationTest;
import br.com.itsmemario.ecordel.email.ConfirmEmailVerificationRequest;
import br.com.itsmemario.ecordel.email.EmailVerificationRepository;
import br.com.itsmemario.ecordel.security.jwt.JwtTokenService;
import br.com.itsmemario.ecordel.user.CordelUser;
import br.com.itsmemario.ecordel.user.RegistrationRequest;
import br.com.itsmemario.ecordel.user.UserRepository;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.Duration;
import java.util.Properties;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

import static org.awaitility.Awaitility.await;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthenticationControllerTest extends AbstractIntegrationTest {

    private static final Pattern VERIFICATION_LINK_PATTERN =
            Pattern.compile("verificationId=([0-9a-f-]+)&token=([A-Za-z0-9_-]+)");

    @Autowired
    UserRepository repository;

    @Autowired
    EmailVerificationRepository verificationRepository;

    @Autowired
    JwtTokenService tokenService;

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
        verificationRepository.deleteAll();
        repository.deleteAll();
    }

    @Test
    void authenticateWithCorrectCredentials() {
        var test = "test";
        var pass = new BCryptPasswordEncoder().encode(test);
        var cordelUser = new CordelUser(test,pass);
        cordelUser.setEmailVerified(true);
        repository.save(cordelUser);

        var url = apiUrl("/auth");
        ResponseEntity<TokenDto> response = restTemplate.postForEntity(url, new LoginData(test, test), TokenDto.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).extracting("token").isNotNull();
    }

    @Test
    void failedAuthenticationMustReturn401() {
        var url = apiUrl("/auth");
        ResponseEntity<TokenDto> response = restTemplate.postForEntity(url, new LoginData("", ""), TokenDto.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @Sql(
            scripts = "classpath:db/data/add-users.sql",
            executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD
    )
    @Sql(
            scripts = "classpath:db/data/clean-user-authorities.sql",
            executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD
    )
    void registrationRequiresEmailVerificationBeforeLoginAndGrantsOnlyCommonUser() throws Exception {
        RegistrationRequest request = new RegistrationRequest();
        request.setName("New Reader");
        request.setEmail("reader@example.com");
        request.setPassword("secure-password");

        ResponseEntity<Void> registration = restTemplate.postForEntity(
                apiUrl("/users"),
                request,
                Void.class
        );

        assertThat(registration.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        CordelUser user = repository.findByUsername("reader@example.com").orElseThrow();
        assertThat(user.getName()).isEqualTo("New Reader");
        assertThat(user.isEmailVerified()).isFalse();
        assertThat(user.getAuthorityNames()).containsExactly(CordelAuthority.COMMON_USER);
        assertThat(login(user.getUsername(), request.getPassword())).isNull();

        org.mockito.ArgumentCaptor<MimeMessage> mailCaptor =
                org.mockito.ArgumentCaptor.forClass(MimeMessage.class);
        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> verify(mailSender).send(mailCaptor.capture()));
        Matcher matcher = VERIFICATION_LINK_PATTERN.matcher(mailCaptor.getValue().getContent().toString());
        assertThat(matcher.find()).isTrue();
        UUID verificationId = UUID.fromString(matcher.group(1));
        String token = matcher.group(2);

        ConfirmEmailVerificationRequest confirmation = new ConfirmEmailVerificationRequest();
        confirmation.setToken(token);
        ResponseEntity<Void> verified = restTemplate.exchange(
                apiUrl("/email-verifications/" + verificationId),
                HttpMethod.PUT,
                new HttpEntity<>(confirmation),
                Void.class
        );

        assertThat(verified.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(repository.findById(user.getId()).orElseThrow().isEmailVerified()).isTrue();
        TokenDto tokenDto = login(user.getUsername(), request.getPassword());
        assertThat(tokenDto).isNotNull();
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(tokenDto.token());
        ResponseEntity<Void> cordelCreation = restTemplate.exchange(
                apiUrl("/cordels"),
                HttpMethod.POST,
                new HttpEntity<>("{}", headers),
                Void.class
        );
        assertThat(cordelCreation.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        ResponseEntity<Void> cordelUpdate = restTemplate.exchange(
                apiUrl("/cordels/1"),
                HttpMethod.PUT,
                new HttpEntity<>("{}", headers),
                Void.class
        );
        assertThat(cordelUpdate.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<Void> replay = restTemplate.exchange(
                apiUrl("/email-verifications/" + verificationId),
                HttpMethod.PUT,
                new HttpEntity<>(confirmation),
                Void.class
        );
        assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    @Sql(
            scripts = "classpath:db/data/add-users.sql",
            executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD
    )
    @Sql(
            scripts = "classpath:db/data/clean-user-authorities.sql",
            executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD
    )
    void duplicateRegistrationReturnsConflictWithoutResendingVerification() {
        RegistrationRequest request = new RegistrationRequest();
        request.setName("Reader");
        request.setEmail("reader@example.com");
        request.setPassword("secure-password");

        ResponseEntity<Void> first = restTemplate.postForEntity(apiUrl("/users"), request, Void.class);
        ResponseEntity<Void> duplicate = restTemplate.postForEntity(apiUrl("/users"), request, Void.class);

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(repository.findAll().stream()
                .filter(user -> user.getUsername().equals("reader@example.com"))).hasSize(1);
        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> verify(mailSender).send(any(MimeMessage.class)));
        verify(mailSender, times(1)).send(any(MimeMessage.class));
    }
}