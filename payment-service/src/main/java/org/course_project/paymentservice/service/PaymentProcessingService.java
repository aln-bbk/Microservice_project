package org.course_project.paymentservice.service;

import org.course_project.paymentservice.entity.Payment;
import org.course_project.paymentservice.entity.PaymentStatus;
import org.course_project.paymentservice.event.CreatePaymentEvent;
import org.course_project.paymentservice.integration.RandomNumberClient;
import org.course_project.paymentservice.kafka.PaymentProducer;
import org.course_project.paymentservice.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class PaymentProcessingService {

  private static final Logger logger = LoggerFactory.getLogger(PaymentProcessingService.class);

  private final PaymentRepository repository;
  private final RandomNumberClient randomNumberClient;
  private final PaymentProducer producer;

  public PaymentProcessingService(
      PaymentRepository repository,
      RandomNumberClient randomNumberClient,
      PaymentProducer producer) {
    this.repository = repository;
    this.randomNumberClient = randomNumberClient;
    this.producer = producer;
  }

  @Async("paymentTaskExecutor")
  public void process(String paymentId) {
    Payment payment = repository.findById(paymentId).orElse(null);
    if (payment == null || payment.getStatus() != PaymentStatus.PENDING) {
      return;
    }
    try {
      payment.setStatus(PaymentStatus.fromRandomNumber(randomNumberClient.nextNumber()));
    } catch (RuntimeException exception) {
      logger.error("Could not retrieve random number for payment {}; marking it failed",
          paymentId, exception);
      payment.setStatus(PaymentStatus.FAILED);
    }
    Payment saved = repository.save(payment);
    producer.send(new CreatePaymentEvent(
        saved.getId(),
        saved.getOrderId(),
        saved.getUserId(),
        saved.getStatus()
    )).whenComplete((result, error) -> {

      if (error != null) {
        logger.error(
            "Failed to publish payment {} event to Kafka",
            saved.getId(),
            error
        );
      } else {
        logger.info(
            "Payment {} event successfully published to Kafka",
            saved.getId()
        );
      }
    });
  }
}