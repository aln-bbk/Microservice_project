package org.course_project.paymentservice.service;

import org.course_project.paymentservice.entity.Payment;
import org.course_project.paymentservice.entity.PaymentStatus;
import org.course_project.paymentservice.event.CreatePaymentEvent;
import org.course_project.paymentservice.integration.RandomNumberClient;
import org.course_project.paymentservice.kafka.PaymentProducer;
import org.course_project.paymentservice.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentProcessingServiceTest {

  @Mock
  private PaymentRepository repository;

  @Mock
  private RandomNumberClient randomNumberClient;

  @Mock
  private PaymentProducer producer;

  @InjectMocks
  private PaymentProcessingService service;

  @Test
  void evenNumberMarksPaymentSuccessfulAndPublishesEvent() {
    Payment payment = pendingPayment();
    when(repository.findById("payment-1")).thenReturn(Optional.of(payment));
    when(randomNumberClient.nextNumber()).thenReturn(4);
    when(repository.save(payment)).thenReturn(payment);
    when(producer.send(any(CreatePaymentEvent.class)))
        .thenReturn(CompletableFuture.completedFuture(null));

    service.process("payment-1");

    verify(repository).save(payment);
    verify(producer).send(new CreatePaymentEvent(
        "payment-1", 5L, 8L, PaymentStatus.SUCCESS
    ));
  }

  @Test
  void oddNumberMarksPaymentFailedAndPublishesEvent() {
    Payment payment = pendingPayment();
    when(repository.findById("payment-1")).thenReturn(Optional.of(payment));
    when(randomNumberClient.nextNumber()).thenReturn(3);
    when(repository.save(payment)).thenReturn(payment);
    when(producer.send(any(CreatePaymentEvent.class)))
        .thenReturn(CompletableFuture.completedFuture(null));

    service.process("payment-1");

    verify(repository).save(payment);
    verify(producer).send(new CreatePaymentEvent(
        "payment-1", 5L, 8L, PaymentStatus.FAILED
    ));
  }

  @Test
  void skipsMissingPayments() {
    when(repository.findById("missing")).thenReturn(Optional.empty());

    service.process("missing");

    verifyNoInteractions(randomNumberClient, producer);
    verify(repository, never()).save(any());
  }

  @Test
  void skipsPaymentsThatAreNotPending() {
    Payment payment = pendingPayment();
    payment.setStatus(PaymentStatus.SUCCESS);
    when(repository.findById("payment-1")).thenReturn(Optional.of(payment));

    service.process("payment-1");

    verifyNoInteractions(randomNumberClient, producer);
    verify(repository, never()).save(any());
  }

  @Test
  void marksPaymentFailedWhenRandomNumberServiceThrows() {
    Payment payment = pendingPayment();
    when(repository.findById("payment-1")).thenReturn(Optional.of(payment));
    when(randomNumberClient.nextNumber())
        .thenThrow(new IllegalStateException("API unavailable"));
    when(repository.save(payment)).thenReturn(payment);
    when(producer.send(any(CreatePaymentEvent.class)))
        .thenReturn(CompletableFuture.completedFuture(null));

    service.process("payment-1");

    verify(repository).save(payment);
    verify(producer).send(new CreatePaymentEvent(
        "payment-1", 5L, 8L, PaymentStatus.FAILED
    ));
  }

  @Test
  void handlesKafkaPublicationFailureWithoutUndoingProcessedPayment() {
    Payment payment = pendingPayment();
    when(repository.findById("payment-1")).thenReturn(Optional.of(payment));
    when(randomNumberClient.nextNumber()).thenReturn(2);
    when(repository.save(payment)).thenReturn(payment);
    when(producer.send(any(CreatePaymentEvent.class)))
        .thenReturn(CompletableFuture.failedFuture(
            new IllegalStateException("Kafka unavailable")
        ));

    service.process("payment-1");

    verify(repository).save(payment);
    verify(producer).send(any(CreatePaymentEvent.class));
  }

  private Payment pendingPayment() {
    Payment payment = new Payment();
    payment.setId("payment-1");
    payment.setOrderId(5L);
    payment.setUserId(8L);
    payment.setStatus(PaymentStatus.PENDING);
    return payment;
  }
}
