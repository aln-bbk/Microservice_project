package org.course_project.paymentservice.integration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.security.access.AccessDeniedException;

@Component
public class OrderOwnershipClient {

  private final RestClient client;

  public OrderOwnershipClient(
      RestClient.Builder builder,
      @Value("${app.order-service.url}") String baseUrl) {

    this.client = builder.baseUrl(baseUrl).build();
  }


  public void verifyOwner( Long orderId, Long userId, String accessToken) {

    OrderOwner response = client
        .get()
        .uri("/api/orders/{id}",orderId)
        .header(HttpHeaders.AUTHORIZATION,"Bearer " + accessToken)
        .retrieve()
        .body(OrderOwner.class);

    if(response == null || response.userId() == null
        || !response.userId().equals(userId)) {

      throw new AccessDeniedException(
          "The order does not belong to the authenticated user");
    }

  }

  private record OrderOwner(Long userId) {}
}
