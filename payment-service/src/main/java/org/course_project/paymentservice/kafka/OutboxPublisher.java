package org.course_project.paymentservice.kafka;

import java.time.Instant;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.course_project.paymentservice.entity.Payment;
import org.course_project.paymentservice.entity.PaymentStatus;
import org.course_project.paymentservice.event.CreatePaymentEvent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

@Component
public class OutboxPublisher {

  private static final Logger logger =
      LoggerFactory.getLogger(OutboxPublisher.class);
  private static final Duration CLAIM_LEASE = Duration.ofSeconds(60);

  private final PaymentProducer producer;
  private final MongoTemplate mongoTemplate;

  public OutboxPublisher(
      PaymentProducer producer,
      MongoTemplate mongoTemplate) {
    this.producer = producer;
    this.mongoTemplate = mongoTemplate;
  }

  @Scheduled(fixedDelay = 5000)
  public void publishPendingEvents() {
    Set<String> attemptedPaymentIds = new HashSet<>();
    Payment payment;
    while ((payment = claimNextEvent(attemptedPaymentIds)) != null) {
      attemptedPaymentIds.add(payment.getId());
      publishEvent(payment);
    }
  }

  private Payment claimNextEvent(Set<String> attemptedPaymentIds) {
    Instant now = Instant.now();
    Instant staleBefore = now.minus(CLAIM_LEASE);

    Criteria eligibleStatus = new Criteria().orOperator(
            Criteria.where("status").is(PaymentStatus.SUCCESS)
                .andOperator(
                    new Criteria().orOperator(
                        Criteria.where("event_published_status").exists(false),
                        Criteria.where("event_published_status").is(null),
                        Criteria.where("event_published_status").ne(PaymentStatus.SUCCESS)
                    )
                ),
            Criteria.where("status").is(PaymentStatus.FAILED)
                .andOperator(
                    new Criteria().orOperator(
                        Criteria.where("event_published_status").exists(false),
                        Criteria.where("event_published_status").is(null),
                        Criteria.where("event_published_status").ne(PaymentStatus.FAILED)
                    )
                )
        );
    Criteria claimAvailable = new Criteria().orOperator(
        Criteria.where("event_publishing_claimed_at").exists(false),
        Criteria.where("event_publishing_claimed_at").is(null),
        Criteria.where("event_publishing_claimed_at").lt(staleBefore)
    );
    Criteria[] criteria = new Criteria[attemptedPaymentIds.isEmpty() ? 2 : 3];
    criteria[0] = eligibleStatus;
    criteria[1] = claimAvailable;
    if (!attemptedPaymentIds.isEmpty()) {
      criteria[2] = Criteria.where("_id").nin(attemptedPaymentIds);
    }

    Query query = new Query(
        new Criteria().andOperator(criteria)
    );

    Update claim = new Update()
        .set("event_publishing_claimed_at", now);

    return mongoTemplate.findAndModify(
        query,
        claim,
        FindAndModifyOptions.options().returnNew(true),
        Payment.class
    );
  }

  private void publishEvent(Payment payment) {

    String eventId = payment.getId() + ":" + payment.getStatus();
    CreatePaymentEvent event = new CreatePaymentEvent(
        eventId,
        payment.getId(),
        payment.getOrderId(),
        payment.getUserId(),
        payment.getStatus()
    );

    try {

      // Wait until Kafka acknowledges the message.
      producer.send(event).get(10, TimeUnit.SECONDS);

      Query publishedQuery = new Query(Criteria.where("_id").is(payment.getId())
          .and("status").is(payment.getStatus())
          .and("eventPublished").is(false)
          .and("event_publishing_claimed_at")
          .is(payment.getEventPublishingClaimedAt()));
      var updateResult = mongoTemplate.updateFirst(
          publishedQuery,
          new Update()
              .set("eventPublished", true)
              .set("event_published_status", payment.getStatus())
              .unset("event_publishing_claimed_at"),
          Payment.class
      );

      if (updateResult.getModifiedCount() > 0) {
        logger.info("Payment event successfully published: {}", eventId);
      } else {
        logger.warn(
            "Kafka acknowledged payment event {}, but its outbox claim was no longer current",
            eventId
        );
      }

    } catch (Exception exception) {
      try {
        mongoTemplate.updateFirst(
            new Query(Criteria.where("_id").is(payment.getId())
                .and("status").is(payment.getStatus())
                .and("event_publishing_claimed_at")
                .is(payment.getEventPublishingClaimedAt())),
            new Update().unset("event_publishing_claimed_at"),
            Payment.class
        );
      } catch (RuntimeException releaseException) {
        exception.addSuppressed(releaseException);
      }

      logger.error(
          "Failed to publish payment event: {}. Will retry later.",
          eventId,
          exception
      );
    }
  }
}