package org.course_project.paymentservice.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mongodb.client.result.UpdateResult;
import org.course_project.paymentservice.entity.Payment;
import org.course_project.paymentservice.entity.PaymentStatus;
import org.course_project.paymentservice.integration.RandomNumberClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

@ExtendWith(MockitoExtension.class)
class PaymentProcessingServiceTest {

  @Mock
  private MongoTemplate mongoTemplate;

  @Mock
  private RandomNumberClient randomNumberClient;

  @InjectMocks
  private PaymentProcessingService service;

  @Test
  void evenNumberMarksClaimedPaymentSuccessful() {
    Payment payment = claimedPayment();
    whenClaimReturns(payment);
    when(randomNumberClient.nextNumber()).thenReturn(4);
    when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(Payment.class)))
        .thenReturn(UpdateResult.acknowledged(1, 1L, null));

    service.process("payment-1");

    assertSavedStatus(PaymentStatus.SUCCESS);
  }

  @Test
  void oddNumberMarksClaimedPaymentFailed() {
    Payment payment = claimedPayment();
    whenClaimReturns(payment);
    when(randomNumberClient.nextNumber()).thenReturn(3);
    when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(Payment.class)))
        .thenReturn(UpdateResult.acknowledged(1, 1L, null));

    service.process("payment-1");

    assertSavedStatus(PaymentStatus.FAILED);
  }

  @Test
  void skipsPaymentWhenAtomicClaimWasNotAcquired() {
    when(mongoTemplate.findAndModify(
        any(Query.class),
        any(Update.class),
        any(FindAndModifyOptions.class),
        eq(Payment.class)
    )).thenReturn(null);

    service.process("payment-1");

    verify(randomNumberClient, never()).nextNumber();
    verify(mongoTemplate, never())
        .updateFirst(any(Query.class), any(Update.class), eq(Payment.class));
  }

  @Test
  void marksClaimedPaymentFailedWhenRandomNumberServiceThrows() {
    whenClaimReturns(claimedPayment());
    when(randomNumberClient.nextNumber())
        .thenThrow(new IllegalStateException("API unavailable"));
    when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(Payment.class)))
        .thenReturn(UpdateResult.acknowledged(1, 1L, null));

    service.process("payment-1");

    assertSavedStatus(PaymentStatus.FAILED);
  }

  @Test
  void leavesClaimForRecoveryWhenMongoCannotPersistResult() {
    whenClaimReturns(claimedPayment());
    when(randomNumberClient.nextNumber()).thenReturn(2);
    when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(Payment.class)))
        .thenThrow(new IllegalStateException("MongoDB unavailable"));

    service.process("payment-1");

    verify(mongoTemplate).updateFirst(any(Query.class), any(Update.class), eq(Payment.class));
  }

  private void whenClaimReturns(Payment payment) {
    when(mongoTemplate.findAndModify(
        any(Query.class),
        any(Update.class),
        any(FindAndModifyOptions.class),
        eq(Payment.class)
    )).thenReturn(payment);
  }

  private void assertSavedStatus(PaymentStatus expectedStatus) {
    ArgumentCaptor<Update> updateCaptor = ArgumentCaptor.forClass(Update.class);
    verify(mongoTemplate).updateFirst(
        any(Query.class),
        updateCaptor.capture(),
        eq(Payment.class)
    );
    assertEquals(
        expectedStatus,
        updateCaptor.getValue().getUpdateObject()
            .get("$set", org.bson.Document.class)
            .get("status")
    );
  }

  private Payment claimedPayment() {
    Payment payment = new Payment();
    payment.setId("payment-1");
    payment.setOrderId(5L);
    payment.setUserId(8L);
    payment.setStatus(PaymentStatus.PENDING);
    payment.setProcessingAttempts(1);
    payment.setProcessingClaimToken("claim-1");
    return payment;
  }
}
