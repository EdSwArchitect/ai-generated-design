#!/usr/bin/env bash
# Delete the Kind cluster for Simple Ingest Service

set -e

CLUSTER_NAME="${CLUSTER_NAME:-simple-ingest}"

echo "==> Deleting Kind cluster '$CLUSTER_NAME'"
kind delete cluster --name "$CLUSTER_NAME" 2>/dev/null || true
echo "==> Done"
