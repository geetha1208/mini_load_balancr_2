package com.example.miniloadbalancer.proxy;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

@Component
public class ProxyResponseDiagnosticsFilter extends OncePerRequestFilter {

    private static final Logger LOGGER = LoggerFactory.getLogger(ProxyResponseDiagnosticsFilter.class);

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String proxyPrefix = request.getContextPath() + "/proxy";
        String requestUri = request.getRequestURI();
        return !requestUri.equals(proxyPrefix) && !requestUri.startsWith(proxyPrefix + "/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);
        try {
            filterChain.doFilter(request, wrappedResponse);
        } finally {
            byte[] body = wrappedResponse.getContentAsByteArray();
            LOGGER.info(
                    "Proxy servlet response: method={}, path={}, status={}, contentLength={}, bytes={}",
                    request.getMethod(),
                    request.getRequestURI(),
                    wrappedResponse.getStatus(),
                    wrappedResponse.getHeader("Content-Length"),
                    body.length);
            wrappedResponse.copyBodyToResponse();
        }
    }
}
