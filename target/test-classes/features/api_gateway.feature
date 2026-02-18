Feature: API Gateway routing

  Scenario: Route to orders service
    When I request "orders" resource "health"
    Then the gateway responds with status 200
    And the response contains service "orders"

  Scenario: Unknown service returns 404
    When I request "unknown" resource "health"
    Then the gateway responds with status 404

  Scenario: Missing API key returns 401
    When I request "orders" resource "health" without credentials
    Then the gateway responds with status 401
