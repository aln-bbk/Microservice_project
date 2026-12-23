package org.course_project.paymentservice.kafka;

import java.util.List;
import java.util.concurrent.TimeUnit;

import org.course_project.paymentservice.entity.Payment;
import org.course_project.paymentservice.entity.PaymentStatus;
import org.course_project.paymentservice.event.CreatePaymentEvent;
import org.course_project.paymentservice.repository.PaymentRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OutboxPublisher {

  private static final Logger logger =
      LoggerFactory.getLogger(OutboxPublisher.class);

  private final PaymentRepository repository;
  private final PaymentProducer producer;

  public OutboxPublisher(
      PaymentRepository repository,
      PaymentProducer producer) {

    this.repository = repository;
    this.producer = producer;
  }

  @Scheduled(fixedDelay = 5000)
  public void publishPendingEvents() {

    List<Payment> payments =
        repository.findByEventPublishedFalseAndStatusIn(
            List.of(
                PaymentStatus.SUCCESS,
                PaymentStatus.FAILED
            )
        );

    for (Payment payment : payments) {
      publishEvent(payment);
    }
  }

  private void publishEvent(Payment payment) {

    CreatePaymentEvent event = new CreatePaymentEvent(
        payment.getId(),
        payment.getOrderId(),
        payment.getUserId(),
        payment.getStatus()
    );

    try {

      // Wait until Kafka acknowledges the message.
      producer.send(event).get(10, TimeUnit.SECONDS);

      // Mark as published only after successful acknowledgement.
      payment.setEventPublished(true);
      repository.save(payment);

      logger.info(
          "Payment event successfully published: {}",
          payment.getId()
      );

    } catch (Exception exception) {

      logger.error(
          "Failed to publish payment event: {}. Will retry later.",
          payment.getId(),
          exception
      );
    }
  }
}