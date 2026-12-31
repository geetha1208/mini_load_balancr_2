package com.example.miniloadbalancer.backend;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateBackendRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 120, message = "Name must be at most 120 characters")
        String name,
        @NotBlank(message = "Base URL is required")
        @Size(max = 2048, message = "Base URL must be at most 2048 characters")
        String baseUrl) {
}
