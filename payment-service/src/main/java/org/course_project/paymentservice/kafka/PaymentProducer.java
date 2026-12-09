package org.course_project.paymentservice.kafka;

import java.util.concurrent.CompletableFuture;

import org.course_project.paymentservice.event.CreatePaymentEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

@Component
public class PaymentProducer {

  private final KafkaTemplate<String, Object> kafkaTemplate;
  private final String topic;

  public PaymentProducer(
      KafkaTemplate<String, Object> kafkaTemplate,
      @Value("${app.kafka.create-payment-topic}") String topic
  ) {
    this.kafkaTemplate = kafkaTemplate;
    this.topic = topic;
  }

  public CompletableFuture<SendResult<String, Object>> send(
      CreatePaymentEvent event
  ) {
    return kafkaTemplate.send(
        topic,
        event.orderId().toString(),
        event
    );
  }
}