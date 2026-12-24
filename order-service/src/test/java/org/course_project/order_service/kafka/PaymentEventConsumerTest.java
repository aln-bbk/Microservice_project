package org.course_project.order_service.kafka;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.course_project.order_service.entity.Order;
import org.course_project.order_service.entity.OrderStatus;
import org.course_project.order_service.event.CreatePaymentEvent;
import org.course_project.order_service.repository.OrderRepository;
import org.course_project.order_service.repository.ProcessedPaymentEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentEventConsumerTest {

  @Mock
  private OrderRepository orderRepository;

  @Mock
  private ProcessedPaymentEventRepository processedPaymentEventRepository;

  @InjectMocks
  private PaymentEventConsumer consumer;

  @Test
  void successfulPaymentCompletesItsOrder() {
    Order order = order(31L, 7L);
    when(orderRepository.findByIdAndDeletedFalse(31L)).thenReturn(Optional.of(order));

    consumer.handlePaymentCreated(new CreatePaymentEvent("payment-1:SUCCESS", "payment-1", 31L, 7L, "SUCCESS"));

    verify(orderRepository).save(order);
    org.junit.jupiter.api.Assertions.assertEquals(OrderStatus.COMPLETED, order.getStatus());
  }

  @Test
  void failedPaymentCancelsItsOrder() {
    Order order = order(31L, 7L);
    when(orderRepository.findByIdAndDeletedFalse(31L)).thenReturn(Optional.of(order));

    consumer.handlePaymentCreated(new CreatePaymentEvent("payment-1:FAILED", "payment-1", 31L, 7L, "FAILED"));

    org.junit.jupiter.api.Assertions.assertEquals(OrderStatus.CANCELLED, order.getStatus());
  }

  @Test
  void rejectsPaymentEventForDifferentOrderOwner() {
    Order order = order(31L, 7L);
    when(orderRepository.findByIdAndDeletedFalse(31L)).thenReturn(Optional.of(order));

    assertThrows(IllegalArgumentException.class,
        () -> consumer.handlePaymentCreated(
            new CreatePaymentEvent("payment-1:SUCCESS", "payment-1", 31L, 99L, "SUCCESS")));
  }

  @Test
  void pendingPaymentMovesOrderToProcessing() {
    Order order = order(31L, 7L);
    when(orderRepository.findByIdAndDeletedFalse(31L)).thenReturn(Optional.of(order));

    consumer.handlePaymentCreated(
        new CreatePaymentEvent("payment-1:PENDING", "payment-1", 31L, 7L, "PENDING"));

    verify(orderRepository).save(order);
    org.junit.jupiter.api.Assertions.assertEquals(OrderStatus.PROCESSING, order.getStatus());
  }

  @Test
  void duplicateEventIsIgnored() {
    when(processedPaymentEventRepository.existsById("payment-1:SUCCESS")).thenReturn(true);

    consumer.handlePaymentCreated(
        new CreatePaymentEvent("payment-1:SUCCESS", "payment-1", 31L, 7L, "SUCCESS"));

    verify(orderRepository, never()).findByIdAndDeletedFalse(org.mockito.ArgumentMatchers.anyLong());
  }

  private Order order(Long orderId, Long userId) {
    Order order = new Order();
    order.setId(orderId);
    order.setUserId(userId);
    order.setStatus(OrderStatus.CREATED);
    return order;
  }
}
