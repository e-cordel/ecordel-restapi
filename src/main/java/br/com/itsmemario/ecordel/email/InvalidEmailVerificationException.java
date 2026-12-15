package br.com.itsmemario.ecordel.email;

public class InvalidEmailVerificationException extends RuntimeException {

  public InvalidEmailVerificationException() {
    super("Invalid or expired email verification");
  }
}
