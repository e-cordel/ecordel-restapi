/*
 * Copyright 2026 Projeto e-cordel (http://ecordel.com.br)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *  http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */
package br.com.itsmemario.ecordel.user;

import br.com.itsmemario.ecordel.email.PasswordChangedEvent;
import br.com.itsmemario.ecordel.exception.BadRequestException;
import br.com.itsmemario.ecordel.exception.FormError;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordService {

  private final PasswordEncoder passwordEncoder;
  private final UserRepository userRepository;
  private final ApplicationEventPublisher eventPublisher;

  @Transactional
  public void applyNewPassword(CordelUser user, String newPassword) {
    user.updatePassword(passwordEncoder.encode(newPassword));
    // the authenticated principal may be detached (loaded outside this transaction)
    userRepository.save(user);
    eventPublisher.publishEvent(new PasswordChangedEvent(user));
  }

  @Transactional
  public void changePassword(CordelUser user, String currentPassword, String newPassword) {
    if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
      throw new BadRequestException(new FormError("currentPassword", "Senha atual incorreta"));
    }
    applyNewPassword(user, newPassword);
    log.info("Password changed via authenticated account for user id {}", user.getId());
  }
}
