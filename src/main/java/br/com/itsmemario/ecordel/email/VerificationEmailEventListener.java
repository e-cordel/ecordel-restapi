package br.com.itsmemario.ecordel.email;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.MailException;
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

  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void sendVerificationEmail(VerificationEmailRequestedEvent event) {
    try {
      mailSender.send(event.message());
    } catch (MailException exception) {
      log.error("Registration email delivery failed", exception);
    }
  }
}
