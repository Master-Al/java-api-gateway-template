package com.example.gateway;

import jakarta.enterprise.context.ApplicationScoped;
import java.util.Map;
import java.util.Set;
import org.jboss.logging.Logger;

@ApplicationScoped
public class ServiceRegistry {
  private static final Logger LOG = Logger.getLogger(ServiceRegistry.class);
  private final Map<String, String> serviceEndpoints = Map.of(
      "orders", "seda:orders?waitForTaskToComplete=Always",
      "catalog", "seda:catalog?waitForTaskToComplete=Always"
  );

  public ServiceRegistry() {
    LOG.infof("Registered services: %s", serviceEndpoints.keySet());
  }

  public String endpointFor(String service) {
    return serviceEndpoints.get(service);
  }

  public Set<String> services() {
    return serviceEndpoints.keySet();
  }
}
