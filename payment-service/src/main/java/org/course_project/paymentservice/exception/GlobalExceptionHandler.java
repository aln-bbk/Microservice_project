package org.course_project.paymentservice.exception;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;


import jakarta.validation.ConstraintViolationException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.http.converter.HttpMessageNotReadableException;

import org.springframework.security.access.AccessDeniedException;

import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

  /**
   * Платеж или другой запрашиваемый объект не найден.
   */
  @ExceptionHandler(PaymentNotFoundException.class)
  public ResponseEntity<ApiError> handleEntityNotFound(
      PaymentNotFoundException exception
  ) {
    return buildResponse(
        HttpStatus.NOT_FOUND,
        exception.getMessage()
    );
  }

  /**
   * Пользователь не имеет доступа к ресурсу.
   */
  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<ApiError> handleAccessDenied(
      AccessDeniedException exception
  ) {
    return buildResponse(
        HttpStatus.FORBIDDEN,
        exception.getMessage()
    );
  }

  /**
   * Некорректные параметры запроса или бизнес-правила.
   */
  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<ApiError> handleIllegalArgument(
      IllegalArgumentException exception
  ) {
    return buildResponse(
        HttpStatus.BAD_REQUEST,
        exception.getMessage()
    );
  }

  /**
   * Ошибки валидации DTO с помощью @Valid.
   */
  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiError> handleValidation(
      MethodArgumentNotValidException exception
  ) {
    Map<String, String> errors = new HashMap<>();

    exception.getBindingResult()
        .getFieldErrors()
        .forEach(error ->
            errors.put(
                error.getField(),
                error.getDefaultMessage()
            )
        );

    ApiError response = new ApiError(
        HttpStatus.BAD_REQUEST.value(),
        "Validation failed",
        Instant.now(),
        errors
    );

    return ResponseEntity
        .status(HttpStatus.BAD_REQUEST)
        .body(response);
  }

  /**
   * Ошибки проверки параметров методов.
   */
  @ExceptionHandler(ConstraintViolationException.class)
  public ResponseEntity<ApiError> handleConstraintViolation(
      ConstraintViolationException exception
  ) {
    return buildResponse(
        HttpStatus.BAD_REQUEST,
        exception.getMessage()
    );
  }

  /**
   * Некорректный JSON или неправильный тип данных в запросе.
   */
  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ApiError> handleInvalidJson(
      HttpMessageNotReadableException exception
  ) {
    return buildResponse(
        HttpStatus.BAD_REQUEST,
        "Invalid request body"
    );
  }

  /**
   * Все остальные непредвиденные ошибки.
   */
  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiError> handleUnexpectedException(
      Exception exception
  ) {
    return buildResponse(
        HttpStatus.INTERNAL_SERVER_ERROR,
        "Internal server error"
    );
  }

  private ResponseEntity<ApiError> buildResponse(
      HttpStatus status,
      String message
  ) {
    ApiError response = new ApiError(
        status.value(),
        message,
        Instant.now(),
        Map.of()
    );

    return ResponseEntity
        .status(status)
        .body(response);
  }

  public record ApiError(
      int status,
      String message,
      Instant timestamp,
      Map<String, String> validationErrors
  ) {
  }
}