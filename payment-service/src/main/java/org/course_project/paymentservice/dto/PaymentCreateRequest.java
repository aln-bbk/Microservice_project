package org.course_project.paymentservice.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record PaymentCreateRequest(
    @JsonProperty("order_id")
    @NotNull @Positive
    Long orderId,

    @JsonProperty("payment_amount")
    @NotNull @DecimalMin(value = "0.01") @Digits(integer = 12, fraction = 2)
    BigDecimal paymentAmount
) {}
