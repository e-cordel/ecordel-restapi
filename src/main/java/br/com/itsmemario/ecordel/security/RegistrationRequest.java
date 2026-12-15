package br.com.itsmemario.ecordel.security;

import java.nio.charset.StandardCharsets;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RegistrationRequest {

  @NotBlank
  @Size(max = 255)
  private String name;

  @NotBlank
  @Email
  @Size(max = 255)
  private String email;

  @NotBlank
  @Size(min = 8, max = 72)
  private String password;

  @AssertTrue(message = "Password must be at most 72 UTF-8 bytes")
  public boolean isPasswordWithinBcryptByteLimit() {
    return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
  }

  public void setEmail(String email) {
    this.email = email == null ? null : email.trim();
  }

}
