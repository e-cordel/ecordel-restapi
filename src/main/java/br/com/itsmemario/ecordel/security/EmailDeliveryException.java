package br.com.itsmemario.ecordel.security;

public class EmailDeliveryException extends RuntimeException {

  public EmailDeliveryException(Throwable cause) {
    super("Unable to deliver email", cause);
  }
}
