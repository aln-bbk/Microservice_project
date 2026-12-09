package org.course_project.paymentservice.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.inOrder;

import java.math.BigDecimal;
import java.util.Optional;
import org.course_project.paymentservice.dto.PaymentCreateRequest;
import org.course_project.paymentservice.dto.PaymentResponse;
import org.course_project.paymentservice.entity.Payment;
import org.course_project.paymentservice.entity.PaymentStatus;
import org.course_project.paymentservice.exception.PaymentNotFoundException;
import org.course_project.paymentservice.mapper.PaymentMapper;
import org.course_project.paymentservice.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

  @Mock
  private PaymentRepository repository;

  @Mock
  private PaymentMapper mapper;

  @Mock
  private PaymentProcessingService processingService;

  @InjectMocks
  private PaymentService service;

  @Test
  void createsPendingPaymentAndSchedulesProcessing() {
    var request = new PaymentCreateRequest(12L, new BigDecimal("20.00"));
    var entity = new Payment();
    entity.setId("abc123");
    var response = new PaymentResponse(
        "abc123", 12L, 7L, PaymentStatus.PENDING, null, new BigDecimal("20.00"));

    when(mapper.toEntity(request)).thenReturn(entity);
    when(repository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
    when(mapper.toDto(entity)).thenReturn(response);

    var result = service.create(request, 7L);

    assertEquals(PaymentStatus.PENDING, entity.getStatus());
    assertEquals(7L, entity.getUserId());
    assertNotNull(entity.getTimestamp());
    var creationFlow = inOrder(repository, mapper, processingService);
    creationFlow.verify(repository).save(entity);
    creationFlow.verify(mapper).toDto(entity);
    creationFlow.verify(processingService).process("abc123");
    assertEquals(response, result);
  }

  @Test
  void getsPayment() {
    var entity = new Payment();
    entity.setId("abc");
    var response = new PaymentResponse(
        "abc", 1L, 2L, PaymentStatus.PENDING, null, BigDecimal.ONE);

    when(repository.findById("abc")).thenReturn(Optional.of(entity));
    when(mapper.toDto(entity)).thenReturn(response);

    assertEquals(response, service.get("abc"));
  }

  @Test
  void missingPaymentThrows() {
    when(repository.findById("missing")).thenReturn(Optional.empty());

    assertThrows(PaymentNotFoundException.class, () -> service.get("missing"));
  }
}