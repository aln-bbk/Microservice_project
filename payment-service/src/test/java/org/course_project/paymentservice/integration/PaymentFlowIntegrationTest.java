package org.course_project.paymentservice.integration;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.bson.Document;
import org.course_project.paymentservice.dto.PaymentCreateRequest;
import org.course_project.paymentservice.entity.PaymentStatus;
import org.course_project.paymentservice.repository.PaymentRepository;
import org.course_project.paymentservice.service.PaymentService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;

/**
 * End-to-end Payment Service integration test:
 * MongoDB persistence + WireMock random-number API + Kafka event publication.
 */
@SpringBootTest
class PaymentFlowIntegrationTest {

  private static final MongoDBContainer MONGO =
      new MongoDBContainer(DockerImageName.parse("mongo:7.0"));
  private static final KafkaContainer KAFKA =
      new KafkaContainer(DockerImageName.parse("apache/kafka-native:3.8.0"));
  private static final WireMockServer RANDOM_API =
      new WireMockServer(WireMockConfiguration.options().dynamicPort());

  static {
    MONGO.start();
    KAFKA.start();
    RANDOM_API.start();
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.mongodb.uri", MONGO::getReplicaSetUrl);
    registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    registry.add("app.random-number.url",
        () -> RANDOM_API.baseUrl()
            + "/api/v1.0/random?min=0&max=100000&count=1");
    registry.add("app.order-service.url", RANDOM_API::baseUrl);
    registry.add("app.jwt.issuer", () -> "https://auth.example.com");
    registry.add("app.jwt.jwk-set-uri",
        () -> RANDOM_API.baseUrl() + "/.well-known/jwks.json");
  }

  @Autowired
  private PaymentService paymentService;

  @Autowired
  private PaymentRepository paymentRepository;

  @BeforeEach
  void cleanAndStub() {
    paymentRepository.deleteAll();
    RANDOM_API.resetAll();
    RANDOM_API.stubFor(get(urlPathEqualTo("/api/v1.0/random"))
        .withQueryParam("min", equalTo("0"))
        .withQueryParam("max", equalTo("100000"))
        .withQueryParam("count", equalTo("1"))
        .willReturn(okJson("[2]")));
  }

  @Test
  void persistsPaymentProcessesRandomResultAndPublishesKafkaEvent() throws Exception {
    var accepted = paymentService.create(
        new PaymentCreateRequest(105L, new java.math.BigDecimal("19.99")),
        42L);

    assertEquals(PaymentStatus.PENDING, accepted.status());
    assertNotNull(accepted.id());

    // Wait for the @Async processing method to finish and persist SUCCESS.
    var deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
    var processed = paymentRepository.findById(accepted.id()).orElseThrow();
    while (processed.getStatus() == PaymentStatus.PENDING
        && System.nanoTime() < deadline) {
      Thread.sleep(100);
      processed = paymentRepository.findById(accepted.id()).orElseThrow();
    }
    assertEquals(PaymentStatus.SUCCESS, processed.getStatus());
    RANDOM_API.verify(1, getRequestedFor(urlPathEqualTo("/api/v1.0/random")));

    // Consume the event from the real Testcontainers Kafka broker.
    var props = Map.<String, Object>of(
        ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
        ConsumerConfig.GROUP_ID_CONFIG, "payment-it-" + UUID.randomUUID(),
        ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
        ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
        ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class
    );
    try (var consumer = new KafkaConsumer<String, String>(props)) {
      consumer.subscribe(java.util.List.of("CREATE_PAYMENT"));
      var eventDeadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
      boolean received = false;
      while (!received && System.nanoTime() < eventDeadline) {
        var records = consumer.poll(Duration.ofMillis(250));
        for (var record : records) {
          Document event = Document.parse(record.value());
          if (accepted.id().equals(event.getString("paymentId"))) {
            assertEquals(105L, ((Number) event.get("orderId")).longValue());
            assertEquals(42L, ((Number) event.get("userId")).longValue());
            assertEquals("SUCCESS", event.getString("status"));
            received = true;
            break;
          }
        }
      }
      assertTrue(received, "CREATE_PAYMENT event was not published");
    }
  }

  @AfterAll
  static void stopInfrastructure() {
    RANDOM_API.stop();
    KAFKA.stop();
    MONGO.stop();
  }
}
