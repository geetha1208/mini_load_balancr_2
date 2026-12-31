package com.example.miniloadbalancer.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.http.HttpClient;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class BackendServiceTest {

    @Mock
    private BackendServerRepository repository;

    @Mock
    private HttpClient httpClient;

    @InjectMocks
    private BackendService service;

    @Test
    void registerNormalizesUrlBeforePersisting() {
        when(repository.existsByNameIgnoreCase("api-east")).thenReturn(false);
        when(repository.existsByBaseUrl("http://example.com/service")).thenReturn(false);
        when(repository.saveAndFlush(any(BackendServer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        BackendResponse response = service.register(
                new CreateBackendRequest(" api-east ", "HTTP://EXAMPLE.COM/service/"));

        assertEquals("api-east", response.name());
        assertEquals("http://example.com/service", response.baseUrl());
    }

    @Test
    void registerRejectsDuplicateBackendUrl() {
        when(repository.existsByNameIgnoreCase("another-name")).thenReturn(false);
        when(repository.existsByBaseUrl("http://example.com")).thenReturn(true);

        assertThrows(ResponseStatusException.class,
                () -> service.register(new CreateBackendRequest("another-name", "http://example.com/")));
        verify(repository, never()).saveAndFlush(any(BackendServer.class));
    }

    @Test
    void routesAcrossHealthyBackendsInRoundRobinOrder() {
        BackendServer first = mock(BackendServer.class);
        BackendServer second = mock(BackendServer.class);
        when(repository.findByHealthyTrueOrderByIdAsc()).thenReturn(List.of(first, second));

        assertSame(first, service.nextHealthyBackend());
        assertSame(second, service.nextHealthyBackend());
        assertSame(first, service.nextHealthyBackend());
    }

    @Test
    void reportsUnavailableWhenNoBackendIsHealthy() {
        when(repository.findByHealthyTrueOrderByIdAsc()).thenReturn(List.of());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, service::nextHealthyBackend);

        assertEquals(503, exception.getStatusCode().value());
    }

    @Test
    void marksRequestFailureAgainstBackend() {
        UUID id = UUID.randomUUID();

        service.recordFailedRequest(id);

        verify(repository).incrementFailedRequests(id);
    }
}
