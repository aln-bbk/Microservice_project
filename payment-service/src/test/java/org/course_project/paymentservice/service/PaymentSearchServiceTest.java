package org.course_project.paymentservice.service;

import org.course_project.paymentservice.dto.PaymentResponse;
import org.course_project.paymentservice.entity.Payment;
import org.course_project.paymentservice.entity.PaymentStatus;
import org.course_project.paymentservice.mapper.PaymentMapper;
import org.course_project.paymentservice.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentSearchServiceTest {

  @Mock
  private PaymentRepository repository;

  @Mock
  private PaymentMapper mapper;

  @InjectMocks
  private PaymentSearchService service;

  private Payment payment;
  private PaymentResponse response;

  @BeforeEach
  void setUp() {
    payment = new Payment();
    payment.setId("payment-1");
    response = new PaymentResponse(
        "payment-1",
        15L,
        3L,
        PaymentStatus.SUCCESS,
        null,
        new BigDecimal("19.99")
    );
    when(mapper.toDto(payment)).thenReturn(response);
  }

  @Test
  void searchesByAllThreeFiltersAndMapsResults() {
    when(repository.findByUserIdAndOrderIdAndStatus(
        3L, 15L, PaymentStatus.SUCCESS
    )).thenReturn(List.of(payment));

    assertEquals(
        List.of(response),
        service.find(3L, 15L, PaymentStatus.SUCCESS)
    );

    verify(repository).findByUserIdAndOrderIdAndStatus(
        3L, 15L, PaymentStatus.SUCCESS
    );
    verify(mapper).toDto(payment);
  }

  @Test
  void searchesByEveryPairOfFilters() {
    when(repository.findByUserIdAndOrderId(3L, 15L))
        .thenReturn(List.of(payment));
    when(repository.findByUserIdAndStatus(3L, PaymentStatus.SUCCESS))
        .thenReturn(List.of(payment));
    when(repository.findByOrderIdAndStatus(15L, PaymentStatus.SUCCESS))
        .thenReturn(List.of(payment));

    assertEquals(List.of(response), service.find(3L, 15L, null));
    assertEquals(List.of(response), service.find(3L, null, PaymentStatus.SUCCESS));
    assertEquals(List.of(response), service.find(null, 15L, PaymentStatus.SUCCESS));

    verify(repository).findByUserIdAndOrderId(3L, 15L);
    verify(repository).findByUserIdAndStatus(3L, PaymentStatus.SUCCESS);
    verify(repository).findByOrderIdAndStatus(15L, PaymentStatus.SUCCESS);
  }

  @Test
  void searchesByEachSingleFilter() {
    when(repository.findByUserId(3L)).thenReturn(List.of(payment));
    when(repository.findByOrderId(15L)).thenReturn(List.of(payment));
    when(repository.findByStatus(PaymentStatus.SUCCESS)).thenReturn(List.of(payment));

    assertEquals(List.of(response), service.find(3L, null, null));
    assertEquals(List.of(response), service.find(null, 15L, null));
    assertEquals(List.of(response), service.find(null, null, PaymentStatus.SUCCESS));

    verify(repository).findByUserId(3L);
    verify(repository).findByOrderId(15L);
    verify(repository).findByStatus(PaymentStatus.SUCCESS);
  }

  @Test
  void returnsMappedAllPaymentsWhenNoFiltersAreProvided() {
    when(repository.findAll()).thenReturn(List.of(payment));

    assertEquals(List.of(response), service.find(null, null, null));

    verify(repository).findAll();
  }
}
