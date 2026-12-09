package org.course_project.paymentservice.dto;
import org.course_project.paymentservice.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(
    String id,
    Long orderId,
    Long userId,
    PaymentStatus status,
    Instant timestamp,
    BigDecimal paymentAmount) {}
