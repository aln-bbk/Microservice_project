package org.course_project.order_service.event;

public record CreatePaymentEvent(
    String paymentId,
    Long orderId,
    Long userId,
    String status
) {}
