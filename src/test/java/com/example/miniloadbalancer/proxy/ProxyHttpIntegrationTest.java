package com.example.miniloadbalancer.proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import com.example.miniloadbalancer.backend.BackendResponse;
import com.example.miniloadbalancer.backend.BackendService;
import com.example.miniloadbalancer.backend.CreateBackendRequest;
import com.example.miniloadbalancer.backend.BackendServerRepository;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "SPRING_DATASOURCE_URL=jdbc:h2:mem:proxyhttp;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
                "SPRING_DATASOURCE_USERNAME=sa",
                "SPRING_DATASOURCE_PASSWORD=",
                "app.health-check-interval-ms=60000",
                "spring.jpa.hibernate.ddl-auto=create-drop"
        })
class ProxyHttpIntegrationTest {

    @LocalServerPort
    private int applicationPort;

    @Autowired
    private BackendService backendService;

    @Autowired
    private BackendServerRepository backendRepository;

    private final AtomicReference<String> backendRequest = new AtomicReference<>();
    private HttpServer backendServer;

    @BeforeEach
    void startBackend() throws Exception {
        backendRepository.deleteAll();
        backendServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        backendServer.createContext("/health", exchange -> {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        backendServer.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            backendRequest.set(exchange.getRequestMethod() + " " + exchange.getRequestURI()
                    + " " + exchange.getRequestHeaders().getFirst("X-Trace-Id")
                    + " " + exchange.getRequestHeaders().getFirst("Accept-Encoding") + " " + body);
            byte[] responseBody = "integration backend response".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/plain");
            exchange.getResponseHeaders().add("X-Upstream", "http-test");
            exchange.sendResponseHeaders(202, responseBody.length);
            exchange.getResponseBody().write(responseBody);
            exchange.close();
        });
        backendServer.start();

        String baseUrl = "http://127.0.0.1:" + backendServer.getAddress().getPort();
        backendService.register(new CreateBackendRequest("http-integration-backend", baseUrl));
        backendService.checkBackendHealth();
    }

    @AfterEach
    void stopBackend() {
        if (backendServer != null) {
            backendServer.stop(0);
        }
        backendRepository.deleteAll();
    }

    @Test
    void fullHttpRequestIsProxiedAndResponseReturnsThroughTomcat() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + applicationPort + "/proxy/v1/items?page=2"))
                .header("Content-Type", "text/plain")
                .header("X-Trace-Id", "full-http-test")
                .header("Accept-Encoding", "gzip")
                .POST(HttpRequest.BodyPublishers.ofString("payload"))
                .build();

        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.ofString());

        assertEquals("POST /v1/items?page=2 full-http-test identity payload", backendRequest.get());
        assertEquals(202, response.statusCode());
        assertEquals("integration backend response", response.body());
        assertEquals("http-test", response.headers().firstValue("X-Upstream").orElseThrow());
        BackendResponse backend = backendService.list().get(0);
        assertEquals(1, backend.successfulRequests());
        assertEquals(0, backend.failedRequests());
    }
}
