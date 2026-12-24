package org.course_project.paymentservice.kafka;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mongodb.client.result.UpdateResult;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import org.course_project.paymentservice.entity.Payment;
import org.course_project.paymentservice.entity.PaymentStatus;
import org.course_project.paymentservice.event.CreatePaymentEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherTest {

  @Mock
  private PaymentProducer producer;

  @Mock
  private MongoTemplate mongoTemplate;

  @InjectMocks
  private OutboxPublisher publisher;

  @Test
  void publishesSuccessEventWithStableEventId() {
    assertPublished(PaymentStatus.SUCCESS);
  }

  @Test
  void publishesFailedEventWithStableEventId() {
    assertPublished(PaymentStatus.FAILED);
  }

  @Test
  void doesNotSelectPendingPayments() {
    when(mongoTemplate.findAndModify(
        any(Query.class),
        any(Update.class),
        any(FindAndModifyOptions.class),
        eq(Payment.class)
    )).thenReturn(null);

    publisher.publishPendingEvents();

    ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
    verify(mongoTemplate).findAndModify(
        query.capture(),
        any(Update.class),
        any(FindAndModifyOptions.class),
        eq(Payment.class)
    );
    String serializedQuery = query.getValue().getQueryObject().toString();
    assertTrue(serializedQuery.contains("SUCCESS"));
    assertTrue(serializedQuery.contains("FAILED"));
    assertFalse(serializedQuery.contains("PENDING"));
    verify(producer, never()).send(any(CreatePaymentEvent.class));
  }

  @Test
  void failedKafkaSendIsReleasedForRetryOnNextPollWithoutLooping() {
    Payment payment = payment(PaymentStatus.SUCCESS);
    when(mongoTemplate.findAndModify(
        any(Query.class),
        any(Update.class),
        any(FindAndModifyOptions.class),
        eq(Payment.class)
    )).thenReturn(payment, null);
    when(producer.send(any(CreatePaymentEvent.class)))
        .thenReturn(CompletableFuture.failedFuture(
            new IllegalStateException("Kafka unavailable")));
    when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(Payment.class)))
        .thenReturn(UpdateResult.acknowledged(1, 1L, null));

    publisher.publishPendingEvents();

    verify(producer).send(any(CreatePaymentEvent.class));
    verify(mongoTemplate).updateFirst(
        any(Query.class),
        any(Update.class),
        eq(Payment.class)
    );
  }

  private void assertPublished(PaymentStatus status) {
    Payment payment = payment(status);
    when(mongoTemplate.findAndModify(
        any(Query.class),
        any(Update.class),
        any(FindAndModifyOptions.class),
        eq(Payment.class)
    )).thenReturn(payment, null);
    when(producer.send(any(CreatePaymentEvent.class)))
        .thenReturn(CompletableFuture.completedFuture(null));
    when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(Payment.class)))
        .thenReturn(UpdateResult.acknowledged(1, 1L, null));

    publisher.publishPendingEvents();

    ArgumentCaptor<CreatePaymentEvent> event =
        ArgumentCaptor.forClass(CreatePaymentEvent.class);
    verify(producer).send(event.capture());
    org.junit.jupiter.api.Assertions.assertEquals(
        payment.getId() + ":" + status,
        event.getValue().eventId()
    );
    org.junit.jupiter.api.Assertions.assertEquals(status, event.getValue().status());
  }

  private Payment payment(PaymentStatus status) {
    Payment payment = new Payment();
    payment.setId("payment-1");
    payment.setOrderId(5L);
    payment.setUserId(8L);
    payment.setStatus(status);
    payment.setEventPublishingClaimedAt(Instant.now());
    return payment;
  }
}
