package br.com.itsmemario.ecordel.email;

import br.com.itsmemario.ecordel.user.CordelUser;

public record VerificationEmailRequestedEvent(CordelUser user, String verificationLink) {
}
