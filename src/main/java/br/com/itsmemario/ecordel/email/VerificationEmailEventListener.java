package br.com.itsmemario.ecordel.email;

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
public class VerificationEmailEventListener {

  private final JavaMailSender mailSender;

  @Value("${registration.mail-from}")
  private String mailFrom;

  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void sendVerificationEmail(VerificationEmailRequestedEvent event) {
    try {
      var message = buildMessage(event);
      mailSender.send(message);
      log.info("Verification e-mail sent successfuly");
    } catch (MailException | MessagingException exception) {
      log.error("Registration email delivery failed", exception);
    }
  }

  @NotNull
  private MimeMessage buildMessage(VerificationEmailRequestedEvent event) throws MessagingException {
    var message = mailSender.createMimeMessage();
    var helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
    helper.setFrom(mailFrom);
    helper.setTo(event.user().getUsername());
    helper.setSubject("Confirme seu e-mail - e-cordel");
    helper.setText(buildHtmlBody(event), true);
    return message;
  }

  @NotNull
  private String buildHtmlBody(VerificationEmailRequestedEvent event) {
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
}
