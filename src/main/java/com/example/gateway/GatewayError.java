package com.example.gateway;

public record GatewayError(String code, String message, String requestId) {
}
