package br.com.itsmemario.ecordel.email;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

import br.com.itsmemario.ecordel.user.CordelUser;
import lombok.Getter;

@Entity
@Table(name = "email_verification")
@Getter
public class EmailVerification {

  @Id
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private CordelUser user;

  @Column(name = "token_hash", nullable = false, unique = true, length = 64)
  private String tokenHash;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(name = "consumed_at")
  private Instant consumedAt;

  protected EmailVerification() {
  }

  public EmailVerification(UUID id, CordelUser user, String tokenHash, Instant expiresAt) {
    this.id = id;
    this.user = user;
    this.tokenHash = tokenHash;
    this.expiresAt = expiresAt;
  }

  public boolean isExpired(Instant now) {
    return !expiresAt.isAfter(now);
  }

  public boolean isConsumed() {
    return consumedAt != null;
  }

  public void consume(Instant now) {
    consumedAt = now;
  }

  public void renew(String newTokenHash, Instant newExpiresAt) {
    tokenHash = newTokenHash;
    expiresAt = newExpiresAt;
    consumedAt = null;
  }
}
