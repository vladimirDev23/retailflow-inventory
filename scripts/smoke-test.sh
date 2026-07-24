#!/usr/bin/env bash

set -Eeuo pipefail

api_url="${API_URL:-http://localhost:8080}"
admin_password="${ADMIN_PASSWORD:-replace-me-for-local-development}"
run_id="$(date +%s)-$$"

for attempt in {1..30}; do
  if curl --fail --silent "${api_url}/actuator/health/liveness" >/dev/null; then
    break
  fi
  if [[ "${attempt}" -eq 30 ]]; then
    echo "Inventory API did not become healthy" >&2
    exit 1
  fi
  sleep 2
done

token="$(
  curl --fail-with-body --silent --show-error \
    --request POST "${api_url}/api/v1/auth/token" \
    --header "Content-Type: application/json" \
    --data "$(jq -n --arg password "${admin_password}" \
      '{username: "admin", password: $password}')" |
    jq --exit-status --raw-output '.accessToken'
)"

warehouse="$(
  curl --fail-with-body --silent --show-error \
    --request POST "${api_url}/api/v1/warehouses" \
    --header "Authorization: Bearer ${token}" \
    --header "Idempotency-Key: smoke-warehouse-${run_id}" \
    --header "Content-Type: application/json" \
    --data "$(jq -n --arg code "SMOKE-${run_id}" \
      '{code: $code, name: "Smoke Test Warehouse"}')"
)"
warehouse_id="$(jq --exit-status --raw-output '.id' <<<"${warehouse}")"

product="$(
  curl --fail-with-body --silent --show-error \
    --request POST "${api_url}/api/v1/products" \
    --header "Authorization: Bearer ${token}" \
    --header "Idempotency-Key: smoke-product-${run_id}" \
    --header "Content-Type: application/json" \
    --data "$(jq -n --arg sku "SMOKE-${run_id}" \
      '{sku: $sku, name: "Smoke Test Product"}')"
)"
product_id="$(jq --exit-status --raw-output '.id' <<<"${product}")"

curl --fail-with-body --silent --show-error \
  --request POST "${api_url}/api/v1/stocks/adjustments" \
  --header "Authorization: Bearer ${token}" \
  --header "Idempotency-Key: smoke-receipt-${run_id}" \
  --header "Content-Type: application/json" \
  --data "$(jq -n \
    --arg warehouseId "${warehouse_id}" \
    --arg productId "${product_id}" \
    --arg referenceId "smoke-receipt-${run_id}" \
    '{warehouseId: $warehouseId, productId: $productId, type: "RECEIPT",
      quantity: 10, referenceId: $referenceId}')" >/dev/null

reservation_payload="$(
  jq -n \
    --arg orderReference "smoke-order-${run_id}" \
    --arg warehouseId "${warehouse_id}" \
    --arg productId "${product_id}" \
    '{orderReference: $orderReference, warehouseId: $warehouseId,
      expiresInSeconds: 300, lines: [{productId: $productId, quantity: 4}]}'
)"
reservation="$(
  curl --fail-with-body --silent --show-error \
    --request POST "${api_url}/api/v1/reservations" \
    --header "Authorization: Bearer ${token}" \
    --header "Idempotency-Key: smoke-reservation-${run_id}" \
    --header "Content-Type: application/json" \
    --data "${reservation_payload}"
)"
reservation_id="$(jq --exit-status --raw-output '.id' <<<"${reservation}")"

replayed_id="$(
  curl --fail-with-body --silent --show-error \
    --request POST "${api_url}/api/v1/reservations" \
    --header "Authorization: Bearer ${token}" \
    --header "Idempotency-Key: smoke-reservation-${run_id}" \
    --header "Content-Type: application/json" \
    --data "${reservation_payload}" |
    jq --exit-status --raw-output '.id'
)"
[[ "${replayed_id}" == "${reservation_id}" ]]

curl --fail-with-body --silent --show-error \
  --request POST "${api_url}/api/v1/reservations/${reservation_id}/commit" \
  --header "Authorization: Bearer ${token}" \
  --header "Idempotency-Key: smoke-commit-${run_id}" |
  jq --exit-status '.status == "COMMITTED"' >/dev/null

curl --fail-with-body --silent --show-error \
  --get "${api_url}/api/v1/stocks" \
  --header "Authorization: Bearer ${token}" \
  --data-urlencode "warehouseId=${warehouse_id}" \
  --data-urlencode "sku=SMOKE-${run_id}" |
  jq --exit-status \
    '.items | length == 1 and .[0].onHand == 6 and .[0].reserved == 0' >/dev/null

kafka_events="$(
  docker compose exec -T kafka \
    /opt/kafka/bin/kafka-console-consumer.sh \
    --bootstrap-server kafka:9092 \
    --topic inventory.events.v1 \
    --from-beginning \
    --max-messages 3 \
    --timeout-ms 30000
)"
jq --slurp --exit-status --arg reservationId "${reservation_id}" \
  'any(.[]; .reservationId == $reservationId and .status == "COMMITTED")' \
  <<<"${kafka_events}" >/dev/null

echo "Smoke test passed: health, authentication, inventory workflow, and Kafka publication"
