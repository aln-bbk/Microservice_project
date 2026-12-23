package org.course_project.order_service.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "processed_payment_events")
public class ProcessedPaymentEvent {

  @Id
  @Column(name = "payment_id", nullable = false, updatable = false)
  private String paymentId;

  @Column(name = "processed_at", nullable = false)
  private Instant processedAt;

  protected ProcessedPaymentEvent() {
  }

  public ProcessedPaymentEvent(String paymentId) {
    this.paymentId = paymentId;
    this.processedAt = Instant.now();
  }

  public String getPaymentId() {
    return paymentId;
  }

  public Instant getProcessedAt() {
    return processedAt;
  }
}