package br.com.itsmemario.ecordel.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ConfirmEmailVerificationRequest {

  @NotBlank
  @Size(max = 128)
  private String token;

}
