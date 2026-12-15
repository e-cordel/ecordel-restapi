package br.com.itsmemario.ecordel.email;

public class EmailAlreadyRegisteredException extends RuntimeException {

  public EmailAlreadyRegisteredException() {
    super("Email is already registered");
  }
}
