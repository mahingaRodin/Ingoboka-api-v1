#!/usr/bin/env bash
# Run in the EC2 deployment directory. Keep the host .env private.
set -euo pipefail
[[ "$1" =~ ^[0-9a-f]{40}$ ]] || exit 1
test -f .env || { echo "Missing server .env"; exit 1; }
docker_cmd=(docker)
if ! docker info >/dev/null 2>&1; then docker_cmd=(sudo docker); fi
image="ingoboka-api:$1"
tar -xf deployment.tar ./api.tar.gz ./image.id
"${docker_cmd[@]}" load -i api.tar.gz
expected=$(cat image.id)
[[ "$expected" =~ ^sha256:[0-9a-f]{64}$ ]]
[[ $("${docker_cmd[@]}" image inspect --format '{{.Id}}' "$image") == "$expected" ]]
[[ $("${docker_cmd[@]}" image inspect --format '{{.Architecture}}' "$image") == $("${docker_cmd[@]}" version --format '{{.Server.Arch}}') ]]
tar -xf deployment.tar ./docker-compose.yml ./nginx.conf
compose=("${docker_cmd[@]}" compose -f docker-compose.yml)
"${compose[@]}" config --images | grep -Fx "$image"
"${compose[@]}" up -d --pull never --wait --wait-timeout 270 api ussd-sandbox
actual=$("${docker_cmd[@]}" inspect --format '{{.Image}}' ingoboka-api)
[[ "$actual" == "$expected" ]] || { echo "Running API image mismatch"; exit 1; }
# Re-resolve the new API container address and remount the Nginx config.
"${compose[@]}" up -d --no-deps --force-recreate nginx
# Nginx can reset an accepted connection before its workers are ready.
for attempt in {1..16}; do
  if response=$(curl -fsS --connect-timeout 2 --max-time 5 -w '%{http_code}' http://127.0.0.1/actuator/health) \
    && [[ "$response" == *200 ]] \
    && grep -Eq '"status"[[:space:]]*:[[:space:]]*"UP"' <<< "$response"; then
    break
  fi
  if (( attempt == 16 )); then
    echo "API did not return HTTP 200 and UP through Nginx" >&2
    exit 1
  fi
  echo "Waiting for Nginx health check (attempt $attempt/16)"
  sleep 4
done
menu=$(curl -fsS --max-time 10 http://127.0.0.1/api/v1/ussd/callback \
  --data-urlencode "serviceCode=*384*36408#" --data-urlencode "sessionId=release-$1" \
  --data-urlencode "phoneNumber=+250780000001" --data-urlencode "text=")
[[ "$menu" == "CON Ingoboka DEMO"* ]] || { echo "Sandbox callback failed"; exit 1; }
echo "Isolated USSD menu verified"
echo "Healthy API verified for $1 ($actual)"
rm -f api.tar.gz deployment.tar deployment.tar.sha256 image.id
