# Docker 操作指南

> 适用范围：`rag-smart-mall` 本地开发环境
> 配置真源：`backend/deploy/docker-compose.yml`
> 原则：只操作 `smart-mall-*` 项目资源，不删除或修改机器上已有的其他容器、网络和数据卷。

## 一、前置条件

- macOS 已安装并启动 Docker Desktop。
- 后端项目位于 `/Users/ahs/Documents/毕设/backend`。
- 所有命令默认在 `backend` 目录执行。
- 本地凭据写入 `backend/deploy/.env`，该文件不得提交或发送给他人。
- 如果终端找不到 `docker`，可使用 Docker Desktop 自带 CLI：`/Applications/Docker.app/Contents/Resources/bin/docker`。

进入工作目录：

```bash
cd /Users/ahs/Documents/毕设/backend
```

检查 Docker Desktop 是否可用：

```bash
docker version
docker info
```

若出现 `docker.sock: no such file or directory` 或无法连接 daemon，应先启动 Docker Desktop，等待状态显示运行后重试。不要通过删除卷、删除容器或重置 Docker 数据来处理该错误。

## 二、首次配置

复制可提交的模板，生成只在本机使用的配置：

```bash
cp deploy/env.example deploy/.env
```

在 `deploy/.env` 中填写本地开发凭据。至少需要设置：

- `MYSQL_PASSWORD`
- `MYSQL_ROOT_PASSWORD`
- `REDIS_PASSWORD`
- `MINIO_ACCESS_KEY`
- `MINIO_SECRET_KEY`

后续接入认证、PII 加密和模型服务时，再设置对应的 JWT、PII 和模型变量。不得把真实值写入 `env.example`、Compose 文件、Java 配置或文档。

确认本地环境文件被 Git 忽略：

```bash
git check-ignore -v backend/deploy/.env
```

若当前目录已经是 `backend`，使用：

```bash
git check-ignore -v deploy/.env
```

## 三、Compose 配置校验

每次修改 Compose 或 `.env` 后先做静态校验：

```bash
docker compose \
  --env-file deploy/.env \
  -f deploy/docker-compose.yml \
  config --quiet
```

`config --quiet` 成功且没有输出即代表 YAML、变量和 Compose 模型通过静态解析。不要将不带 `--quiet` 的完整 `config` 输出贴到公开渠道，因为展开后的内容可能包含本地凭据。

## 四、镜像拉取与启动

拉取固定版本镜像：

```bash
docker compose \
  --env-file deploy/.env \
  -f deploy/docker-compose.yml \
  pull
```

启动默认基础设施：

```bash
docker compose \
  --env-file deploy/.env \
  -f deploy/docker-compose.yml \
  up -d
```

默认启动 MySQL、Redis、Elasticsearch、Kibana、MinIO 和一次性 `minio-init`。`smart-mall-app` 与 `mall-ops-mcp` 属于 `apps` profile，不会被上述命令启动。

查看状态：

```bash
docker compose \
  --env-file deploy/.env \
  -f deploy/docker-compose.yml \
  ps -a
```

预期结果：

- MySQL、Redis、Elasticsearch、MinIO 为 `healthy`；
- Kibana 为运行状态，稍后访问状态接口应为 `available`；
- `minio-init` 为 `Exited (0)`，这是一次性初始化成功，不是故障；
- 容器名称均以 `smart-mall-` 开头。

## 五、日常启动、停止和重启

启动已经创建的项目容器：

```bash
docker compose --env-file deploy/.env -f deploy/docker-compose.yml start
```

停止容器并保留容器、网络和全部数据：

```bash
docker compose --env-file deploy/.env -f deploy/docker-compose.yml stop
```

重启全部默认服务：

```bash
docker compose --env-file deploy/.env -f deploy/docker-compose.yml restart
```

只重启一个服务，例如 Redis：

```bash
docker compose --env-file deploy/.env -f deploy/docker-compose.yml restart redis
```

删除项目容器和 Compose 默认网络，但保留命名卷数据：

```bash
docker compose --env-file deploy/.env -f deploy/docker-compose.yml down
```

`down` 后再次执行 `up -d` 会用原命名卷恢复数据。正常开发优先使用 `stop`；需要重建容器或网络时才使用 `down`。

> **禁止对有效环境执行 `docker compose down -v`。** `-v` 会删除 MySQL、Redis、Elasticsearch 和 MinIO 命名卷，数据可能无法恢复。

## 六、单个服务操作

只启动 MySQL：

```bash
docker compose --env-file deploy/.env -f deploy/docker-compose.yml up -d mysql
```

启动对象存储并执行桶初始化：

```bash
docker compose --env-file deploy/.env -f deploy/docker-compose.yml up -d minio minio-init
```

重新执行幂等桶初始化：

```bash
docker start -a smart-mall-minio-init
```

构建并启动应用容器时必须显式启用 profile：

```bash
docker compose \
  --env-file deploy/.env \
  -f deploy/docker-compose.yml \
  --profile apps \
  up -d --build
```

本地日常开发仍推荐只用 Docker 运行中间件，在 IntelliJ IDEA 中用 `dev` profile 启动 Java 服务，便于断点调试。

## 七、日志和健康检查

查看全部服务最近日志并持续跟踪：

```bash
docker compose \
  --env-file deploy/.env \
  -f deploy/docker-compose.yml \
  logs --tail=200 -f
```

查看单个服务日志：

```bash
docker compose --env-file deploy/.env -f deploy/docker-compose.yml logs --tail=200 mysql
docker compose --env-file deploy/.env -f deploy/docker-compose.yml logs --tail=200 elasticsearch
docker compose --env-file deploy/.env -f deploy/docker-compose.yml logs --tail=200 minio-init
```

检查 Elasticsearch：

```bash
curl -fsS http://127.0.0.1:9200/_cluster/health
```

检查 Kibana：

```bash
curl -fsS http://127.0.0.1:5601/api/status
```

检查 MinIO：

```bash
curl -fsS http://127.0.0.1:9000/minio/health/live
```

应用从 IntelliJ IDEA 启动后检查主应用：

```bash
curl -fsS http://127.0.0.1:8080/actuator/health
```

## 八、进入 MySQL 和 Redis

进入 MySQL 客户端，密码在提示后手动输入，避免出现在终端历史中：

```bash
docker exec -it smart-mall-mysql sh -c \
  'exec mysql -u"$MYSQL_USER" -p "$MYSQL_DATABASE"'
```

常用只读核验 SQL：

```sql
SELECT VERSION();
SHOW TABLES;
SELECT installed_rank, version, description, success
FROM flyway_schema_history
ORDER BY installed_rank;
```

进入 Redis 容器并通过交互方式输入密码：

```bash
docker exec -it smart-mall-redis redis-cli --askpass
```

连接后执行：

```text
PING
INFO server
```

## 九、数据库迁移与应用启动顺序

推荐顺序：

1. 启动 Docker Desktop。
2. 执行 Compose 静态配置校验。
3. 启动默认基础设施。
4. 等待 MySQL、Redis、Elasticsearch、MinIO 健康，确认 `minio-init` 退出码为 0。
5. 在 IntelliJ IDEA 中以 `dev` profile 启动 `smart-mall-app`。
6. Flyway 随主应用启动执行尚未应用的迁移。
7. 查看 `flyway_schema_history` 和应用健康检查。
8. 再启动 `mall-ops-mcp`，按默认安全策略验证端点。

对已有迁移文件只能修复尚未发布且确认未被共享环境执行的错误。已经进入共享环境的 V1/V2/V3 不应直接改写，应新增更高版本迁移。执行结构变更前必须先备份数据库并评估回滚方案。

## 十、MySQL 备份与恢复

创建本地备份目录：

```bash
mkdir -p backend-backups
```

在 `backend` 目录导出数据库。密码从容器环境中读取，不会写入命令行参数：

```bash
docker exec smart-mall-mysql sh -c \
  'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines --triggers "$MYSQL_DATABASE"' \
  > backend-backups/smart_mall.sql
```

确认备份文件非空后再进行迁移：

```bash
ls -lh backend-backups/smart_mall.sql
```

恢复会覆盖或追加目标库中的数据，必须先确认目标容器和数据库。恢复示例：

```bash
docker exec -i smart-mall-mysql sh -c \
  'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" "$MYSQL_DATABASE"' \
  < backend-backups/smart_mall.sql
```

备份可能含用户信息和密钥材料，`backend-backups/` 仅保存在受控本机，不得提交 Git。恢复前应再备份当前状态。

## 十一、镜像、容器、网络和卷检查

只读查看命令：

```bash
docker images
docker ps -a
docker network ls
docker volume ls
```

查看单个项目容器详情：

```bash
docker inspect smart-mall-mysql
```

Compose 创建的卷通常带项目名前缀，例如 `smart-mall_mysql-data`。在没有完成备份并明确确认卷用途前，不得执行 `docker volume rm` 或清理全部未使用卷。

## 十二、端口与常见故障

默认端口：

| 服务 | 宿主端口 |
|---|---:|
| MySQL | 3306 |
| Redis | 6379 |
| Elasticsearch | 9200 |
| Kibana | 5601 |
| MinIO API | 9000 |
| MinIO Console | 9001 |
| 主应用 | 8080 |
| MCP | 8081 |

端口被占用时，优先在 `deploy/.env` 中只调整宿主端口，例如把 `MYSQL_PORT` 改为其他空闲端口；不要修改容器内固定端口。随后同步应用的本地连接配置并重新执行 Compose 校验。

常见问题：

| 现象 | 检查与处理 |
|---|---|
| 无法连接 Docker daemon | 启动 Docker Desktop，等待完全就绪后执行 `docker info` |
| `.env` 变量缺失 | 对照 `deploy/env.example` 补齐必填值，再执行 `config --quiet` |
| 容器反复重启 | 使用 `ps -a` 和对应服务 `logs --tail=200` 定位配置或资源问题 |
| MySQL 不健康 | 查看 MySQL 日志，确认卷可用、密码变量存在且端口未冲突 |
| Elasticsearch 启动慢 | 等待健康检查；确认 Docker Desktop 分配的内存足够，开发默认堆为 512 MB |
| Kibana 暂时不可用 | 先确认 Elasticsearch 健康，再查看 Kibana 日志 |
| `minio-init` 为 Exited | 退出码 0 是成功；非 0 才查看日志并重新执行初始化 |
| Docker Hub 拉取超时 | 保留固定镜像标签后重试；必要时配置可信镜像源，不要改用不明来源的同名镜像 |
| 应用连接失败 | 确认 IDEA 使用宿主地址 `127.0.0.1`；应用容器内才使用服务名 `mysql/redis/elasticsearch/minio` |

## 十三、高风险操作清单

未经备份和明确确认，不得执行：

```text
docker compose down -v
docker volume rm <volume>
docker system prune --volumes
docker rm -f <unknown-container>
docker rmi -f <unknown-image>
```

也不得：

- 操作不以 `smart-mall-` 命名且用途未确认的旧容器；
- 删除用途未确认的 Docker 命名卷；
- 把开发环境关闭安全功能的 Elasticsearch 配置用于生产；
- 把 MySQL、Redis、Elasticsearch、MinIO 或 MCP 端口直接暴露到公网；
- 在日志、截图、提交记录或问题描述中暴露 `.env` 内容。

## 十四、每次提交前检查

```bash
cd /Users/ahs/Documents/毕设
git status --short
git check-ignore -v backend/deploy/.env
git diff --check
```

确认暂存区不包含 `.env`、数据库导出、Docker 数据、`target/`、`node_modules/`、IDE 缓存或真实密钥后，再提交和推送。
