package com.example.gateway;

import jakarta.enterprise.context.ApplicationScoped;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

@ApplicationScoped
public class ApiKeyValidator {
  private static final Logger LOG = Logger.getLogger(ApiKeyValidator.class);
  private final Set<String> apiKeys;

  public ApiKeyValidator(
      @ConfigProperty(name = "gateway.auth.api-keys", defaultValue = "") String apiKeysCsv) {
    this.apiKeys = Arrays.stream(apiKeysCsv.split(","))
        .map(String::trim)
        .filter(value -> !value.isEmpty())
        .collect(Collectors.toSet());
    LOG.infof("Loaded %d API key(s) for gateway authentication.", this.apiKeys.size());
  }

  public boolean isValid(String apiKey) {
    return apiKey != null && !apiKey.isBlank() && apiKeys.contains(apiKey.trim());
  }
}
