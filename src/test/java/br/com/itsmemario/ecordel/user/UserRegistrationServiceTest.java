package br.com.itsmemario.ecordel.user;

import br.com.itsmemario.ecordel.email.EmailAlreadyRegisteredException;
import br.com.itsmemario.ecordel.email.EmailVerificationService;
import br.com.itsmemario.ecordel.security.CordelAuthority;
import br.com.itsmemario.ecordel.security.CordelAuthorityRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserRegistrationServiceTest {

  @Mock
  private UserRepository userRepository;

  @Mock
  private CordelAuthorityRepository authorityRepository;

  @Mock
  private EmailVerificationService emailVerificationService;

  @Mock
  private PasswordEncoder passwordEncoder;

  @InjectMocks
  private UserRegistrationService registrationService;

  @Test
  void registrationCreatesPendingCommonUserAndRequestsEmailVerification() {
    RegistrationRequest request = new RegistrationRequest();
    request.setName("Reader");
    request.setEmail("Reader@Example.com");
    request.setPassword("secure-password");
    when(emailVerificationService.normalizeEmail("Reader@Example.com"))
        .thenReturn("reader@example.com");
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
    assertThat(user.isEmailVerified()).isFalse();
    assertThat(user.isEnabled()).isFalse();
    assertThat(user.getAuthorityNames()).containsExactly(CordelAuthority.COMMON_USER);
    verify(emailVerificationService).issueVerification(user);
  }

  @Test
  void registrationRejectsAnExistingEmailWithoutSendingAnotherVerification() {
    RegistrationRequest request = new RegistrationRequest();
    request.setName("Reader");
    request.setEmail("Reader@Example.com");
    request.setPassword("secure-password");
    when(emailVerificationService.normalizeEmail("Reader@Example.com"))
        .thenReturn("reader@example.com");
    when(userRepository.findByUsernameIgnoreCase("reader@example.com"))
        .thenReturn(Optional.of(new CordelUser("reader@example.com", "encoded")));

    assertThatThrownBy(() -> registrationService.register(request))
        .isInstanceOf(EmailAlreadyRegisteredException.class);
    verify(emailVerificationService, never()).issueVerification(
        org.mockito.ArgumentMatchers.any(CordelUser.class)
    );
  }
}
