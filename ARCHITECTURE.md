# Mini Load Balancer — Architecture

## System diagram

```mermaid
flowchart LR
    Browser["Browser"]
    Spring["Spring Boot application<br/>REST API · reverse proxy · health monitor"]
    UI["HTML · CSS · JavaScript dashboard"]
    DB[("PostgreSQL")]
    Backends["Registered backend servers"]

    Browser -->|"Dashboard assets"| UI
    Browser -->|"Management API<br/>register · list · remove"| Spring
    Browser -->|"Proxied HTTP requests"| Spring
    Spring -->|"Load/save backend records<br/>health · request counters"| DB
    Spring -->|"Round-robin to healthy backend<br/>forward path · query · headers · body"| Backends
    Backends -->|"Backend response"| Spring
    Spring -->|"Proxied response or error"| Browser
    Spring -.->|"Scheduled health checks"| Backends
    Spring -.->|"Persist health results"| DB
```

## Components and responsibilities

- **Browser dashboard:** Static HTML, CSS, and JavaScript for registering, listing, and removing backends, viewing health, and monitoring request counts.
- **Spring Boot application:** Serves the dashboard and exposes the management and proxy endpoints. It selects a healthy backend in round-robin order, forwards the incoming request, and returns the backend response.
- **Health monitor:** Periodically probes each registered backend's configured health endpoint and records its current status.
- **PostgreSQL:** Stores backend configuration, health status, and successful/failed request counters.
- **Backend servers:** Independently running HTTP services registered by name and base URL.

## Request flow

1. A user registers backends through the dashboard. The application rejects duplicate registrations and stores accepted entries in PostgreSQL.
2. The browser sends traffic to the proxy endpoint. The application selects the next healthy backend in round-robin order and forwards the original path, query parameters, headers, and body.
3. The application returns the backend's status, headers, and body to the browser and updates that backend's request counters.
4. If forwarding fails or times out, the request is counted as failed and an appropriate gateway error is returned. The application does not blindly retry non-idempotent requests.
5. Scheduled health checks update backend health. Unhealthy backends are excluded from subsequent selections. If no healthy backend is available, the proxy returns an appropriate service-unavailable error.

## Deployment shape

Deploy the Spring Boot application as a Render web service and PostgreSQL as a Render database. The application connects to PostgreSQL using Render-provided environment configuration. Registered backend services may be hosted separately, provided the load balancer can reach their base URLs and health endpoints.
