package org.course_project.paymentservice.event;
import org.course_project.paymentservice.entity.PaymentStatus;

public record CreatePaymentEvent(
    String paymentId,
    Long orderId,
    Long userId,
    PaymentStatus status) {}
