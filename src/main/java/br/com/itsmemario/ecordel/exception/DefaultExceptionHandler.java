/*
 * Copyright 2020 Projeto e-cordel (http://ecordel.com.br)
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

package br.com.itsmemario.ecordel.exception;

import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import br.com.itsmemario.ecordel.email.EmailAlreadyRegisteredException;
import br.com.itsmemario.ecordel.email.InvalidEmailVerificationException;
import br.com.itsmemario.ecordel.email.InvalidPasswordResetException;

@Slf4j
@RestControllerAdvice
@AllArgsConstructor
public class DefaultExceptionHandler {

  private MessageSource messageSource;

  @ResponseStatus(code = HttpStatus.BAD_REQUEST)
  @ExceptionHandler(MethodArgumentNotValidException.class)
  public List<FormError> handle(MethodArgumentNotValidException exception) {
    List<FieldError> fieldErrors = exception.getBindingResult().getFieldErrors();

    return fieldErrors.stream().map(err -> {
      String msg = messageSource.getMessage(err, LocaleContextHolder.getLocale());
      return new FormError(err.getField(), msg);
    }).toList();
  }

  @ExceptionHandler(BadRequestException.class)
  public ResponseEntity<FormError> handleBadRequest(BadRequestException ex) {
    return ResponseEntity.badRequest().body(ex.getError());
  }

  @ExceptionHandler(EmailAlreadyRegisteredException.class)
  public ResponseEntity<Void> handleEmailAlreadyRegistered(
      EmailAlreadyRegisteredException exception
  ) {
    return ResponseEntity.status(HttpStatus.CONFLICT).build();
  }

  @ExceptionHandler(InvalidEmailVerificationException.class)
  public ResponseEntity<Void> handleInvalidEmailVerification(
      InvalidEmailVerificationException exception
  ) {
    return ResponseEntity.badRequest().build();
  }

  @ExceptionHandler(InvalidPasswordResetException.class)
  public ResponseEntity<Void> handleInvalidPasswordReset(
      InvalidPasswordResetException exception
  ) {
    return ResponseEntity.badRequest().build();
  }

  @ExceptionHandler(RequestNotPermitted.class)
  public ResponseEntity<Void> handleBadRequest(RequestNotPermitted ex) {
    log.error("Rate limit exceeded: {}", ex.getMessage());
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
  }

  @ExceptionHandler(DownstreamException.class)
  public ResponseEntity<Void> handleDownstreamExceptions(DownstreamException ex) {
    log.error("AI review downstream failure: {}", ex.getMessage());
    return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
  }

}
