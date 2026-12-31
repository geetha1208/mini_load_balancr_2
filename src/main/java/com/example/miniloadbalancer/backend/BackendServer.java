package com.example.miniloadbalancer.backend;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "backend_servers", uniqueConstraints = {
        @UniqueConstraint(name = "uk_backend_name", columnNames = "name"),
        @UniqueConstraint(name = "uk_backend_base_url", columnNames = "base_url")
})
public class BackendServer {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(name = "base_url", nullable = false, length = 2048)
    private String baseUrl;

    @Column(nullable = false)
    private boolean healthy;

    @Column(name = "successful_requests", nullable = false)
    private long successfulRequests;

    @Column(name = "failed_requests", nullable = false)
    private long failedRequests;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected BackendServer() {
    }

    public BackendServer(String name, String baseUrl) {
        this.name = name;
        this.baseUrl = baseUrl;
        this.healthy = false;
        this.successfulRequests = 0;
        this.failedRequests = 0;
    }

    @PrePersist
    void initialize() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public boolean isHealthy() {
        return healthy;
    }

    public long getSuccessfulRequests() {
        return successfulRequests;
    }

    public long getFailedRequests() {
        return failedRequests;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
