package br.com.itsmemario.ecordel.user;

import br.com.itsmemario.ecordel.email.EmailAlreadyRegisteredException;
import br.com.itsmemario.ecordel.email.EmailVerificationService;
import br.com.itsmemario.ecordel.security.CordelAuthority;
import br.com.itsmemario.ecordel.security.CordelAuthorityRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserRegistrationService {

  private final UserRepository userRepository;
  private final CordelAuthorityRepository authorityRepository;
  private final EmailVerificationService emailVerificationService;
  private final PasswordEncoder passwordEncoder;

  @Transactional
  public void register(RegistrationRequest request) {
    String email = emailVerificationService.normalizeEmail(request.getEmail());
    if (userRepository.findByUsernameIgnoreCase(email).isPresent()) {
      throw new EmailAlreadyRegisteredException();
    }

    CordelAuthority commonUser = authorityRepository.findByAuthority(CordelAuthority.COMMON_USER)
        .orElseThrow(() -> new IllegalStateException("USER authority is not configured"));
    CordelUser user = new CordelUser(
        email,
        passwordEncoder.encode(request.getPassword()),
        request.getName().trim()
    );
    user.addAuthority(commonUser);
    userRepository.saveAndFlush(user);
    log.info("New user registered.");

    emailVerificationService.issueVerification(user);
  }

  @Transactional(readOnly = true)
  public boolean isRegistered(String emailAddress) {
    return userRepository.findByUsernameIgnoreCase(
        emailVerificationService.normalizeEmail(emailAddress)
    ).isPresent();
  }

}
