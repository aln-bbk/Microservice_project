package org.course_project.paymentservice.service;

import java.math.BigDecimal;
import java.time.Instant;
import org.bson.Document;
import org.course_project.paymentservice.entity.PaymentStatus;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

@Service
public class PaymentCalculationService {

  private final MongoTemplate mongoTemplate;

  public PaymentCalculationService(MongoTemplate mongoTemplate) {
    this.mongoTemplate = mongoTemplate;
  }

  public BigDecimal userTotal(Long userId, Instant from, Instant to) {
    validateRange(from, to);
    return aggregate(userId, from, to);
  }

  public BigDecimal allTotal(Instant from, Instant to) {
    validateRange(from, to);
    return aggregate(null, from, to);
  }

  private BigDecimal aggregate(Long userId, Instant from, Instant to) {
    Criteria criteria = Criteria.where("status").is(PaymentStatus.SUCCESS.name())
        .and("timestamp").gte(from).lte(to);
    if (userId != null) {
      criteria.and("user_id").is(userId);
    }
    Aggregation aggregation = Aggregation.newAggregation(
        Aggregation.match(criteria),
        Aggregation.group().sum("payment_amount").as("total"));
    AggregationResults<Document> results = mongoTemplate.aggregate(
        aggregation, "payments", Document.class);
    Document result = results.getUniqueMappedResult();
    if (result == null || result.get("total") == null) {
      return BigDecimal.ZERO;
    }
    Object total = result.get("total");
    return total instanceof BigDecimal value ? value : new BigDecimal(total.toString());
  }

  private void validateRange(Instant from, Instant to) {
    if (from == null || to == null || from.isAfter(to)) {
      throw new IllegalArgumentException("Valid from and to timestamps are required");
    }
  }
}