package br.com.itsmemario.ecordel.user;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.itsmemario.ecordel.email.EmailAlreadyRegisteredException;
import br.com.itsmemario.ecordel.email.EmailVerification;
import br.com.itsmemario.ecordel.email.EmailVerificationRepository;
import br.com.itsmemario.ecordel.email.InvalidEmailVerificationException;
import br.com.itsmemario.ecordel.email.VerificationEmailRequestedEvent;
import br.com.itsmemario.ecordel.security.CordelAuthority;
import br.com.itsmemario.ecordel.security.CordelAuthorityRepository;

@Service
@RequiredArgsConstructor
public class UserRegistrationService {

  private static final SecureRandom SECURE_RANDOM = new SecureRandom();

  private final UserRepository userRepository;
  private final CordelAuthorityRepository authorityRepository;
  private final EmailVerificationRepository verificationRepository;
  private final PasswordEncoder passwordEncoder;
  private final ApplicationEventPublisher eventPublisher;

  @Value("${registration.frontend-url}")
  private String frontendUrl;

  @Value("${registration.verification-token-ttl}")
  private Duration verificationTokenTtl;

  @Value("${registration.mail-from}")
  private String mailFrom;

  @Transactional
  public void register(RegistrationRequest request) {
    String email = normalizeEmail(request.getEmail());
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
    issueVerification(user);
  }

  @Transactional
  public void resendVerification(String emailAddress) {
    userRepository.findByUsernameIgnoreCase(normalizeEmail(emailAddress))
        .filter(user -> !user.isEmailVerified())
        .ifPresent(this::issueVerification);
  }

  @Transactional(readOnly = true)
  public boolean isRegistered(String emailAddress) {
    return userRepository.findByUsernameIgnoreCase(normalizeEmail(emailAddress)).isPresent();
  }

  @Transactional
  public void confirmVerification(UUID verificationId, String token) {
    EmailVerification verification = verificationRepository.findById(verificationId)
        .orElseThrow(InvalidEmailVerificationException::new);
    String submittedTokenHash = hashToken(token);
    if (verification.isConsumed()
        || verification.isExpired(Instant.now())
        || !MessageDigest.isEqual(
            verification.getTokenHash().getBytes(StandardCharsets.US_ASCII),
            submittedTokenHash.getBytes(StandardCharsets.US_ASCII))) {
      throw new InvalidEmailVerificationException();
    }

    verification.getUser().setEmailVerified(true);
    verification.consume(Instant.now());
  }

  private void issueVerification(CordelUser user) {
    String token = createToken();
    String tokenHash = hashToken(token);
    Instant expiresAt = Instant.now().plus(verificationTokenTtl);
    EmailVerification verification = verificationRepository.findByUserId(user.getId())
        .map(existing -> {
          existing.renew(tokenHash, expiresAt);
          return existing;
        })
        .orElseGet(() -> new EmailVerification(UUID.randomUUID(), user, tokenHash, expiresAt));
    verificationRepository.saveAndFlush(verification);

    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(mailFrom);
    message.setTo(user.getUsername());
    message.setSubject("Confirme seu e-mail - e-cordel");
    message.setText("Olá, " + user.getName() + "!\n\n"
        + "Confirme seu endereço de e-mail acessando o link abaixo:\n"
        + buildVerificationLink(verification.getId(), token) + "\n\n"
        + "Este link tem validade limitada. Se você não solicitou o cadastro, ignore esta mensagem.");
    eventPublisher.publishEvent(new VerificationEmailRequestedEvent(message));
  }

  private String buildVerificationLink(UUID verificationId, String token) {
    String baseUrl = frontendUrl.replaceAll("/+$", "");
    return baseUrl + "/verify-email#verificationId=" + verificationId + "&token=" + token;
  }

  private String createToken() {
    byte[] tokenBytes = new byte[32];
    SECURE_RANDOM.nextBytes(tokenBytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
  }

  private String hashToken(String token) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256")
          .digest(token.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 is unavailable", exception);
    }
  }

  private String normalizeEmail(String emailAddress) {
    return emailAddress.trim().toLowerCase(Locale.ROOT);
  }
}
