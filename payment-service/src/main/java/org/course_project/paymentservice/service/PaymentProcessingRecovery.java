package org.course_project.paymentservice.service;

import java.time.Instant;
import java.util.List;
import org.course_project.paymentservice.entity.Payment;
import org.course_project.paymentservice.entity.PaymentStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PaymentProcessingRecovery {

  private static final Logger logger =
      LoggerFactory.getLogger(PaymentProcessingRecovery.class);

  private final MongoTemplate mongoTemplate;
  private final PaymentProcessingService processingService;

  public PaymentProcessingRecovery(
      MongoTemplate mongoTemplate,
      PaymentProcessingService processingService) {
    this.mongoTemplate = mongoTemplate;
    this.processingService = processingService;
  }

  @Scheduled(fixedDelayString = "${app.payment.processing-recovery-delay:15000}")
  public void recoverStalePayments() {
    try {
      Instant staleBefore = Instant.now().minus(PaymentProcessingService.CLAIM_LEASE);
      Query exhausted = stalePendingPayments(staleBefore)
          .addCriteria(Criteria.where("processingAttempts")
              .gte(PaymentProcessingService.MAX_ATTEMPTS));
      var failed = mongoTemplate.updateMulti(
          exhausted,
          new Update()
              .set("status", PaymentStatus.FAILED)
              .set("eventPublished", false)
              .unset("processingClaimedAt")
              .unset("processingClaimToken"),
          Payment.class
      );
      if (failed.getModifiedCount() > 0) {
        logger.error(
            "Marked {} stale payment(s) FAILED after reaching the processing attempt limit",
            failed.getModifiedCount()
        );
      }

      Query retryable = stalePendingPayments(staleBefore)
          .addCriteria(Criteria.where("processingAttempts")
              .lt(PaymentProcessingService.MAX_ATTEMPTS));
      retryable.limit(100);
      List<Payment> payments = mongoTemplate.find(retryable, Payment.class);
      for (Payment payment : payments) {
        processingService.process(payment.getId());
      }
    } catch (RuntimeException exception) {
      logger.error("Could not recover stale PENDING payments", exception);
    }
  }

  private Query stalePendingPayments(Instant staleBefore) {
    return new Query(new Criteria().andOperator(
        Criteria.where("status").is(PaymentStatus.PENDING),
        new Criteria().orOperator(
            Criteria.where("processingClaimedAt").lt(staleBefore),
            new Criteria().andOperator(
                new Criteria().orOperator(
                    Criteria.where("processingClaimedAt").exists(false),
                    Criteria.where("processingClaimedAt").is(null)
                ),
                Criteria.where("timestamp").lt(staleBefore)
            )
        )
    ));
  }
}
