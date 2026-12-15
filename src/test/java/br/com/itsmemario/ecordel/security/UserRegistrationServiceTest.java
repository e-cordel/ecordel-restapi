package br.com.itsmemario.ecordel.security;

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
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserRegistrationServiceTest {

  private static final Pattern VERIFICATION_LINK_PATTERN =
      Pattern.compile("verificationId=([0-9a-f-]+)&token=([A-Za-z0-9_-]+)");

  @Mock
  private UserRepository userRepository;

  @Mock
  private CordelAuthorityRepository authorityRepository;

  @Mock
  private EmailVerificationRepository verificationRepository;

  @Mock
  private PasswordEncoder passwordEncoder;

  @Mock
  private JavaMailSender mailSender;

  @InjectMocks
  private UserRegistrationService registrationService;

  @BeforeEach
  void configureRegistrationProperties() {
    ReflectionTestUtils.setField(registrationService, "frontendUrl", "https://ecordel.test");
    ReflectionTestUtils.setField(
        registrationService,
        "verificationTokenTtl",
        Duration.ofHours(24)
    );
    ReflectionTestUtils.setField(registrationService, "mailFrom", "no-reply@ecordel.test");
  }

  @Test
  void registrationCreatesPendingCommonUserAndOnlyPersistsTokenHash() {
    RegistrationRequest request = new RegistrationRequest();
    request.setName("Reader");
    request.setEmail("Reader@Example.com");
    request.setPassword("secure-password");
    CordelAuthority commonUser = new CordelAuthority(CordelAuthority.COMMON_USER);
    when(userRepository.findByUsernameIgnoreCase("reader@example.com")).thenReturn(Optional.empty());
    when(authorityRepository.findByAuthority(CordelAuthority.COMMON_USER))
        .thenReturn(Optional.of(commonUser));
    when(passwordEncoder.encode("secure-password")).thenReturn("encoded-password");

    registrationService.register(request);

    ArgumentCaptor<CordelUser> userCaptor = ArgumentCaptor.forClass(CordelUser.class);
    verify(userRepository).saveAndFlush(userCaptor.capture());
    CordelUser user = userCaptor.getValue();
    assertThat(user.getUsername()).isEqualTo("reader@example.com");
    assertThat(user.getPassword()).isEqualTo("encoded-password");
    assertThat(user.getName()).isEqualTo("Reader");
    assertThat(user.isEnabled()).isFalse();
    assertThat(user.getAuthorityNames()).containsExactly(CordelAuthority.COMMON_USER);

    ArgumentCaptor<EmailVerification> verificationCaptor =
        ArgumentCaptor.forClass(EmailVerification.class);
    verify(verificationRepository).saveAndFlush(verificationCaptor.capture());
    EmailVerification verification = verificationCaptor.getValue();
    ArgumentCaptor<SimpleMailMessage> mailCaptor =
        ArgumentCaptor.forClass(SimpleMailMessage.class);
    verify(mailSender).send(mailCaptor.capture());

    Matcher matcher = VERIFICATION_LINK_PATTERN.matcher(mailCaptor.getValue().getText());
    assertThat(matcher.find()).isTrue();
    UUID verificationId = UUID.fromString(matcher.group(1));
    String token = matcher.group(2);
    assertThat(verification.getId()).isEqualTo(verificationId);
    assertThat(verification.getTokenHash()).isNotEqualTo(token);
    assertThat(verification.getTokenHash()).hasSize(64);

    when(verificationRepository.findById(verificationId)).thenReturn(Optional.of(verification));
    registrationService.confirmVerification(verificationId, token);

    assertThat(user.isEmailVerified()).isTrue();
    assertThat(verification.isConsumed()).isTrue();
    assertThatThrownBy(() -> registrationService.confirmVerification(verificationId, token))
        .isInstanceOf(InvalidEmailVerificationException.class);
  }

  @Test
  void resendRenewsExistingVerificationWithoutInsertingAnotherRow() {
    CordelUser user = new CordelUser("reader@example.com", "encoded", "Reader");
    ReflectionTestUtils.setField(user, "id", 42L);
    user.setEmailVerified(false);
    EmailVerification existing = new EmailVerification(
        UUID.randomUUID(),
        user,
        "old-token-hash",
        Instant.now().plusSeconds(10)
    );
    when(userRepository.findByUsernameIgnoreCase("reader@example.com"))
        .thenReturn(Optional.of(user));
    when(verificationRepository.findByUser_Id(user.getId())).thenReturn(Optional.of(existing));

    registrationService.resendVerification("Reader@Example.com");

    assertThat(existing.getTokenHash()).isNotEqualTo("old-token-hash");
    assertThat(existing.getExpiresAt()).isAfter(Instant.now().plus(Duration.ofHours(23)));
    assertThat(existing.isConsumed()).isFalse();
    verify(verificationRepository).findByUser_Id(user.getId());
    verify(verificationRepository).saveAndFlush(existing);
    verify(mailSender).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));
  }

  @Test
  void expiredVerificationCannotActivateAccount() {
    CordelUser user = new CordelUser("reader@example.com", "encoded", "Reader");
    user.setEmailVerified(false);
    UUID verificationId = UUID.randomUUID();
    EmailVerification verification = new EmailVerification(
        verificationId,
        user,
        "invalidated-token-hash",
        Instant.now().minusSeconds(1)
    );
    when(verificationRepository.findById(verificationId)).thenReturn(Optional.of(verification));

    assertThatThrownBy(() -> registrationService.confirmVerification(verificationId, "token"))
        .isInstanceOf(InvalidEmailVerificationException.class);
    assertThat(user.isEmailVerified()).isFalse();
  }
}
