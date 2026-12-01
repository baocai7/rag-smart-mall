#!/bin/sh
# 启用遇错退出和未定义变量检查，前置校验失败时不继续导入。
set -eu

# 确定当前种子脚本的绝对目录，避免依赖调用时的工作目录。
script_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
# 由脚本位置定位后端根目录。
backend_dir=$(CDPATH= cd -- "$script_dir/../.." && pwd)
# 定位仓库根目录，用来寻找演示商品图片。
repo_dir=$(CDPATH= cd -- "$backend_dir/.." && pwd)
# 优先使用第一个参数指定的环境文件，否则使用后端部署目录的默认文件。
env_file=${1:-"$backend_dir/deploy/.env"}
# 选定后端 Docker Compose 部署定义。
compose_file="$backend_dir/deploy/docker-compose.yml"
# 定位本脚本负责的演示数据 SQL 文件。
sql_file="$script_dir/catalog-demo.sql"
# 优先使用 DEMO_ASSET_DIR 指定的图片目录，否则使用原型商品素材目录。
asset_dir=${DEMO_ASSET_DIR:-"$repo_dir/mall-ui-prototype/assets/products"}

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
compose() {
  # 保留调用者的参数列表，并使用同一组目标部署配置。
  docker compose --env-file "$env_file" -f "$compose_file" "$@"
}

# 取得显式环境名称，后续只允许 dev。
environment_name=${SMART_MALL_ENVIRONMENT:-}
# 从 Compose 解析后的 MySQL 服务配置提取数据库名，用于确认真实目标。
database_name=$(compose config --format json | jq -er '.services.mysql.environment.MYSQL_DATABASE')
# 从 Compose 解析后的 MinIO 初始化服务配置提取桶名。
bucket_name=$(compose config --format json | jq -er '.services["minio-init"].environment.MINIO_BUCKET')

# 只有显式声明 dev 环境才允许写入演示数据。
if [ "$environment_name" != "dev" ]; then
  # 向标准错误输出当前前置校验失败原因。
  echo "Catalog demo seed is restricted to SMART_MALL_ENVIRONMENT=dev." >&2
  # 以失败退出码终止脚本，不执行后续演示数据写入。
  exit 1
fi

# 把数据库名转成小写，再统一拒绝包含 prod 或 staging 的目标。
database_lower=$(printf '%s' "$database_name" | tr '[:upper:]' '[:lower:]')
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

# 限制桶名字符，后续将其写入 SQL 变量前先阻止不允许的输入。
case "$bucket_name" in
  # 拒绝空桶名以及字母、数字、点和连字符以外的字符。
  ''|*[!A-Za-z0-9.-]*)
    # 向标准错误输出当前前置校验失败原因。
    echo "MINIO_BUCKET contains unsupported characters." >&2
    # 以失败退出码终止脚本，不执行后续演示数据写入。
    exit 1
    ;;
esac

# 逐一检查本组演示商品引用的全部图片。
for asset in backpack.jpg earbuds.jpg headphones-silver.jpg headphones.jpg keyboard.jpg lamp.jpg smartwatch.jpg speaker.jpg wired-headphones.jpg; do
  # 逐张检查演示图片存在，避免导入后商品图片缺失。
  if [ ! -f "$asset_dir/$asset" ]; then
    # 向标准错误输出当前前置校验失败原因。
    echo "Missing demo asset: $asset_dir/$asset" >&2
    # 以失败退出码终止脚本，不执行后续演示数据写入。
    exit 1
  fi
done

# 检查 MySQL 服务正在运行，缺失时停止导入。
if ! compose ps --status running --services | grep -qx mysql; then
  # 向标准错误输出当前前置校验失败原因。
  echo "The smart-mall MySQL Compose service is not running." >&2
  # 以失败退出码终止脚本，不执行后续演示数据写入。
  exit 1
fi
# 检查 MinIO 服务正在运行，缺失时停止导入。
if ! compose ps --status running --services | grep -qx minio; then
  # 向标准错误输出当前前置校验失败原因。
  echo "The smart-mall MinIO Compose service is not running." >&2
  # 以失败退出码终止脚本，不执行后续演示数据写入。
  exit 1
fi

# 启动一次性的 MinIO 初始化容器，任务结束后 Compose 会删除该临时容器。
# 将演示素材目录只读挂载为 /seed-assets；不启动其他依赖服务。
# 子 shell 使用容器内凭据设置 MinIO 别名，确保桶存在且禁止匿名访问，再上传每张演示图片。
# 以下多行命令与引号中的子脚本保持原样；实际执行会向目标对象存储写入文件。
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
  # 先写入已经过字符白名单校验的演示桶名，供后续商品 SQL 引用。
  printf "SET @demo_bucket = '%s';\n" "$bucket_name"
  # 把完整商品演示 SQL 接到桶名设置语句后，一并传给下方 MySQL 命令。
  sed -n '1,$p' "$sql_file"
# 将前面组成的 SQL 通过标准输入送入目标 MySQL 容器执行。
# 子 shell 使用容器内凭据，并启用 UTF-8 与警告输出；此处会写入演示数据库。
} | compose exec -T mysql sh -c '
  MYSQL_PWD="$MYSQL_PASSWORD" exec mysql \
    --default-character-set=utf8mb4 \
    --show-warnings \
    -u"$MYSQL_USER" "$MYSQL_DATABASE"
'

# 在目标 MySQL 容器执行只读数量查询，输出本组演示数据的导入概况。
# 子 shell 通过 MYSQL_PWD 传递容器内密码；-Nse 只输出查询结果，不显示列标题。
compose exec -T mysql sh -c '
  MYSQL_PWD="$MYSQL_PASSWORD" exec mysql \
    --default-character-set=utf8mb4 \
    -u"$MYSQL_USER" "$MYSQL_DATABASE" \
    -Nse "SELECT CONCAT(\"catalog demo: products=\", COUNT(*), \"; on_sale=\", SUM(status = '\''ON_SALE'\'')) FROM mall_product WHERE product_no LIKE '\''DEMO-SPU-%'\''"
'
