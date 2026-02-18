package com.example.gateway;

public record GatewayResponse(String service, String resource, String requestId, String message) {
  public static GatewayResponse success(String service, String resource, String requestId, String message) {
    return new GatewayResponse(service, resource, requestId, message);
  }
}
