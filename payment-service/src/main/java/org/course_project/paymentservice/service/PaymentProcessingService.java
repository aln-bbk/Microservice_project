package org.course_project.paymentservice.service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.course_project.paymentservice.entity.Payment;
import org.course_project.paymentservice.entity.PaymentStatus;
import org.course_project.paymentservice.integration.RandomNumberClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class PaymentProcessingService {

  public static final int MAX_ATTEMPTS = 5;
  public static final Duration CLAIM_LEASE = Duration.ofMinutes(2);

  private static final Logger logger = LoggerFactory.getLogger(PaymentProcessingService.class);

  private final MongoTemplate mongoTemplate;
  private final RandomNumberClient randomNumberClient;

  public PaymentProcessingService(
      MongoTemplate mongoTemplate,
      RandomNumberClient randomNumberClient) {
    this.mongoTemplate = mongoTemplate;
    this.randomNumberClient = randomNumberClient;
  }

  @Async("paymentTaskExecutor")
  public void process(String paymentId) {
    String claimToken = UUID.randomUUID().toString();
    Payment payment;
    try {
      payment = claim(paymentId, claimToken);
    } catch (RuntimeException exception) {
      logger.error("Could not claim payment {} for processing", paymentId, exception);
      return;
    }

    if (payment == null) {
      return;
    }

    PaymentStatus result;
    try {
      result = PaymentStatus.fromRandomNumber(randomNumberClient.nextNumber());
    } catch (RuntimeException exception) {
      logger.error(
          "Could not retrieve random number for payment {}",
          paymentId,
          exception
      );
      result = PaymentStatus.FAILED;
    }

    try {
      var updateResult = mongoTemplate.updateFirst(
          ownedClaim(paymentId, claimToken),
          new Update()
              .set("status", result)
              .set("eventPublished", false)
              .unset("processingClaimedAt")
              .unset("processingClaimToken"),
          Payment.class
      );
      if (updateResult.getModifiedCount() == 0) {
        logger.warn(
            "Discarding processing result for payment {} because its claim expired",
            paymentId
        );
        return;
      }

      logger.info(
          "Payment {} processed with status {}. Event is pending publication.",
          paymentId,
          result
      );
    } catch (RuntimeException exception) {
      logger.error(
          "Could not persist processing result for payment {}; it will be retried after the claim lease",
          paymentId,
          exception
      );
    }
  }

  private Payment claim(String paymentId, String claimToken) {
    Instant now = Instant.now();
    Instant staleBefore = now.minus(CLAIM_LEASE);
    Query query = new Query(new Criteria().andOperator(
        Criteria.where("_id").is(paymentId),
        Criteria.where("status").is(PaymentStatus.PENDING),
        Criteria.where("processingAttempts").lt(MAX_ATTEMPTS),
        new Criteria().orOperator(
            Criteria.where("processingClaimedAt").exists(false),
            Criteria.where("processingClaimedAt").is(null),
            Criteria.where("processingClaimedAt").lt(staleBefore)
        )
    ));

    return mongoTemplate.findAndModify(
        query,
        new Update()
            .set("processingClaimedAt", now)
            .set("processingClaimToken", claimToken)
            .inc("processingAttempts", 1),
        FindAndModifyOptions.options().returnNew(true),
        Payment.class
    );
  }

  private Query ownedClaim(String paymentId, String claimToken) {
    return new Query(new Criteria().andOperator(
        Criteria.where("_id").is(paymentId),
        Criteria.where("status").is(PaymentStatus.PENDING),
        Criteria.where("processingClaimToken").is(claimToken)
    ));
  }
}