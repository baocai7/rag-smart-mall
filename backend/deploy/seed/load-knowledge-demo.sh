#!/bin/sh
# 启用遇错退出和未定义变量检查，前置校验失败时不继续导入。
set -eu

# 确定当前种子脚本的绝对目录，避免依赖调用时的工作目录。
script_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
# 由脚本位置定位后端根目录。
backend_dir=$(CDPATH= cd -- "$script_dir/../.." && pwd)
# 优先使用第一个参数指定的环境文件，否则使用后端部署目录的默认文件。
env_file=${1:-"$backend_dir/deploy/.env"}
# 选定后端 Docker Compose 部署定义。
compose_file="$backend_dir/deploy/docker-compose.yml"
# 定位本脚本负责的演示数据 SQL 文件。
sql_file="$script_dir/knowledge-demo.sql"

# 环境文件不存在时立即拒绝，避免连接到非预期配置。
if [ ! -f "$env_file" ]; then
  # 向标准错误输出当前前置校验失败原因。
  echo "Missing environment file: $env_file" >&2
  # 以失败退出码终止脚本，不执行后续演示数据写入。
  exit 1
fi
# 要求 jq 可用，以结构化方式读取 Compose 解析结果。
if ! command -v jq >/dev/null 2>&1; then
  # 向标准错误输出当前前置校验失败原因。
  echo "jq is required to read the resolved Docker Compose target safely." >&2
  # 以失败退出码终止脚本，不执行后续演示数据写入。
  exit 1
fi

# 统一封装 Compose 调用，把选定的环境文件和部署定义传给每个后续命令。
compose() { docker compose --env-file "$env_file" -f "$compose_file" "$@"; }
# 取得显式环境名称，后续只允许 dev。
environment_name=${SMART_MALL_ENVIRONMENT:-}
# 从 Compose 解析后的 MySQL 服务配置提取数据库名，用于确认真实目标。
database_name=$(compose config --format json | jq -er '.services.mysql.environment.MYSQL_DATABASE')
# 把数据库名转成小写，再统一拒绝包含 prod 或 staging 的目标。
database_lower=$(printf '%s' "$database_name" | tr '[:upper:]' '[:lower:]')

# 只有显式声明 dev 环境才允许写入演示数据。
if [ "$environment_name" != "dev" ]; then
  # 向标准错误输出当前前置校验失败原因。
  echo "Knowledge demo seed is restricted to SMART_MALL_ENVIRONMENT=dev." >&2
  # 以失败退出码终止脚本，不执行后续演示数据写入。
  exit 1
fi
# 按数据库名称再加一道目标限制，避免误写生产或预发布数据。
case "$database_lower" in
  # 任意包含 prod 或 staging 的数据库名称都会进入拒绝分支。
  *prod*|*staging*)
    # 向标准错误输出当前前置校验失败原因。
    echo "Refusing to seed a production-like database name: $database_name" >&2
    # 以失败退出码终止脚本，不执行后续演示数据写入。
    exit 1
    ;;
esac
# 要求确认值与解析出的目标数据库名完全一致。
if [ "${DEMO_SEED_CONFIRM:-}" != "$database_name" ]; then
  # 向标准错误输出当前前置校验失败原因。
  echo "Set DEMO_SEED_CONFIRM=$database_name to confirm the target database." >&2
  # 以失败退出码终止脚本，不执行后续演示数据写入。
  exit 1
fi
# 检查 MySQL 服务正在运行，缺失时停止导入。
if ! compose ps --status running --services | grep -qx mysql; then
  # 向标准错误输出当前前置校验失败原因。
  echo "The smart-mall MySQL Compose service is not running." >&2
  # 以失败退出码终止脚本，不执行后续演示数据写入。
  exit 1
fi

# 把演示 SQL 送入目标 MySQL 容器，按 UTF-8 执行并显示数据库警告。
# 子 shell 从容器环境取得数据库账号；执行该步骤会修改目标数据库中的演示数据。
compose exec -T mysql sh -c '
  MYSQL_PWD="$MYSQL_PASSWORD" exec mysql \
    --default-character-set=utf8mb4 --show-warnings \
    -u"$MYSQL_USER" "$MYSQL_DATABASE"
' < "$sql_file"

# 在目标 MySQL 容器执行只读数量查询，输出本组演示数据的导入概况。
# 子 shell 通过 MYSQL_PWD 传递容器内密码；-Nse 只输出查询结果，不显示列标题。
compose exec -T mysql sh -c '
  MYSQL_PWD="$MYSQL_PASSWORD" exec mysql \
    --default-character-set=utf8mb4 -u"$MYSQL_USER" "$MYSQL_DATABASE" \
    -Nse "SELECT CONCAT(\"knowledge demo: sources=\", COUNT(*), \"; active_versions=\", (SELECT COUNT(*) FROM ai_knowledge_version WHERE id = 88042002), \"; chunks=\", (SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id = 88042002)) FROM ai_knowledge_source WHERE source_code = \"DEMO-KNOWLEDGE-HEADPHONES\""
'
