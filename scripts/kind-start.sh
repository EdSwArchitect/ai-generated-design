#!/usr/bin/env bash
# Start a Kind cluster and deploy Simple Ingest Service
# Prerequisites: Docker, Kind, Helm

set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
CLUSTER_NAME="${CLUSTER_NAME:-simple-ingest}"
RELEASE_NAME="${RELEASE_NAME:-simple-ingest}"

echo "==> Using repo root: $REPO_ROOT"
echo "==> Cluster name: $CLUSTER_NAME"
echo ""

# Create Kind cluster if it doesn't exist
if kind get clusters 2>/dev/null | grep -q "^${CLUSTER_NAME}$"; then
    echo "==> Kind cluster '$CLUSTER_NAME' already exists"
else
    echo "==> Creating Kind cluster '$CLUSTER_NAME'"
    kind create cluster --name "$CLUSTER_NAME" --config - <<EOF
kind: Cluster
apiVersion: kind.x-k8s.io/v1alpha4
nodes:
  - role: control-plane
  - role: worker
EOF
fi

# Build Docker images (multi-stage: Maven runs inside build)
echo "==> Building Docker images"
cd "$REPO_ROOT"
docker build -t goober-service:1.0.0 -f goober-service/Dockerfile .
docker build -t json-ingestor:1.0.0 -f json-ingestor/Dockerfile .

# Load images into Kind
echo "==> Loading images into Kind cluster"
kind load docker-image goober-service:1.0.0 --name "$CLUSTER_NAME"
kind load docker-image json-ingestor:1.0.0 --name "$CLUSTER_NAME"

# Install Strimzi Kafka operator (required for Kafka, KafkaTopic, KafkaBridge CRs)
echo "==> Installing Strimzi Kafka operator"
STRIMZI_URL="https://github.com/strimzi/strimzi-kafka-operator/releases/download/0.50.1/strimzi-kafka-operator-helm-3-chart-0.50.1.tgz"
if ! helm status strimzi -n strimzi &>/dev/null; then
    helm install strimzi "$STRIMZI_URL" -n strimzi --create-namespace --wait
else
    echo "==> Strimzi operator already installed"
fi

# Helm install
echo "==> Installing Helm chart"
cd "$REPO_ROOT/helm/simple-ingest"
helm dependency update

helm upgrade --install "$RELEASE_NAME" . \
    --set gooberService.image.pullPolicy=Never \
    --set jsonIngestor.image.pullPolicy=Never \
    --wait \
    --timeout 10m

echo ""
echo "==> Deployment complete!"
echo ""
echo "Port-forward to access services:"
echo "  Goober API:   kubectl port-forward svc/${RELEASE_NAME}-goober 8080:8080"
echo "  PostgreSQL:  kubectl port-forward svc/${RELEASE_NAME}-postgres 5432:5432  # PostGIS enabled"
echo "  Prometheus:   kubectl port-forward svc/${RELEASE_NAME}-prometheus 9099:9090"
echo "  Grafana:      kubectl port-forward svc/${RELEASE_NAME}-grafana 3000:3000  # admin/admin"
echo "  Kafka Bridge: kubectl port-forward svc/${RELEASE_NAME}-bridge-bridge 8081:8080  # HTTP REST API"
echo ""
echo "  Goober API:   http://localhost:8080/api/goobers"
echo "  Health:       http://localhost:8080/api/health"
echo "  Grafana:      http://localhost:3000 - dashboard 'Goober & JSON Ingestor'"
echo ""
echo "Create a record:"
echo '  curl -X POST http://localhost:8080/api/goobers -H "Content-Type: application/json" -d '"'"'{"data":{"name":"test","value":42}}'"'"''
echo ""
