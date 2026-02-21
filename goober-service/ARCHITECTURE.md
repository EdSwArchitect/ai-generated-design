# Simple Ingest Service — Software Architecture

> Generated from `Simple-Ingest-Service.excalidraw`

## Overview

The Simple Ingest Service is a data ingestion and query architecture that separates write and read workloads. JSON data is ingested, transformed to SQL, stored in a write-optimized database, replicated to a read replica, and served through a dedicated application service.

## Architecture Diagram (Mermaid)

```mermaid
flowchart TB
    subgraph Input
        JSON[JSON Data]
    end

    subgraph Ingest["Ingestion Layer"]
        Ingestor[JSON Ingestor Svc]
    end

    subgraph Storage["Read/Write Replication Database"]
        direction LR
        WriteDB[(Write Goober Database)]
        ReadDB[(Read Goober Database)]
        WriteDB -->|Replication| ReadDB
    end

    subgraph Application["Application Layer"]
        Goober[Goober Svc]
    end

    JSON -->|JSON payloads| Ingestor
    Ingestor -->|JSON to SQL data| WriteDB
    ReadDB -->|Query Results| Goober
    Goober -->|Updates| WriteDB
```

## Components

### 1. JSON Data (Input)
- **Role**: Source of incoming structured data
- **Format**: JSON
- **Flow**: Feeds into the JSON Ingestor Service

### 2. JSON Ingestor Service
- **Role**: Primary ingestion pipeline; receives JSON and transforms it for persistent storage
- **Responsibilities**:
  - Validate and parse incoming JSON
  - Transform JSON into SQL-compatible structures
  - Write records to the Write Goober Database
- **Data flow**: Receives JSON → outputs SQL-ready data to Write DB

### 3. Write Goober Database
- **Role**: Primary write store for ingested and application data
- **Characteristics**:
  - Optimized for write throughput
  - Source of replication to Read Database
  - Receives data from JSON Ingestor and from Goober Svc (updates)

### 4. Read Goober Database
- **Role**: Read replica for query workloads
- **Characteristics**:
  - Replicated from Write Database
  - Used for read-heavy query operations
  - Keeps writes off the read path

### 5. Replication
- **Role**: Keeps Read Database in sync with Write Database
- **Pattern**: Primary-replica replication (streaming or batch)

### 6. Goober Service
- **Role**: Application service for business logic and API
- **Responsibilities**:
  - **Read path**: Query Read Goober Database for results
  - **Write path**: Send updates to Write Goober Database
- **Flow**: Queries Read DB → returns results; sends updates → Write DB

## Data Flows

| Flow | Source | Target | Payload | Purpose |
|------|--------|--------|---------|---------|
| Ingest | JSON Data | JSON Ingestor Svc | JSON payloads | Data ingestion |
| Transform & Store | JSON Ingestor Svc | Write Goober Database | JSON to SQL data | Persist ingested data |
| Replication | Write Goober Database | Read Goober Database | Replication stream | Sync read replica |
| Query | Read Goober Database | Goober Svc | Query Results | Serve read requests |
| Updates | Goober Svc | Write Goober Database | Updates | Persist application changes |

## Design Patterns

1. **Read/Write Separation**: Write and read databases are separated to scale independently and isolate workloads.
2. **Primary-Replica Replication**: Write DB is the primary; Read DB is a replica for query load.
3. **ETL-style Ingestion**: JSON → transform → SQL write.

## Technology Recommendations

| Component | Suggested Technologies |
|-----------|------------------------|
| JSON Ingestor Svc | Node.js, Go, Python (FastAPI); Kafka/Redis for buffering; job queues (Bull, Celery) |
| Write Database | PostgreSQL, MySQL, or dedicated write store (e.g., TimescaleDB for time-series) |
| Read Database | Same DB engine as Write with replication, or read replicas |
| Replication | Native DB replication (PostgreSQL logical replication, MySQL binlog) |
| Goober Svc | REST/GraphQL API; Node.js, Go, or your preferred runtime |

## Deployment Considerations

- **Ingestion rate**: Size JSON Ingestor horizontally based on throughput.
- **Replication lag**: Monitor and keep acceptable for Goober Svc reads.
- **Failover**: Plan primary DB failover and promotion of a replica if needed.
- **Schema**: Ensure JSON→SQL mapping and schema evolution are well-defined.

## Extension Points

- Add a message queue (e.g., Kafka) between JSON input and JSON Ingestor for backpressure and durability.
- Introduce caching (e.g., Redis) in front of Read DB for hot queries.
- Add observability: metrics, tracing, and structured logs across ingestion and query paths.
