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
package br.com.itsmemario.ecordel.security;

import br.com.itsmemario.ecordel.user.CordelUser;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.servlet.ServletException;
import java.io.IOException;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TokenAuthenticationFilterTest {

  @Test
  void logsUserIdInsteadOfUsername() throws ServletException, IOException {
    AuthenticationService authenticationService = mock(AuthenticationService.class);
    when(authenticationService.isValidToken("token")).thenReturn(true);
    CordelUser user = new CordelUser("reader@example.com", "encoded", "Reader");
    ReflectionTestUtils.setField(user, "id", 42L);
    when(authenticationService.getUserFromToken("token")).thenReturn(Optional.of(user));

    TokenAuthenticationFilter filter = new TokenAuthenticationFilter(authenticationService);

    Logger filterLogger = (Logger) LoggerFactory.getLogger(TokenAuthenticationFilter.class);
    ListAppender<ILoggingEvent> logAppender = new ListAppender<>();
    logAppender.start();
    filterLogger.addAppender(logAppender);
    try {
      MockHttpServletRequest request = new MockHttpServletRequest();
      request.addHeader(TokenAuthenticationFilter.AUTHORIZATION, "Bearer token");
      filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
    } finally {
      filterLogger.detachAppender(logAppender);
    }

    assertThat(logAppender.list)
        .anySatisfy(event -> {
          String message = event.getFormattedMessage();
          assertThat(message).contains("42");
          assertThat(message).doesNotContain("reader@example.com");
        });
  }
}
