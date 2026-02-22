# Simple Ingest Service (Java)

Java 21 implementation matching the architecture from `Simple-Ingest-Service.excalidraw`.

- **JSON Ingestor**: Consumes JSON from Kafka (SASL Plain or SASL over TLS), writes to Write Database
- **Goober Service**: REST API on Netty (Vert.x), reads from Read DB, writes to Write DB
- **Goober UI**: React frontend with OAuth (Auth0) – list, search, add, update, mark for deletion

## Tech Stack

**Backend**
- **Java 21**
- **Maven**
- **Vert.x** (Netty) – no Spring or Quarkus
- **SmallRye Config** – configuration
- **Micrometer** – Prometheus metrics
- **Logback** – structured logging
- **Kafka** client (SASL Plain or SASL_SSL)
- **PostgreSQL 17** (HikariCP + JDBC)
- **JUnit 5** with Testcontainers

**Frontend**
- **React 19**
- **Vite 7**
- **Auth0** – OAuth (optional; dev mode without)

**Observability**
- **Prometheus** – metrics scraped from Goober and JSON Ingestor
- **Grafana** – dashboards for ingest rate, API latency, and Goober UI metrics

**Infra & Deployment**
- **Docker** + **Docker Compose**
- **Kind** – local Kubernetes
- **Helm** – chart for PostgreSQL, Strimzi Kafka, services, Prometheus, Grafana
- **Skaffold** – iterative dev with auto-rebuild/redeploy
- **Strimzi** – Kafka operator (KRaft, no ZooKeeper)

## Prerequisites

- Java 21+
- Maven 3.9+
- Docker (for local Kafka/PostgreSQL, Prometheus, Grafana, and tests)

## Quick Start

### Option A: Full stack in Docker (recommended)

```bash
docker compose up -d
```

Waits for Kafka, PostgreSQL, goober-service, json-ingestor, Prometheus, and Grafana. First run builds the Java images (~2 min).

```bash
# Test API
curl http://localhost:8080/api/health
curl -X POST http://localhost:8080/api/goobers -H "Content-Type: application/json" -d '{"data":{"name":"test","value":42}}'

# React UI (requires goober-service running)
cd goober-ui && npm install && npm run dev
# Open http://localhost:5173
# Dev mode: no login. For OAuth: set VITE_AUTH0_DOMAIN and VITE_AUTH0_CLIENT_ID (see goober-ui/README.md)

# Monitoring
# Prometheus: http://localhost:9099
# Grafana: http://localhost:3000 (admin/admin) – dashboard "Goober & JSON Ingestor" is auto-provisioned
```

### Option B: Java apps on host, infra in Docker

```bash
docker compose up -d zookeeper kafka postgres prometheus grafana
```

Wait ~30 seconds for Kafka and PostgreSQL. Create the Kafka topic:

```bash
docker exec -it $(docker compose ps -q kafka) kafka-topics --create --topic json-ingest --bootstrap-server localhost:9092 --command-config /dev/stdin <<< 'sasl.jaas.config=org.apache.kafka.common.security.plain.PlainLoginModule required username="admin" password="admin-secret";'
```

Then run the Java apps:

```bash
mvn clean package -DskipTests
mvn -pl json-ingestor exec:java &
mvn -pl goober-service exec:java &
```

Prometheus scrapes via `host.docker.internal` (Docker Desktop). Grafana: http://localhost:3000 (admin/admin).

## Kind + Helm (Kubernetes)

Deploy to a local Kind cluster with Helm:

**Prerequisites:** Docker, [Kind](https://kind.sigs.k8s.io/), [Helm](https://helm.sh/)

```bash
./scripts/kind-start.sh
```

This creates a Kind cluster, installs the Strimzi Kafka operator, builds Docker images (multi-stage, no host Maven needed), loads them, and installs the Helm chart (PostgreSQL 18 with PostGIS, Strimzi Kafka, Kafka Bridge, goober-service, json-ingestor, Prometheus, Grafana).

```bash
# Port-forward to access the API and monitoring
kubectl port-forward svc/simple-ingest-goober 8080:8080
kubectl port-forward svc/simple-ingest-postgres 5432:5432  # PostGIS enabled
kubectl port-forward svc/simple-ingest-prometheus 9099:9090
kubectl port-forward svc/simple-ingest-grafana 3000:3000
kubectl port-forward svc/simple-ingest-bridge-bridge 8081:8080  # Kafka HTTP Bridge

# Test API
curl http://localhost:8080/api/health
curl -X POST http://localhost:8080/api/goobers -H "Content-Type: application/json" -d '{"data":{"name":"test","value":42}}'

# Produce via Kafka Bridge
curl -X POST http://localhost:8081/topics/json-ingest/records -H "Content-Type: application/vnd.kafka.json.v2+json" -d '{"value":{"data":{"name":"from-bridge","value":1}}}'

# Monitoring
# Prometheus: http://localhost:9099
# Grafana: http://localhost:3000 (admin/admin) - dashboard "Goober & JSON Ingestor" is auto-provisioned
```

```bash
# Tear down
./scripts/kind-stop.sh
```

### Skaffold (iterative dev)

For iterative development with automatic rebuilds and redeploys:

**Prerequisites:** Docker, [Skaffold](https://skaffold.dev/), Kind, Helm

```bash
# Create Kind cluster first (if needed)
kind create cluster --name simple-ingest

# Dev loop: watches files, rebuilds images, redeploys
skaffold dev --profile kind

# One-shot build + deploy
skaffold run --profile kind

# Tear down
skaffold delete
./scripts/kind-stop.sh
```

The `kind` profile sets `imagePullPolicy: Never` so the cluster uses locally built images.

## Configuration (SmallRye Config)

Env vars override `META-INF/microprofile-config.properties`.

| Variable | Description | Default |
|----------|-------------|---------|
| `APP_KAFKA_BOOTSTRAP_SERVERS` | Kafka broker(s) | `localhost:9092` |
| `APP_KAFKA_TOPIC` | Topic to consume | `json-ingest` |
| `APP_KAFKA_GROUP_ID` | Consumer group | `json-ingestor` |
| `APP_KAFKA_SECURITY_PROTOCOL` | `SASL_PLAINTEXT` or `SASL_SSL` | `SASL_PLAINTEXT` |
| `APP_KAFKA_SASL_USERNAME` | SASL username | `ingestor` |
| `APP_KAFKA_SASL_PASSWORD` | SASL password | `ingestor-secret` |
| `APP_KAFKA_SSL_TRUSTSTORE_LOCATION` | Truststore path (required for SASL_SSL) | - |
| `APP_KAFKA_SSL_TRUSTSTORE_PASSWORD` | Truststore password | - |
| `APP_DATASOURCE_URL` | JSON Ingestor DB | `jdbc:postgresql://localhost:5432/goober` |
| `GOOBER_READ_DATASOURCE_URL` | Read DB | `jdbc:postgresql://localhost:5432/goober` |
| `GOOBER_WRITE_DATASOURCE_URL` | Write DB | same as read |
| `GOOBER_HTTP_PORT` | Goober API port | `8080` |
| `APP_HTTP_PORT` | JSON Ingestor metrics port | `9091` |
| `APP_METRICS_PORT` | Goober metrics port | `9090` |

## REST API (Goober Service)

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/goobers` | List records (`?limit=&offset=&q=&includeDeleted=`) |
| GET | `/api/goobers/{id}` | Get by id |
| POST | `/api/goobers` | Create `{"data": {...}}` |
| PUT | `/api/goobers/{id}` | Full update |
| PATCH | `/api/goobers/{id}` | Partial update |
| DELETE | `/api/goobers/{id}` | Mark for deletion (soft delete) |
| GET | `/api/health` | Health check |

## Metrics (Prometheus)

- **Goober**: http://localhost:9090/metrics
- **JSON Ingestor**: http://localhost:9091/metrics

Metrics include:
- `goober_api_requests_total` (tags: `method`, `source` – ui vs api)
- `goober_api_request_duration_seconds` (tags: `method`, `source`)
- `json_ingestor_records_ingested_total`
- `json_ingestor_errors_total`

## Goober UI (React + OAuth)

The `goober-ui/` app provides a web interface for goober records:

- List, search, add, update, and mark records for deletion
- Optional OAuth via Auth0 (configure `VITE_AUTH0_DOMAIN` and `VITE_AUTH0_CLIENT_ID`)
- Without Auth0 config: runs in dev mode with no login

See **[goober-ui/README.md](goober-ui/README.md)** for setup and OAuth configuration.

## Project Structure

```
├── goober-ui/               # React frontend (Auth0 OAuth)
│   ├── src/
│   └── README.md
├── json-ingestor/           # Kafka consumer → Write DB
│   └── src/main/java/...
├── goober-service/          # REST API (Vert.x/Netty)
│   └── src/main/java/...
├── grafana/
│   ├── dashboards/          # Grafana dashboard JSON
│   └── provisioning/        # Datasources, dashboards
├── prometheus/
│   └── prometheus.yml      # Scrape config
├── docker-compose.yml      # Kafka, PostgreSQL, Prometheus, Grafana
└── pom.xml
```

## Running Tests

```bash
mvn test
```

Requires Docker for Testcontainers (PostgreSQL). Tests use Testcontainers 2.x (compatible with Docker Desktop v29+). Skip with `-DskipTests` if Docker is unavailable.

## Strimzi Kafka (Kubernetes)

The Helm chart uses [Strimzi Kafka](https://strimzi.io/) with KRaft (no ZooKeeper). The `kind-start.sh` script installs the Strimzi operator automatically. Components:

- **Kafka** – KRaft mode, plain listener on 9092
- **KafkaTopic** – `json-ingest` topic (managed by Topic Operator)
- **Kafka Bridge** – HTTP REST API on port 8080 for producing/consuming via REST

**Local Docker**: Confluent Kafka (SASL Plain) for `docker compose`.
