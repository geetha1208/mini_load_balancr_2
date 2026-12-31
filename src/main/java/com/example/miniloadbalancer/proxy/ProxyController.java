package com.example.miniloadbalancer.proxy;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Enumeration;
import java.util.Locale;
import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;

import com.example.miniloadbalancer.backend.BackendServer;
import com.example.miniloadbalancer.backend.BackendService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class ProxyController {

    private static final Logger LOGGER = LoggerFactory.getLogger(ProxyController.class);
    private static final Set<String> HOP_BY_HOP_HEADERS = Set.of(
            "connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
            "proxy-connection", "te", "trailer", "transfer-encoding", "upgrade",
            "host", "content-length", "expect");
    private static final Set<String> INFRASTRUCTURE_RESPONSE_HEADERS = Set.of(
            "date", "server", "cf-ray", "cf-cache-status", "rndr-id",
            "x-render-origin-server", "alt-svc");
    private static final Set<String> REQUEST_HEADERS_TO_RENEGOTIATE = Set.of("accept-encoding");

    private final BackendService backendService;
    private final HttpClient httpClient;

    public ProxyController(BackendService backendService, HttpClient backendHttpClient) {
        this.backendService = backendService;
        this.httpClient = backendHttpClient;
    }

    @RequestMapping({"/proxy", "/proxy/**"})
    public ResponseEntity<StreamingResponseBody> proxy(HttpServletRequest request) throws IOException {
        BackendServer backend = backendService.nextHealthyBackend();
        String path = forwardedPath(request);
        try {
            String target = backend.getBaseUrl() + path;
            String query = request.getQueryString();
            if (query != null && !query.isEmpty()) {
                target += "?" + query;
            }

            HttpRequest.Builder outbound = HttpRequest.newBuilder()
                    .uri(java.net.URI.create(target))
                    .timeout(Duration.ofSeconds(10));
            Set<String> connectionHeaders = connectionHeaderTokens(request);
            Enumeration<String> headerNames = request.getHeaderNames();
            while (headerNames.hasMoreElements()) {
                String name = headerNames.nextElement();
                if (!isHopByHop(name, connectionHeaders)
                        && !REQUEST_HEADERS_TO_RENEGOTIATE.contains(name.toLowerCase(Locale.ROOT))) {
                    Enumeration<String> values = request.getHeaders(name);
                    while (values.hasMoreElements()) {
                        outbound.header(name, values.nextElement());
                    }
                }
            }
            outbound.header("Accept-Encoding", "identity");

            byte[] body = request.getInputStream().readAllBytes();
            HttpRequest.BodyPublisher publisher = body.length == 0
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofByteArray(body);
            outbound.method(request.getMethod(), publisher);

            HttpResponse<byte[]> backendResponse = httpClient.send(outbound.build(), HttpResponse.BodyHandlers.ofByteArray());
            HttpHeaders responseHeaders = new HttpHeaders();
            Set<String> responseConnectionHeaders = new java.util.HashSet<>();
            backendResponse.headers().allValues("connection").forEach(value ->
                    java.util.Arrays.stream(value.split(","))
                            .map(String::trim)
                            .map(token -> token.toLowerCase(Locale.ROOT))
                            .forEach(responseConnectionHeaders::add));
            backendResponse.headers().map().forEach((name, values) -> {
                if (!isHopByHop(name, responseConnectionHeaders)
                        && !INFRASTRUCTURE_RESPONSE_HEADERS.contains(name.toLowerCase(Locale.ROOT))) {
                    values.forEach(value -> responseHeaders.add(name, value));
                }
            });
            byte[] upstreamBody = backendResponse.body();
            byte[] responseBody = upstreamBody == null ? new byte[0] : upstreamBody;
            int upstreamStatus = backendResponse.statusCode();
            boolean backendFailed = upstreamStatus >= 500;
            LOGGER.info(
                    "Proxy upstream response: backend={}, method={}, path={}, status={}, contentEncoding={}, bytes={}",
                    backend.getName(),
                    request.getMethod(),
                    path,
                    upstreamStatus,
                    backendResponse.headers().firstValue("content-encoding").orElse("identity"),
                    responseBody.length);
            if (backendFailed) {
                backendService.recordFailedRequest(backend.getId());
            }
            StreamingResponseBody responseStream = outputStream -> {
                try {
                    outputStream.write(responseBody);
                    outputStream.flush();
                    if (!backendFailed) {
                        backendService.recordSuccessfulRequest(backend.getId());
                    }
                    LOGGER.info(
                            "Proxy response stream complete: backend={}, method={}, path={}, status={}, bytes={}",
                            backend.getName(),
                            request.getMethod(),
                            path,
                            upstreamStatus,
                            responseBody.length);
                } catch (IOException exception) {
                    if (!backendFailed) {
                        backendService.recordFailedRequest(backend.getId());
                    }
                    LOGGER.error(
                            "Proxy response stream failed: backend={}, method={}, path={}, bytes={}",
                            backend.getName(),
                            request.getMethod(),
                            path,
                            responseBody.length,
                            exception);
                    throw exception;
                }
            };
            return ResponseEntity.status(HttpStatusCode.valueOf(upstreamStatus))
                    .headers(responseHeaders)
                    .body(responseStream);
        } catch (HttpTimeoutException exception) {
            LOGGER.warn("Proxy backend timed out: backend={}, method={}, path={}",
                    backend.getName(), request.getMethod(), path, exception);
            backendService.recordFailedRequest(backend.getId());
            backendService.markUnhealthy(backend.getId());
            throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT, "Backend request timed out");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            LOGGER.warn("Proxy request interrupted: backend={}, method={}, path={}",
                    backend.getName(), request.getMethod(), path, exception);
            backendService.recordFailedRequest(backend.getId());
            backendService.markUnhealthy(backend.getId());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Backend request was interrupted");
        } catch (IOException | IllegalArgumentException exception) {
            LOGGER.error("Proxy backend request failed: backend={}, method={}, path={}",
                    backend.getName(), request.getMethod(), path, exception);
            backendService.recordFailedRequest(backend.getId());
            backendService.markUnhealthy(backend.getId());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not reach the selected backend");
        }
    }

    private String forwardedPath(HttpServletRequest request) {
        String requestUri = request.getRequestURI();
        String contextPath = request.getContextPath();
        String proxyPrefix = contextPath + "/proxy";
        String suffix = requestUri.startsWith(proxyPrefix) ? requestUri.substring(proxyPrefix.length()) : "";
        return suffix.isEmpty() ? "/" : suffix;
    }

    private Set<String> connectionHeaderTokens(HttpServletRequest request) {
        Set<String> tokens = new java.util.HashSet<>();
        Enumeration<String> values = request.getHeaders("Connection");
        while (values.hasMoreElements()) {
            java.util.Arrays.stream(values.nextElement().split(","))
                    .map(String::trim)
                    .map(token -> token.toLowerCase(Locale.ROOT))
                    .forEach(tokens::add);
        }
        return tokens;
    }

    private boolean isHopByHop(String name, Set<String> connectionHeaders) {
        String normalized = name.toLowerCase(Locale.ROOT);
        return HOP_BY_HOP_HEADERS.contains(normalized) || connectionHeaders.contains(normalized);
    }
}
