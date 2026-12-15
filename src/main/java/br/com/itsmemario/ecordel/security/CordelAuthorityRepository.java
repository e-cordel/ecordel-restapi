package br.com.itsmemario.ecordel.security;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CordelAuthorityRepository extends JpaRepository<CordelAuthority, Long> {

  Optional<CordelAuthority> findByAuthority(String authority);

}
