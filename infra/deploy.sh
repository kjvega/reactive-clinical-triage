#!/usr/bin/env bash
# Crea o actualiza los recursos de Azure y despliega el commit actual. Se puede repetir sin riesgo.
# Necesita una sesión activa de `az login`, Docker y kubectl.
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

# Añade un valor a un secreto solo si falta: cambiar la contraseña de una base de datos impediría acceder a ella.
ensure_secret() {
    local secret=$1 key=$2 value=$3
    if [ -z "$(kubectl get secret "$secret" --ignore-not-found --output name)" ]; then
        kubectl create secret generic "$secret"
    fi
    if [ -z "$(kubectl get secret "$secret" --output "jsonpath={.data.$key}")" ]; then
        kubectl patch secret "$secret" --patch "{\"stringData\": {\"$key\": \"$value\"}}"
    fi
}
ensure_secret triage-secrets DB_PASSWORD "$(openssl rand -hex 24)"
ensure_secret triage-secrets TRIAGE_API_KEY "$(openssl rand -hex 24)"
ensure_secret assistant-secrets DB_PASSWORD "$(openssl rand -hex 24)"
ensure_secret assistant-secrets ASSISTANT_API_KEY "$(openssl rand -hex 24)"

# Vienen de proveedores externos, así que el valor indicado aquí siempre sustituye al anterior.
if [ -n "${ALERT_WEBHOOK_URL:-}" ]; then
    kubectl patch secret triage-secrets --patch "{\"stringData\": {\"ALERT_WEBHOOK_URL\": \"$ALERT_WEBHOOK_URL\"}}"
fi
if [ -n "${GEMINI_API_KEY:-}" ]; then
    kubectl patch secret assistant-secrets --patch "{\"stringData\": {\"GEMINI_API_KEY\": \"$GEMINI_API_KEY\"}}"
fi

apply() {
    sed -e "s|\${REGISTRY}|$REGISTRY|g" -e "s|\${TAG}|$TAG|g" \
        -e "s|\${HOST}|$HOST|g" -e "s|\${DNS_LABEL}|$DNS_LABEL|g" "$1" | kubectl apply -f -
}

apply infra/k8s/postgres.yaml
kubectl rollout status statefulset/postgres --timeout=5m
# La contraseña viaja por la entrada estándar, para que nunca aparezca en la lista de procesos.
{
    kubectl get secret assistant-secrets --output "jsonpath={.data.DB_PASSWORD}" | base64 --decode
    echo
    cat infra/postgres/create-assistant-db.sql
} | kubectl exec --stdin postgres-0 -- sh -c \
    'read -r ASSISTANT_DB_PASSWORD && export ASSISTANT_DB_PASSWORD && psql --quiet -U triage -d triage'

for manifest in infra/k8s/*.yaml; do
    apply "$manifest"
done

for workload in statefulset/postgres statefulset/kafka statefulset/redis \
    deployment/triage-service deployment/assistant-service deployment/gateway; do
    kubectl rollout status "$workload" --timeout=5m
done
echo "Deployed at https://$HOST"
