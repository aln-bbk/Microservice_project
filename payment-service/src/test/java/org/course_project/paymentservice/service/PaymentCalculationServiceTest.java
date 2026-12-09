package org.course_project.paymentservice.service;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentCalculationServiceTest {

  @Mock
  private MongoTemplate mongoTemplate;

  @InjectMocks
  private PaymentCalculationService service;

  private final Instant from = Instant.parse("2026-01-01T00:00:00Z");
  private final Instant to = Instant.parse("2026-02-01T00:00:00Z");

  @Test
  void rejectsMissingOrReversedDateRangesWithoutQueryingMongo() {
    assertThrows(
        IllegalArgumentException.class,
        () -> service.userTotal(1L, from, null)
    );
    assertThrows(
        IllegalArgumentException.class,
        () -> service.allTotal(null, to)
    );
    assertThrows(
        IllegalArgumentException.class,
        () -> service.allTotal(to, from)
    );

    verify(mongoTemplate, never())
        .aggregate(any(Aggregation.class), eq("payments"), eq(Document.class));
  }

  @Test
  void returnsZeroWhenAggregationContainsNoTotal() {
    AggregationResults<Document> results =
        new AggregationResults<>(List.of(), new Document());
    when(mongoTemplate.aggregate(
        any(Aggregation.class), eq("payments"), eq(Document.class)
    )).thenReturn(results);

    assertEquals(BigDecimal.ZERO, service.userTotal(2L, from, to));
    verify(mongoTemplate)
        .aggregate(any(Aggregation.class), eq("payments"), eq(Document.class));
  }

  @Test
  void returnsMongoTotalForUserAndAllSuccessfulPayments() {
    AggregationResults<Document> results = new AggregationResults<>(
        List.of(new Document("total", new BigDecimal("12.34"))),
        new Document()
    );
    when(mongoTemplate.aggregate(
        any(Aggregation.class), eq("payments"), eq(Document.class)
    )).thenReturn(results);

    assertEquals(new BigDecimal("12.34"), service.userTotal(2L, from, to));
    assertEquals(new BigDecimal("12.34"), service.allTotal(from, to));

    verify(mongoTemplate, org.mockito.Mockito.times(2))
        .aggregate(any(Aggregation.class), eq("payments"), eq(Document.class));
  }

  @Test
  void convertsNonDecimalMongoNumericTotalsToBigDecimal() {
    AggregationResults<Document> results = new AggregationResults<>(
        List.of(new Document("total", 12.5)),
        new Document()
    );
    when(mongoTemplate.aggregate(
        any(Aggregation.class), eq("payments"), eq(Document.class)
    )).thenReturn(results);

    assertEquals(new BigDecimal("12.5"), service.allTotal(from, to));
  }
}
