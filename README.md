# Mini Load Balancer

A Java 21 / Spring Boot reverse proxy that routes requests to registered healthy backends using round-robin selection. The browser dashboard manages backends and displays health and request counts.

## Run locally

Requirements: Java 21, Maven, and PostgreSQL.

Create a PostgreSQL database named `minilb`, then start the application:

```powershell
$env:SPRING_DATASOURCE_URL = "jdbc:postgresql://localhost:5432/minilb"
$env:SPRING_DATASOURCE_USERNAME = "postgres"
$env:SPRING_DATASOURCE_PASSWORD = "postgres"
mvn spring-boot:run
```

Open [http://localhost:8080](http://localhost:8080). The application creates/updates its tables with Hibernate. For a different local database, change the datasource environment variables.

## API

- `GET /api/backends` — list registered backends, health, and request counters.
- `POST /api/backends` — register a backend with JSON `{ "name": "api-east", "baseUrl": "http://localhost:9001" }`.
- `DELETE /api/backends/{id}` — remove a backend.
- `/proxy/{path}` — proxy any HTTP method to the selected backend, forwarding the path after `/proxy`, query string, request headers, and body.

Each registered backend must expose `GET /health` and return a 2xx status to be considered healthy. Health checks run every 15 seconds by default; configure `HEALTH_CHECK_INTERVAL_MS` to change the interval. Requests time out after 10 seconds. A failed connection is not retried; the request receives a gateway error and the backend is marked unhealthy.

## Deploy to Render

Deploy this repository as a Docker web service and provide a Render PostgreSQL connection string in the `DATABASE_URL` environment variable. The app converts Render's `postgres://` URL to the JDBC URL format. Set `HEALTH_CHECK_INTERVAL_MS` only if you want to override the default. Render provides the `PORT` variable.

## Demo backends

The `demo-backend` folder contains a small Spring Boot service for exercising load balancing. It exposes `GET /health` and echoes the backend name, request method, path, query, and body. Deploy it as two Render web services from this repository, setting `BACKEND_NAME` to a different value on each service. Register each service's base URL in the dashboard, then send requests through `/proxy/echo` to see which instance responds.

## Verify

```powershell
mvn test
```
