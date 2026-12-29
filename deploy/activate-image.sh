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
"${compose[@]}" up -d --pull never --wait --wait-timeout 270 api
actual=$("${docker_cmd[@]}" inspect --format '{{.Image}}' ingoboka-api)
[[ "$actual" == "$expected" ]] || { echo "Running API image mismatch"; exit 1; }
# Re-resolve the new API container address and remount the Nginx config.
"${compose[@]}" up -d --no-deps --force-recreate nginx
curl -fsS --retry 15 --retry-connrefused --retry-delay 4 http://127.0.0.1/actuator/health >/dev/null
echo "Healthy API verified for $1 ($actual)"
rm -f api.tar.gz deployment.tar deployment.tar.sha256 image.id
