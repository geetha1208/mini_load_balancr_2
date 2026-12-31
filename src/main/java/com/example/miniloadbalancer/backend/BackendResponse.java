package com.example.miniloadbalancer.backend;

import java.time.Instant;
import java.util.UUID;

public record BackendResponse(
        UUID id,
        String name,
        String baseUrl,
        boolean healthy,
        long successfulRequests,
        long failedRequests,
        Instant createdAt) {

    static BackendResponse from(BackendServer backend) {
        return new BackendResponse(
                backend.getId(),
                backend.getName(),
                backend.getBaseUrl(),
                backend.isHealthy(),
                backend.getSuccessfulRequests(),
                backend.getFailedRequests(),
                backend.getCreatedAt());
    }
}
