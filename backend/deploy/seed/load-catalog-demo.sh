#!/bin/sh
set -eu

script_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
backend_dir=$(CDPATH= cd -- "$script_dir/../.." && pwd)
repo_dir=$(CDPATH= cd -- "$backend_dir/.." && pwd)
env_file=${1:-"$backend_dir/deploy/.env"}
compose_file="$backend_dir/deploy/docker-compose.yml"
sql_file="$script_dir/catalog-demo.sql"
asset_dir=${DEMO_ASSET_DIR:-"$repo_dir/mall-ui-prototype/assets/products"}

if [ ! -f "$env_file" ]; then
  echo "Missing environment file: $env_file" >&2
  exit 1
fi

if ! command -v jq >/dev/null 2>&1; then
  echo "jq is required to read the resolved Docker Compose target safely." >&2
  exit 1
fi

compose() {
  docker compose --env-file "$env_file" -f "$compose_file" "$@"
}

environment_name=${SMART_MALL_ENVIRONMENT:-}
database_name=$(compose config --format json | jq -er '.services.mysql.environment.MYSQL_DATABASE')
bucket_name=$(compose config --format json | jq -er '.services["minio-init"].environment.MINIO_BUCKET')

if [ "$environment_name" != "dev" ]; then
  echo "Catalog demo seed is restricted to SMART_MALL_ENVIRONMENT=dev." >&2
  exit 1
fi

database_lower=$(printf '%s' "$database_name" | tr '[:upper:]' '[:lower:]')
case "$database_lower" in
  *prod*|*staging*)
    echo "Refusing to seed a production-like database name: $database_name" >&2
    exit 1
    ;;
esac

if [ "${DEMO_SEED_CONFIRM:-}" != "$database_name" ]; then
  echo "Set DEMO_SEED_CONFIRM=$database_name to confirm the target database." >&2
  exit 1
fi

case "$bucket_name" in
  ''|*[!A-Za-z0-9.-]*)
    echo "MINIO_BUCKET contains unsupported characters." >&2
    exit 1
    ;;
esac

for asset in backpack.jpg earbuds.jpg headphones-silver.jpg headphones.jpg keyboard.jpg lamp.jpg smartwatch.jpg speaker.jpg wired-headphones.jpg; do
  if [ ! -f "$asset_dir/$asset" ]; then
    echo "Missing demo asset: $asset_dir/$asset" >&2
    exit 1
  fi
done

if ! compose ps --status running --services | grep -qx mysql; then
  echo "The smart-mall MySQL Compose service is not running." >&2
  exit 1
fi
if ! compose ps --status running --services | grep -qx minio; then
  echo "The smart-mall MinIO Compose service is not running." >&2
  exit 1
fi

compose run --rm --no-deps \
  -v "$asset_dir:/seed-assets:ro" \
  --entrypoint /bin/sh minio-init -c '
    set -eu
    mc alias set local http://minio:9000 "$MINIO_ACCESS_KEY" "$MINIO_SECRET_KEY"
    mc mb --ignore-existing "local/$MINIO_BUCKET"
    mc anonymous set none "local/$MINIO_BUCKET"
    for asset in /seed-assets/*.jpg; do
      mc cp "$asset" "local/$MINIO_BUCKET/demo/catalog/$(basename "$asset")"
    done
  '

{
  printf "SET @demo_bucket = '%s';\n" "$bucket_name"
  sed -n '1,$p' "$sql_file"
} | compose exec -T mysql sh -c '
  MYSQL_PWD="$MYSQL_PASSWORD" exec mysql \
    --default-character-set=utf8mb4 \
    --show-warnings \
    -u"$MYSQL_USER" "$MYSQL_DATABASE"
'

compose exec -T mysql sh -c '
  MYSQL_PWD="$MYSQL_PASSWORD" exec mysql \
    --default-character-set=utf8mb4 \
    -u"$MYSQL_USER" "$MYSQL_DATABASE" \
    -Nse "SELECT CONCAT(\"catalog demo: products=\", COUNT(*), \"; on_sale=\", SUM(status = '\''ON_SALE'\'')) FROM mall_product WHERE product_no LIKE '\''DEMO-SPU-%'\''"
'
