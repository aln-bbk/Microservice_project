package org.course_project.paymentservice.integration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Calls the configured random-number endpoint. The property is a complete URL
 * (including query parameters), so it must be passed to uri(), not baseUrl().
 */
@Component
public class RandomNumberClient {

  private final RestClient client;
  private final String url;

  public RandomNumberClient(
      RestClient.Builder builder,
      @Value("${app.random-number.url}") String url) {

    this.client = builder.build();
    this.url = url;
  }

  public int nextNumber() {

    Integer[] result = client
        .get()
        .uri(url)
        .retrieve()
        .body(Integer[].class);

    if (result == null || result.length == 0 || result[0] == null) {
      throw new IllegalStateException("Random number API returned no number");
    }

    return result[0];
  }
}
