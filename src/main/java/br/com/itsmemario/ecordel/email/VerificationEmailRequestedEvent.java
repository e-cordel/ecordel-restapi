package br.com.itsmemario.ecordel.email;

import org.springframework.mail.SimpleMailMessage;

public record VerificationEmailRequestedEvent(SimpleMailMessage message) {
}
