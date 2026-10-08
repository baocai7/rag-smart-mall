#!/bin/sh
set -eu

script_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
backend_dir=$(CDPATH= cd -- "$script_dir/../.." && pwd)
env_file=${1:-"$backend_dir/deploy/.env"}
compose_file="$backend_dir/deploy/docker-compose.yml"
sql_file="$script_dir/rag-observability-demo.sql"

if [ ! -f "$env_file" ]; then
  echo "Missing environment file: $env_file" >&2
  exit 1
fi
if ! command -v jq >/dev/null 2>&1; then
  echo "jq is required to read the resolved Docker Compose target safely." >&2
  exit 1
fi

compose() { docker compose --env-file "$env_file" -f "$compose_file" "$@"; }
environment_name=${SMART_MALL_ENVIRONMENT:-}
database_name=$(compose config --format json | jq -er '.services.mysql.environment.MYSQL_DATABASE')
database_lower=$(printf '%s' "$database_name" | tr '[:upper:]' '[:lower:]')

if [ "$environment_name" != "dev" ]; then
  echo "RAG observability demo seed is restricted to SMART_MALL_ENVIRONMENT=dev." >&2
  exit 1
fi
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
if ! compose ps --status running --services | grep -qx mysql; then
  echo "The smart-mall MySQL Compose service is not running." >&2
  exit 1
fi

compose exec -T mysql sh -c '
  MYSQL_PWD="$MYSQL_PASSWORD" exec mysql \
    --default-character-set=utf8mb4 --show-warnings \
    -u"$MYSQL_USER" "$MYSQL_DATABASE"
' < "$sql_file"

compose exec -T mysql sh -c '
  MYSQL_PWD="$MYSQL_PASSWORD" exec mysql \
    --default-character-set=utf8mb4 -u"$MYSQL_USER" "$MYSQL_DATABASE" \
    -Nse "SELECT CONCAT(\"RAG demo: sessions=\", (SELECT COUNT(*) FROM ai_chat_session WHERE id = 88051001), \"; citations=\", (SELECT COUNT(*) FROM ai_message_citation WHERE message_id = 88052002), \"; eval_cases=\", (SELECT COUNT(*) FROM ai_eval_case WHERE dataset_id = 88056001))"
'
