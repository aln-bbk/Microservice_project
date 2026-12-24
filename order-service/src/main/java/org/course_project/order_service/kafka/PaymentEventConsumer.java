package org.course_project.order_service.kafka;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.course_project.order_service.entity.Order;
import org.course_project.order_service.entity.OrderStatus;
import org.course_project.order_service.entity.ProcessedPaymentEvent;
import org.course_project.order_service.event.CreatePaymentEvent;
import org.course_project.order_service.exception.NotFoundException;
import org.course_project.order_service.repository.OrderRepository;
import org.course_project.order_service.repository.ProcessedPaymentEventRepository;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.DltStrategy;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
    prefix = "app.kafka.consumer",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true
)
public class PaymentEventConsumer {

  private final OrderRepository orderRepository;
  private final ProcessedPaymentEventRepository processedPaymentEventRepository;


  @RetryableTopic(
      attempts = "4",
      backOff = @BackOff(delay = 2000, multiplier = 2.0),
      dltTopicSuffix = ".DLT",
      numPartitions = "3",
      replicationFactor = "1",
      exclude = {
          IllegalArgumentException.class
      },
      dltStrategy = DltStrategy.FAIL_ON_ERROR

  )

  @KafkaListener(topics = "${app.kafka.create-payment-topic:CREATE_PAYMENT}")
  @Transactional
  public void handlePaymentCreated(CreatePaymentEvent event) {
    String eventId = event.eventId() == null
          ? event.paymentId() + ":" + event.status()
          : event.eventId();

    log.info(
        "Received payment event: eventId={}, paymentId={}, orderId={}, status={}",
        eventId,
        event.paymentId(),
        event.orderId(),
        event.status()
    );

    if (processedPaymentEventRepository.existsById(eventId)) {
        log.info(
            "Payment event {} was already processed. Skipping.",
            eventId
        );
      return;
    }

    Order order = orderRepository
        .findByIdAndDeletedFalse(event.orderId())
        .orElseThrow(() -> new NotFoundException(
            "Order not found: " + event.orderId()));

    if (!order.getUserId().equals(event.userId())) {
      throw new IllegalArgumentException("Payment owner does not match order owner");
    }

    OrderStatus newStatus = switch (event.status()) {
      case "PENDING" -> OrderStatus.PROCESSING;
      case "SUCCESS" -> OrderStatus.COMPLETED;
      case "FAILED" -> OrderStatus.CANCELLED;
      default -> throw new IllegalArgumentException("Unsupported payment status: " + event.status());
    };

    order.setStatus(newStatus);
    orderRepository.save(order);
    processedPaymentEventRepository.saveAndFlush(
        new ProcessedPaymentEvent(eventId));
  }

  @DltHandler
  public void handleDlt(
      CreatePaymentEvent event,
      @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
      @Header(KafkaHeaders.EXCEPTION_MESSAGE) String errorMessage) {

    String eventId = event.eventId() == null
        ? event.paymentId() + ":" + event.status()
        : event.eventId();

    log.error(
        "Payment event moved to DLT. eventId={}, paymentId={}, orderId={}, topic={}, reason={}",
        eventId,
        event.paymentId(),
        event.orderId(),
        topic,
        errorMessage
    );
  }
}
