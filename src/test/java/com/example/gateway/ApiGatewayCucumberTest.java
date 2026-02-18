package com.example.gateway;

import io.cucumber.core.cli.Main;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.mockito.InjectMock;
import jakarta.inject.Inject;
import org.apache.camel.CamelContext;
import org.apache.camel.Exchange;
import org.apache.camel.component.mock.MockEndpoint;
import org.jboss.logging.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;

@QuarkusTest
public class ApiGatewayCucumberTest {
  private static final Logger LOG = Logger.getLogger(ApiGatewayCucumberTest.class);

  @Inject
  CamelContext camelContext;

  @InjectMock
  ServiceRegistry serviceRegistry;

  @BeforeEach
  void configureMocks() throws Exception {
    Mockito.when(serviceRegistry.endpointFor("orders")).thenReturn("mock:orders");
    Mockito.when(serviceRegistry.endpointFor("catalog")).thenReturn("mock:catalog");

    configureMockEndpoint("mock:orders", "orders", "Mock orders response");
    configureMockEndpoint("mock:catalog", "catalog", "Mock catalog response");
  }

  @Test
  void runsCucumberFeatures() {
    LOG.info("Starting Cucumber feature execution.");
    String[] args = new String[] {
        "--glue", "com.example.gateway.steps",
        "classpath:features"
    };

    byte exitStatus = Main.run(args, Thread.currentThread().getContextClassLoader());
    LOG.infof("Cucumber finished with exit status: %d", exitStatus);
    assertEquals(0, exitStatus, "Cucumber scenarios failed");
  }

  private void configureMockEndpoint(String uri, String service, String message) throws Exception {
    MockEndpoint endpoint = MockEndpoint.resolve(camelContext, uri);
    endpoint.reset();
    endpoint.whenAnyExchangeReceived(exchange -> {
      String resource = exchange.getMessage().getHeader("resource", String.class);
      String requestId = exchange.getExchangeId();
      String json = String.format(
          "{\"service\":\"%s\",\"resource\":\"%s\",\"requestId\":\"%s\",\"message\":\"%s\"}",
          service,
          resource,
          requestId,
          message
      );
      exchange.getMessage().setBody(json);
      exchange.getMessage().setHeader(Exchange.CONTENT_TYPE, "application/json");
    });
  }
}
