package com.example.miniloadbalancer.proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import com.example.miniloadbalancer.backend.BackendServer;
import com.example.miniloadbalancer.backend.BackendService;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ProxyControllerTest {

    @Test
    void forwardsPathQueryHeadersAndBodyAndReturnsBackendResponse() throws Exception {
        AtomicReference<String> receivedRequest = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            receivedRequest.set(exchange.getRequestMethod() + " " + exchange.getRequestURI()
                    + " " + exchange.getRequestHeaders().getFirst("X-Trace-Id") + " " + body);
            byte[] response = "backend response".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("X-Backend", "test");
            exchange.getResponseHeaders().add("CF-Ray", "upstream-proxy-id");
            exchange.sendResponseHeaders(201, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();

        BackendService backendService = mock(BackendService.class);
        BackendServer backend = mock(BackendServer.class);
        UUID backendId = UUID.randomUUID();
        when(backend.getBaseUrl()).thenReturn("http://" + server.getAddress().getHostString() + ":" + server.getAddress().getPort());
        when(backend.getId()).thenReturn(backendId);
        when(backendService.nextHealthyBackend()).thenReturn(backend);

        try {
            ProxyController controller = new ProxyController(backendService, HttpClient.newHttpClient());
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/proxy/v1/items");
            request.setQueryString("page=2&filter=red");
            request.setContent("payload".getBytes(StandardCharsets.UTF_8));
            request.addHeader("X-Trace-Id", "trace-123");
            MockHttpServletResponse response = new MockHttpServletResponse();

            controller.proxy(request, response);

            assertEquals("POST /v1/items?page=2&filter=red trace-123 payload", receivedRequest.get());
            assertEquals(HttpServletResponse.SC_CREATED, response.getStatus());
            assertEquals("backend response", response.getContentAsString());
            assertEquals("backend response".length(), response.getContentLength());
            assertEquals("test", response.getHeader("X-Backend"));
            assertNull(response.getHeader("CF-Ray"));
            verify(backendService).recordSuccessfulRequest(backendId);
        } finally {
            server.stop(0);
        }
    }
}
