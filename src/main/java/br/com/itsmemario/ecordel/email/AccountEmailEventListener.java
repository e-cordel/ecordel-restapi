package br.com.itsmemario.ecordel.email;

import br.com.itsmemario.ecordel.user.CordelUser;
import java.nio.charset.StandardCharsets;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class AccountEmailEventListener {

  private final JavaMailSender mailSender;

  @Value("${registration.mail-from}")
  private String mailFrom;

  @Value("${registration.frontend-url}")
  private String frontendUrl;

  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void sendVerificationEmail(VerificationEmailRequestedEvent event) {
    send(event.user(), "Confirme seu e-mail - e-cordel", buildVerificationBody(event));
  }

  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void sendPasswordResetEmail(PasswordResetRequestedEvent event) {
    send(event.user(), "Redefina sua senha - e-cordel", buildPasswordResetBody(event));
  }

  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void sendPasswordChangedEmail(PasswordChangedEvent event) {
    send(event.user(), "Sua senha foi alterada - e-cordel", buildPasswordChangedBody(event));
  }

  private void send(CordelUser user, String subject, String htmlBody) {
    try {
      var message = buildMessage(user, subject, htmlBody);
      mailSender.send(message);
      log.info("Account e-mail sent successfully");
    } catch (MailException | MessagingException exception) {
      log.error("Account email delivery failed", exception);
    }
  }

  @NotNull
  private MimeMessage buildMessage(CordelUser user, String subject, String htmlBody)
      throws MessagingException {
    var message = mailSender.createMimeMessage();
    var helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
    helper.setFrom(mailFrom);
    helper.setTo(user.getUsername());
    helper.setSubject(subject);
    helper.setText(htmlBody, true);
    return message;
  }

  @NotNull
  private String buildVerificationBody(VerificationEmailRequestedEvent event) {
    return """
        <p>Olá, %s!</p>
        <p>Confirme seu endereço de e-mail clicando no botão abaixo:</p>
        <p>
          <a href="%s"
             style="display:inline-block;padding:12px 24px;background-color:#2e7d32;color:#ffffff;
                    text-decoration:none;border-radius:4px;font-family:Arial,Helvetica,sans-serif;
                    font-size:16px;">
            Confirmar e-mail
          </a>
        </p>
        <p>Este link tem validade limitada. Se você não solicitou o cadastro, ignore esta mensagem.</p>
        """
        .formatted(event.user().getName(), event.verificationLink());
  }

  @NotNull
  private String buildPasswordResetBody(PasswordResetRequestedEvent event) {
    return """
        <p>Olá, %s!</p>
        <p>Redefina sua senha clicando no botão abaixo:</p>
        <p>
          <a href="%s"
             style="display:inline-block;padding:12px 24px;background-color:#2e7d32;color:#ffffff;
                    text-decoration:none;border-radius:4px;font-family:Arial,Helvetica,sans-serif;
                    font-size:16px;">
            Redefinir senha
          </a>
        </p>
        <p>Este link tem validade limitada. Se você não solicitou essa alteração, ignore esta mensagem.</p>
        """
        .formatted(event.user().getName(), event.resetLink());
  }

  @NotNull
  private String buildPasswordChangedBody(PasswordChangedEvent event) {
    String forgotPasswordUrl = frontendUrl.replaceAll("/+$", "") + "/forgot-password";
    return """
        <p>Olá, %s!</p>
        <p>Sua senha foi alterada. Se foi você, pode ignorar esta mensagem. Se não foi você,
        redefina sua senha imediatamente.</p>
        <p>
          <a href="%s"
             style="display:inline-block;padding:12px 24px;background-color:#2e7d32;color:#ffffff;
                    text-decoration:none;border-radius:4px;font-family:Arial,Helvetica,sans-serif;
                    font-size:16px;">
            Redefinir senha
          </a>
        </p>
        """
        .formatted(event.user().getName(), forgotPasswordUrl);
  }
}
