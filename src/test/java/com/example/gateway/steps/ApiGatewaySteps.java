package com.example.gateway.steps;

import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.response.Response;
import org.junit.jupiter.api.Assertions;
import org.jboss.logging.Logger;

import static io.restassured.RestAssured.given;

public class ApiGatewaySteps {
  private static final String API_KEY = System.getProperty("gateway.test.api-key", "dev-key-123");
  private static final Logger LOG = Logger.getLogger(ApiGatewaySteps.class);
  private Response response;

  @When("I request {string} resource {string}")
  public void iRequestResource(String service, String resource) {
    response = sendRequest(service, resource, true);
  }

  @When("I request {string} resource {string} without credentials")
  public void iRequestResourceWithoutCredentials(String service, String resource) {
    response = sendRequest(service, resource, false);
  }

  @Then("the gateway responds with status {int}")
  public void theGatewayRespondsWithStatus(int status) {
    Assertions.assertNotNull(response, "No HTTP response captured");
    LOG.infof("Validating response status. Expected=%d Actual=%d", status, response.getStatusCode());
    Assertions.assertEquals(status, response.getStatusCode());
  }

  @And("the response contains service {string}")
  public void theResponseContainsService(String service) {
    Assertions.assertNotNull(response, "No HTTP response captured");
    LOG.infof("Validating response contains service: %s", service);
    String body = response.getBody().asString();
    Assertions.assertTrue(
        body.contains("\"service\":\"" + service + "\""),
        "Response body did not contain expected service"
    );
  }

  private Response sendRequest(String service, String resource, boolean includeApiKey) {
    String path = "/api/" + service + "/" + resource;
    LOG.infof("Sending request to %s (apiKey=%s)", path, includeApiKey ? "present" : "missing");
    io.restassured.specification.RequestSpecification spec = given()
        .baseUri("http://localhost")
        .port(8081);
    if (includeApiKey) {
      spec.header("X-API-Key", API_KEY);
    }
    return spec.when().get(path).andReturn();
  }
}
