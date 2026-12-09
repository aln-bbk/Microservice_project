package org.course_project.paymentservice.exception;

public class PaymentNotFoundException extends RuntimeException {
  public PaymentNotFoundException(String id) {
    super("Payment not found: " + id);
  }
}
