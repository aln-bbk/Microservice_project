package org.course_project.paymentservice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * Internal update payload. Identity and ownership are deliberately not accepted
 * from the caller; the authenticated principal remains authoritative.
 */
public record PaymentUpdateRequest(
    @NotNull @Positive Long orderId,
    @NotNull @DecimalMin(value = "0.01") @Digits(integer = 12, fraction = 2)
    BigDecimal paymentAmount
) {}
