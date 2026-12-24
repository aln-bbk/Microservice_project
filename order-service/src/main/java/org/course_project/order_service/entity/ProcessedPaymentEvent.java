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
  @Column(name = "event_id", nullable = false, updatable = false)
  private String eventId;

  @Column(name = "processed_at", nullable = false)
  private Instant processedAt;

  protected ProcessedPaymentEvent() {
  }

  public ProcessedPaymentEvent(String eventId) {
    this.eventId = eventId;
    this.processedAt = Instant.now();
  }

  public String getEventId() {
    return eventId;
  }

  public Instant getProcessedAt() {
    return processedAt;
  }
}