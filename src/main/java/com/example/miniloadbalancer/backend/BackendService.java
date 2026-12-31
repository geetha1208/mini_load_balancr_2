package com.example.miniloadbalancer.backend;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.http.HttpStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BackendService {

    private final BackendServerRepository repository;
    private final HttpClient httpClient;
    private final AtomicLong roundRobinPosition = new AtomicLong();

    public BackendService(BackendServerRepository repository, HttpClient backendHttpClient) {
        this.repository = repository;
        this.httpClient = backendHttpClient;
    }

    @Transactional(readOnly = true)
    public List<BackendResponse> list() {
        return repository.findAll().stream().map(BackendResponse::from).toList();
    }

    @Transactional
    public BackendResponse register(CreateBackendRequest request) {
        String name = request.name().trim();
        String baseUrl = normalizeBaseUrl(request.baseUrl());
        if (repository.existsByNameIgnoreCase(name) || repository.existsByBaseUrl(baseUrl)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A backend with this name or base URL already exists");
        }
        try {
            return BackendResponse.from(repository.saveAndFlush(new BackendServer(name, baseUrl)));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A backend with this name or base URL already exists", exception);
        }
    }

    @Transactional
    public void remove(UUID id) {
        if (!repository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Backend not found");
        }
        repository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public BackendServer nextHealthyBackend() {
        List<BackendServer> healthy = repository.findByHealthyTrueOrderByIdAsc();
        if (healthy.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "No healthy backend is available");
        }
        int index = (int) Math.floorMod(roundRobinPosition.getAndIncrement(), healthy.size());
        return healthy.get(index);
    }

    @Transactional
    public void recordSuccessfulRequest(UUID id) {
        repository.incrementSuccessfulRequests(id);
    }

    @Transactional
    public void recordFailedRequest(UUID id) {
        repository.incrementFailedRequests(id);
    }

    @Transactional
    public void markUnhealthy(UUID id) {
        repository.updateHealth(id, false);
    }

    @Scheduled(fixedDelayString = "${app.health-check-interval-ms:15000}")
    public void checkBackendHealth() {
        for (BackendServer backend : repository.findAll()) {
            boolean healthy = false;
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(backend.getBaseUrl() + "/health"))
                        .timeout(Duration.ofSeconds(3))
                        .GET()
                        .build();
                HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
                healthy = response.statusCode() >= 200 && response.statusCode() < 300;
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            } catch (IOException | IllegalArgumentException exception) {
                healthy = false;
            }
            repository.updateHealth(backend.getId(), healthy);
        }
    }

    private String normalizeBaseUrl(String value) {
        try {
            URI uri = URI.create(value.trim()).normalize();
            String scheme = uri.getScheme();
            if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))
                    || uri.getHost() == null || uri.getRawUserInfo() != null
                    || uri.getRawQuery() != null || uri.getRawFragment() != null) {
                throw new IllegalArgumentException();
            }
            String path = uri.getRawPath() == null ? "" : uri.getRawPath().replaceAll("/+$", "");
            return scheme.toLowerCase(Locale.ROOT) + "://" + uri.getRawAuthority().toLowerCase(Locale.ROOT) + path;
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Base URL must be an absolute HTTP or HTTPS URL without credentials, query, or fragment");
        }
    }
}
