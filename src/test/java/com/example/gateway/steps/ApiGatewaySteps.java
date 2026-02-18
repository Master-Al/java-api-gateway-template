package com.example.gateway.steps;

import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Assertions;
import org.jboss.logging.Logger;

public class ApiGatewaySteps {
  private static final String API_KEY = System.getProperty("gateway.test.api-key", "dev-key-123");
  private static final Logger LOG = Logger.getLogger(ApiGatewaySteps.class);
  private HttpResponse<String> response;

  @When("I request {string} resource {string}")
  public void iRequestResource(String service, String resource) throws Exception {
    response = sendRequest(service, resource, true);
  }

  @When("I request {string} resource {string} without credentials")
  public void iRequestResourceWithoutCredentials(String service, String resource) throws Exception {
    response = sendRequest(service, resource, false);
  }

  @Then("the gateway responds with status {int}")
  public void theGatewayRespondsWithStatus(int status) {
    Assertions.assertNotNull(response, "No HTTP response captured");
    LOG.infof("Validating response status. Expected=%d Actual=%d", status, response.statusCode());
    Assertions.assertEquals(status, response.statusCode());
  }

  @And("the response contains service {string}")
  public void theResponseContainsService(String service) {
    Assertions.assertNotNull(response, "No HTTP response captured");
    LOG.infof("Validating response contains service: %s", service);
    Assertions.assertTrue(
        response.body().contains("\"service\":\"" + service + "\""),
        "Response body did not contain expected service"
    );
  }

  private HttpResponse<String> sendRequest(String service, String resource, boolean includeApiKey) throws Exception {
    HttpClient client = HttpClient.newHttpClient();
    URI uri = URI.create("http://localhost:8081/api/" + service + "/" + resource);
    HttpRequest.Builder builder = HttpRequest.newBuilder(uri).GET();
    if (includeApiKey) {
      builder.header("X-API-Key", API_KEY);
    }
    HttpRequest request = builder.build();
    LOG.infof("Sending request to %s (apiKey=%s)", uri, includeApiKey ? "present" : "missing");
    return client.send(request, HttpResponse.BodyHandlers.ofString());
  }
}
