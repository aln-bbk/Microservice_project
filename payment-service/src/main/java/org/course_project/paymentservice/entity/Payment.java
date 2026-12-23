package org.course_project.paymentservice.entity;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Document(collection = "payments")
public class Payment {

  /** MongoDB stores this property in the mandatory primary-key field _id. */
  @Id
  private String id;

  @Field("order_id")
  private Long orderId;

  @Field("user_id")
  private Long userId;

  @Field("status")
  private PaymentStatus status;

  private boolean eventPublished = false;

  @Field("timestamp")
  private Instant timestamp;

  @Field(value = "payment_amount", targetType = FieldType.DECIMAL128)
  private BigDecimal paymentAmount;
}
