package org.course_project.order_service.event;

public record CreatePaymentEvent(
    String eventId,
    String paymentId,
    Long orderId,
    Long userId,
    String status
) {}
