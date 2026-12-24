#!/usr/bin/env bash
# Creates or updates the Azure resources and deploys the current commit. Safe to run again.
# Requires an active `az login`, Docker and kubectl.
set -euo pipefail
cd "$(dirname "$0")/.."

GROUP=${GROUP:-vidacruz-rg}
LOCATION=${LOCATION:-westus2}
TAG=$(git rev-parse --short HEAD)
export KUBECONFIG=${KUBECONFIG:-$HOME/.kube/vidacruz-aks}

echo "Creating Azure resources in $LOCATION"
az group create --name "$GROUP" --location "$LOCATION" --output none
az deployment group create --resource-group "$GROUP" --name main --template-file infra/main.bicep --output none

output() {
    az deployment group show --resource-group "$GROUP" --name main \
        --query "properties.outputs.$1.value" --output tsv | tr -d '\r'
}
REGISTRY_NAME=$(output registryName)
REGISTRY=$(output registryServer)
CLUSTER=$(output clusterName)
DNS_LABEL=$REGISTRY_NAME
HOST=$DNS_LABEL.$LOCATION.cloudapp.azure.com

echo "Publishing images with tag $TAG"
az acr login --name "$REGISTRY_NAME"
for service in triage-service assistant-service; do
    docker build --quiet --platform linux/amd64 --build-arg "SERVICE=$service" --tag "$REGISTRY/$service:$TAG" .
    docker push --quiet "$REGISTRY/$service:$TAG"
done

mkdir -p "$(dirname "$KUBECONFIG")"
az aks get-credentials --resource-group "$GROUP" --name "$CLUSTER" --file "$KUBECONFIG" --overwrite-existing

# Existing secrets are kept: changing the database password would lock out the stored data.
secret_exists() { [ -n "$(kubectl get secret "$1" --ignore-not-found --output name)" ]; }
if ! secret_exists triage-secrets; then
    kubectl create secret generic triage-secrets \
        --from-literal=DB_PASSWORD="$(openssl rand -hex 24)" \
        --from-literal=TRIAGE_API_KEY="$(openssl rand -hex 24)" \
        --from-literal=ALERT_WEBHOOK_URL="${ALERT_WEBHOOK_URL:-}"
fi
if ! secret_exists assistant-secrets; then
    kubectl create secret generic assistant-secrets \
        --from-literal=ASSISTANT_API_KEY="$(openssl rand -hex 24)"
fi

for manifest in infra/k8s/*.yaml; do
    sed -e "s|\${REGISTRY}|$REGISTRY|g" -e "s|\${TAG}|$TAG|g" \
        -e "s|\${HOST}|$HOST|g" -e "s|\${DNS_LABEL}|$DNS_LABEL|g" "$manifest" | kubectl apply -f -
done

for workload in statefulset/postgres statefulset/kafka statefulset/redis \
    deployment/triage-service deployment/assistant-service deployment/gateway; do
    kubectl rollout status "$workload" --timeout=5m
done
echo "Deployed at https://$HOST"
