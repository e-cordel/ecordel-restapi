package br.com.itsmemario.ecordel.email;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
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
    } catch (MailException exception) {
      log.error("Registration email delivery failed", exception);
    }
  }

  @NotNull
  private SimpleMailMessage buildMessage(VerificationEmailRequestedEvent event) {
    var message = new SimpleMailMessage();
    message.setFrom(mailFrom);
    message.setTo(event.user().getUsername());
    message.setSubject("Confirme seu e-mail - e-cordel");
    message.setText("""
        Olá, %s!

        Confirme seu endereço de e-mail acessando o link abaixo:
        %s

        Este link tem validade limitada. Se você não solicitou o cadastro, ignore esta mensagem."""
        .formatted(event.user().getName(), event.verificationLink()));
    return message;
  }
}
