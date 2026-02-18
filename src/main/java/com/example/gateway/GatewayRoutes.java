package com.example.gateway;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.apache.camel.Exchange;
import org.apache.camel.processor.ThrottlerRejectedExecutionException;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.model.rest.RestBindingMode;
import org.apache.camel.model.RouteDefinition;
import org.jboss.logging.Logger;

@ApplicationScoped
public class GatewayRoutes extends RouteBuilder {
  private static final Logger LOG = Logger.getLogger(GatewayRoutes.class);
  private final ServiceRegistry serviceRegistry;
  private final ApiKeyValidator apiKeyValidator;

  @Inject
  public GatewayRoutes(ServiceRegistry serviceRegistry, ApiKeyValidator apiKeyValidator) {
    this.serviceRegistry = serviceRegistry;
    this.apiKeyValidator = apiKeyValidator;
  }

  @Override
  public void configure() {
    int rateLimit = Integer.parseInt(
        getContext().resolvePropertyPlaceholders("{{gateway.rate.limit}}")
    );
    long rateWindowMs = Long.parseLong(
        getContext().resolvePropertyPlaceholders("{{gateway.rate.window.ms}}")
    );
    LOG.infof("Gateway configuration loaded (rateLimit=%d, rateWindowMs=%d).", rateLimit, rateWindowMs);

    onException(IllegalArgumentException.class)
        .handled(true)
        .process(exchange -> {
          Exception exception = exchange.getProperty(Exchange.EXCEPTION_CAUGHT, Exception.class);
          GatewayError error = new GatewayError(
              "NOT_FOUND",
              exception == null ? "Unknown service" : exception.getMessage(),
              exchange.getExchangeId()
          );
          exchange.getMessage().setBody(error);
        })
        .process(exchange -> LOG.warnf("Unsupported service request rejected: %s", exchange.getExchangeId()))
        .marshal().json()
        .setHeader(Exchange.HTTP_RESPONSE_CODE, constant(404))
        .setHeader(Exchange.CONTENT_TYPE, constant("application/json"));

    onException(UnauthorizedException.class)
        .handled(true)
        .process(exchange -> {
          Exception exception = exchange.getProperty(Exchange.EXCEPTION_CAUGHT, Exception.class);
          GatewayError error = new GatewayError(
              "UNAUTHORIZED",
              exception == null ? "Unauthorized" : exception.getMessage(),
              exchange.getExchangeId()
          );
          exchange.getMessage().setBody(error);
        })
        .process(exchange -> LOG.warnf("Unauthorized request rejected: %s", exchange.getExchangeId()))
        .marshal().json()
        .setHeader(Exchange.HTTP_RESPONSE_CODE, constant(401))
        .setHeader(Exchange.CONTENT_TYPE, constant("application/json"));

    onException(ThrottlerRejectedExecutionException.class)
        .handled(true)
        .process(exchange -> {
          GatewayError error = new GatewayError(
              "RATE_LIMITED",
              "Rate limit exceeded",
              exchange.getExchangeId()
          );
          exchange.getMessage().setBody(error);
        })
        .process(exchange -> LOG.warnf("Rate limited request rejected: %s", exchange.getExchangeId()))
        .marshal().json()
        .setHeader(Exchange.HTTP_RESPONSE_CODE, constant(429))
        .setHeader(Exchange.CONTENT_TYPE, constant("application/json"));

    onException(Exception.class)
        .handled(true)
        .process(exchange -> {
          GatewayError error = new GatewayError(
              "GATEWAY_ERROR",
              "Upstream service error",
              exchange.getExchangeId()
          );
          exchange.getMessage().setBody(error);
        })
        .process(exchange -> LOG.errorf("Gateway error for exchange %s", exchange.getExchangeId()))
        .marshal().json()
        .setHeader(Exchange.HTTP_RESPONSE_CODE, constant(502))
        .setHeader(Exchange.CONTENT_TYPE, constant("application/json"));

    restConfiguration()
        .component("platform-http")
        .bindingMode(RestBindingMode.off);

    rest("/api")
        .get("/{service}/{resource}")
          .to("direct:gateway-entry-get")
        .post("/{service}/{resource}")
          .to("direct:gateway-entry-post");

    from("direct:gateway-entry-get")
        .routeId("gateway-entry-get")
        .to("direct:gateway-entry");

    from("direct:gateway-entry-post")
        .routeId("gateway-entry-post")
        .to("direct:gateway-entry");

    from("direct:gateway-entry")
        .routeId("gateway-entry")
        .to("direct:preprocess")
        .to("direct:dispatch");

    RouteDefinition preprocess = from("direct:preprocess")
        .routeId("gateway-preprocess")
        .process(exchange -> {
          String correlationId = exchange.getMessage().getHeader("X-Correlation-Id", String.class);
          if (correlationId == null || correlationId.isBlank()) {
            correlationId = exchange.getExchangeId();
          }
          exchange.getMessage().setHeader("X-Correlation-Id", correlationId);
          String method = exchange.getMessage().getHeader(Exchange.HTTP_METHOD, String.class);
          String path = exchange.getMessage().getHeader(Exchange.HTTP_PATH, String.class);
          String service = exchange.getMessage().getHeader("service", String.class);
          String resource = exchange.getMessage().getHeader("resource", String.class);
          LOG.infof("Incoming request (%s %s) service=%s resource=%s correlationId=%s",
              method, path, service, resource, correlationId);
        })
        .setHeader("X-Request-Id", simple("${exchangeId}"))
        .setHeader("X-Gateway-Service", header("service"))
        .process(exchange -> {
          String apiKey = exchange.getMessage().getHeader("X-API-Key", String.class);
          LOG.debugf("API key present: %s", apiKey != null && !apiKey.isBlank());
          if (!apiKeyValidator.isValid(apiKey)) {
            throw new UnauthorizedException("Missing or invalid API key");
          }
        });

    if (rateLimit > 0 && rateWindowMs > 0) {
      preprocess
          .throttle(rateLimit)
          .correlationExpression(header("X-API-Key"))
          .timePeriodMillis(rateWindowMs)
          .rejectExecution(true);
    }

    from("direct:dispatch")
        .routeId("gateway-dispatch")
        .process(exchange -> {
          String service = exchange.getMessage().getHeader("service", String.class);
          String endpoint = serviceRegistry.endpointFor(service);
          if (endpoint == null) {
            throw new IllegalArgumentException("Unsupported service: " + service);
          }
          exchange.getMessage().setHeader("targetEndpoint", endpoint);
          LOG.infof("Dispatching service=%s to endpoint=%s", service, endpoint);
        })
        .toD("${header.targetEndpoint}");

    from("seda:orders")
        .routeId("orders-service")
        .process(exchange -> {
          String resource = exchange.getMessage().getHeader("resource", String.class);
          GatewayResponse response = GatewayResponse.success(
              "orders",
              resource,
              exchange.getExchangeId(),
              "Orders service response"
          );
          exchange.getMessage().setBody(response);
          LOG.infof("Orders service handled resource=%s exchange=%s", resource, exchange.getExchangeId());
        })
        .marshal().json()
        .setHeader(Exchange.CONTENT_TYPE, constant("application/json"));

    from("seda:catalog")
        .routeId("catalog-service")
        .process(exchange -> {
          String resource = exchange.getMessage().getHeader("resource", String.class);
          GatewayResponse response = GatewayResponse.success(
              "catalog",
              resource,
              exchange.getExchangeId(),
              "Catalog service response"
          );
          exchange.getMessage().setBody(response);
          LOG.infof("Catalog service handled resource=%s exchange=%s", resource, exchange.getExchangeId());
        })
        .marshal().json()
        .setHeader(Exchange.CONTENT_TYPE, constant("application/json"));
  }
}
