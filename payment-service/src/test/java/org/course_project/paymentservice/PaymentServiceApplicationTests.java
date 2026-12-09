package org.course_project.paymentservice;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.course_project.paymentservice.dto.PaymentCreateRequest;
import org.course_project.paymentservice.entity.PaymentStatus;
import org.course_project.paymentservice.repository.PaymentRepository;
import org.course_project.paymentservice.service.PaymentService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;
import com.github.tomakehurst.wiremock.WireMockServer;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

@SpringBootTest
@Testcontainers
class PaymentServiceApplicationTests {

  private static final MongoDBContainer MONGO =
      new MongoDBContainer(DockerImageName.parse("mongo:8.0"));
  private static final KafkaContainer KAFKA =
      new KafkaContainer(DockerImageName.parse("apache/kafka:4.1.1"));
  private static final WireMockServer RANDOM_API = new WireMockServer(options().dynamicPort());

  static {
    RANDOM_API.start();
  }

  @Container
  static final MongoDBContainer mongo = MONGO;

  @Container
  static final KafkaContainer kafka = KAFKA;

  @Autowired
  private PaymentService paymentService;

  @Autowired
  private PaymentRepository paymentRepository;

  @DynamicPropertySource
  static void registerProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.mongodb.uri", MONGO::getReplicaSetUrl);
    registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    registry.add("app.random-number.url", () -> RANDOM_API.baseUrl() + "/random");
    registry.add("app.jwt.jwk-set-uri", () -> RANDOM_API.baseUrl() + "/jwks");
    registry.add("app.jwt.issuer", () -> "https://auth.example.com");
  }

  @AfterAll
  static void stopWireMock() {
    RANDOM_API.stop();
  }

  @Test
  void persistsPaymentAndPublishesFinalStatusAfterExternalNumberResponse() {
    RANDOM_API.stubFor(get(urlPathEqualTo("/random"))
        .willReturn(aResponse()
            .withHeader("Content-Type", "application/json")
            .withBody("[42]")));

    String topic = "CREATE_PAYMENT";
    Map<String, Object> consumerProperties = new HashMap<>();
    consumerProperties.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
    consumerProperties.put(ConsumerConfig.GROUP_ID_CONFIG, "payment-test-" + UUID.randomUUID());
    consumerProperties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
    consumerProperties.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
    consumerProperties.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);

    try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(consumerProperties)) {
      consumer.subscribe(java.util.List.of(topic));

      var accepted = paymentService.create(
          new PaymentCreateRequest(123L, new BigDecimal("25.50")), 7L);

      assertEquals(PaymentStatus.PENDING, accepted.status());
      assertEquals(7L, accepted.userId());

      long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
      boolean eventReceived = false;
      while (System.nanoTime() < deadline && !eventReceived) {
        for (var record : consumer.poll(Duration.ofMillis(500)).records(topic)) {
          if (record.value().contains("\"paymentId\":\"" + accepted.id() + "\"")
              && record.value().contains("\"status\":\"SUCCESS\"")) {
            eventReceived = true;
            break;
          }
        }
      }

      assertTrue(eventReceived, "Expected final payment event in Kafka");
      var savedPayment = paymentRepository.findById(accepted.id()).orElseThrow();
      assertEquals(PaymentStatus.SUCCESS, savedPayment.getStatus());
      assertEquals(new BigDecimal("25.50"), savedPayment.getPaymentAmount());
    }
  }
}
