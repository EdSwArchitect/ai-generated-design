# Simple Ingest Service

Software implementation matching the architecture from `Simple-Ingest-Service.excalidraw`.

- **JSON Ingestor Service**: Consumes JSON from Kafka (SASL Plain), transforms to SQL, writes to Write Database
- **Goober Service**: REST API that reads from Read Database and writes updates to Write Database

## Prerequisites

- Node.js 18+
- Docker and Docker Compose

## Quick Start

### 1. Start infrastructure (Kafka + PostgreSQL)

```bash
docker compose up -d
```

Wait ~30 seconds for Kafka to be ready.

### 2. Install dependencies and run migrations

```bash
npm install
cp .env.example .env
npm run db:migrate
npm run kafka:create-topic
```

### 3. Start services

**Terminal 1 – JSON Ingestor:**
```bash
npm run ingestor
```

**Terminal 2 – Goober REST API:**
```bash
npm run goober
```

### 4. Test the pipeline

**Produce a JSON message to Kafka:**
```bash
npm run kafka:produce
```

**Query via REST API:**
```bash
curl http://localhost:3000/api/goobers
```

**Create/update records via REST:**
```bash
curl -X POST http://localhost:3000/api/goobers \
  -H "Content-Type: application/json" \
  -d '{"data":{"name":"test","value":42}}'

curl -X PUT http://localhost:3000/api/goobers/<id> \
  -H "Content-Type: application/json" \
  -d '{"data":{"name":"updated"}}'
```

## Configuration

Copy `.env.example` to `.env` and adjust:

| Variable | Description | Default |
|----------|-------------|---------|
| `KAFKA_BROKERS` | Kafka broker(s) | `localhost:9092` |
| `KAFKA_TOPIC` | Topic to consume | `json-ingest` |
| `KAFKA_SASL_USERNAME` | SASL Plain username | `ingestor` |
| `KAFKA_SASL_PASSWORD` | SASL Plain password | `ingestor-secret` |
| `KAFKA_GROUP_ID` | Consumer group | `json-ingestor-group` |
| `WRITE_DATABASE_URL` | Primary (write) DB | `postgresql://goober:goober_secret@localhost:5432/goober` |
| `READ_DATABASE_URL` | Read replica | Same as write for single-node |
| `PORT` | Goober API port | `3000` |

## Kafka SASL Plain

Kafka is configured with SASL Plain. Default credentials in `kafka_server_jaas.conf`:

- **ingestor**: `ingestor` / `ingestor-secret` (used by JSON Ingestor)
- **admin**: `admin` / `admin-secret`

Use `KAFKA_SASL_USERNAME` and `KAFKA_SASL_PASSWORD` in `.env` to match your setup.

## REST API (Goober Service)

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/goobers` | List records (from Read DB), `?limit=&offset=` |
| GET | `/api/goobers/:id` | Get record by id (from Read DB) |
| POST | `/api/goobers` | Create record (to Write DB), body: `{"data": {...}}` |
| PUT | `/api/goobers/:id` | Full update (to Write DB), body: `{"data": {...}}` |
| PATCH | `/api/goobers/:id` | Partial update (to Write DB), body: `{"data": {...}}` |
| GET | `/api/health` | Health check |

## Project Structure

```
├── json-ingestor/          # Kafka consumer → Write DB
│   └── src/
│       ├── index.js
│       ├── kafka-consumer.js
│       └── db.js
├── goober-service/        # REST API (Read/Write DB)
│   └── src/
│       ├── index.js
│       ├── routes.js
│       └── db.js
├── scripts/
│   ├── migrate.js
│   ├── create-kafka-topic.js
│   └── produce-test.js
├── docker-compose.yml
└── ARCHITECTURE.md
```

## Production Notes

- Set `READ_DATABASE_URL` to a read replica for read/write separation
- Use environment-specific SASL credentials; never commit secrets
- Consider Kafka consumer groups and partition count for throughput
