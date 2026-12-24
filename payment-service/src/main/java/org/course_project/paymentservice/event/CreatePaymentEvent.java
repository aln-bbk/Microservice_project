package org.course_project.paymentservice.event;
import org.course_project.paymentservice.entity.PaymentStatus;

public record CreatePaymentEvent(
    String eventId,
    String paymentId,
    Long orderId,
    Long userId,
    PaymentStatus status) {}
