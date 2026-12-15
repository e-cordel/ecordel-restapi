package br.com.itsmemario.ecordel.security;

public class InvalidEmailVerificationException extends RuntimeException {

  public InvalidEmailVerificationException() {
    super("Invalid or expired email verification");
  }
}
