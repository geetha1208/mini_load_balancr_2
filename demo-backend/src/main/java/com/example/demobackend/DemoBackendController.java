package com.example.demobackend;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class DemoBackendController {

    private final String backendName;

    public DemoBackendController(@Value("${BACKEND_NAME:demo-backend}") String backendName) {
        this.backendName = backendName;
    }

    @GetMapping("/health")
    public HealthResponse health() {
        return new HealthResponse("UP", backendName);
    }

    @RequestMapping("/**")
    public EchoResponse echo(HttpServletRequest request, @RequestBody(required = false) String body) {
        if (request.getRequestURI().equals("/health")) {
            throw new ResponseStatusException(HttpStatus.METHOD_NOT_ALLOWED);
        }
        return new EchoResponse(
                backendName,
                request.getMethod(),
                request.getRequestURI(),
                request.getQueryString(),
                body);
    }

    public record HealthResponse(String status, String backend) {
    }

    public record EchoResponse(String backend, String method, String path, String query, String body) {
    }
}
