#!/usr/bin/env bash
set -euo pipefail

NAMESPACE="smartcampus-dev"
SECRET_NAME="smartcampus-secret"

kubectl get namespace "$NAMESPACE" >/dev/null

if kubectl get secret "$SECRET_NAME" \
    -n "$NAMESPACE" --ignore-not-found -o name | grep -q .; then

    if [[ -z "$(kubectl get secret "$SECRET_NAME" \
        -n "$NAMESPACE" -o jsonpath='{.data.JWT_SECRET}')" ]]; then

        kubectl patch secret "$SECRET_NAME" \
            -n "$NAMESPACE" --type=merge \
            -p "{\"stringData\":{\"JWT_SECRET\":\"$(openssl rand -hex 64)\"}}"
    fi

    echo "Secret already configured."
    exit 0
fi

if [[ -z "${DB_PASSWORD:-}" ]]; then
    read -rsp "Enter PostgreSQL password: " DB_PASSWORD
    echo
fi

if [[ -z "$DB_PASSWORD" ]]; then
    echo "Password cannot be empty."
    exit 1
fi

JWT_SECRET="$(openssl rand -hex 64)"

kubectl create secret generic "$SECRET_NAME" \
    -n "$NAMESPACE" \
    --from-literal=POSTGRES_PASSWORD="$DB_PASSWORD" \
    --from-literal=SPRING_DATASOURCE_PASSWORD="$DB_PASSWORD" \
    --from-literal=JWT_SECRET="$JWT_SECRET"

unset DB_PASSWORD JWT_SECRET

echo "Secret created successfully."