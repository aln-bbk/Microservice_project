package org.course_project.order_service.kafka;

import org.course_project.order_service.entity.Order;
import org.course_project.order_service.entity.OrderStatus;
import org.course_project.order_service.event.CreatePaymentEvent;
import org.course_project.order_service.exception.NotFoundException;
import org.course_project.order_service.repository.OrderRepository;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

@Component
@ConditionalOnProperty(
    prefix = "app.kafka.consumer",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true
)
public class PaymentEventConsumer {

  private final OrderRepository orderRepository;

  public PaymentEventConsumer(OrderRepository orderRepository) {
    this.orderRepository = orderRepository;
  }

  @KafkaListener(topics = "${app.kafka.create-payment-topic:CREATE_PAYMENT}")
  @Transactional
  public void handlePaymentCreated(CreatePaymentEvent event) {
    Order order = orderRepository.findByIdAndDeletedFalse(event.orderId())
        .orElseThrow(() -> new NotFoundException("Order not found: " + event.orderId()));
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
  }
}
