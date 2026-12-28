#!/usr/bin/env bash
set -euo pipefail

NAMESPACE="smartcampus-dev"
SECRET_NAME="smartcampus-secret"

kubectl get namespace "$NAMESPACE" >/dev/null

if kubectl get secret "$SECRET_NAME" \
    -n "$NAMESPACE" --ignore-not-found -o name | grep -q .; then
    PATCH_DATA=''
    JWT_DATA="$(kubectl get secret "$SECRET_NAME" -n "$NAMESPACE" -o jsonpath='{.data.JWT_SECRET}')"
    if [[ -z "$JWT_DATA" ]]; then
        JWT_VALUE="$(openssl rand -hex 64)"
        JWT_BASE64="$(printf '%s' "$JWT_VALUE" | base64 | tr -d '\n')"
        PATCH_DATA="\"JWT_SECRET\":\"$JWT_BASE64\""
    fi
    DB_DATA="$(kubectl get secret "$SECRET_NAME" -n "$NAMESPACE" -o jsonpath='{.data.SPRING_DATASOURCE_PASSWORD}')"
    if [[ -z "$DB_DATA" ]]; then
        if [[ -z "${DB_PASSWORD:-}" ]]; then
            read -rsp "Enter PostgreSQL password: " DB_PASSWORD
            echo
        fi
        [[ -n "${DB_PASSWORD:-}" ]] || { echo "Password cannot be empty."; exit 1; }
        DB_BASE64="$(printf '%s' "$DB_PASSWORD" | base64 | tr -d '\n')"
        PATCH_DATA="${PATCH_DATA:+$PATCH_DATA,}\"SPRING_DATASOURCE_PASSWORD\":\"$DB_BASE64\""
    fi
    if [[ -n "$PATCH_DATA" ]]; then
        kubectl patch secret "$SECRET_NAME" -n "$NAMESPACE" --type=merge \
            -p "{\"data\":{$PATCH_DATA}}"
    fi
    unset DB_PASSWORD PATCH_DATA JWT_DATA DB_DATA JWT_VALUE JWT_BASE64 DB_BASE64
    echo "Secret is configured."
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