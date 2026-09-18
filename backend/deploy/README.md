# 本地部署基线

本目录使用 Docker Compose 提供项目专用的本地运行时基础设施，不复用或修改机器上已有的 MySQL、Redis、Elasticsearch、Kibana 容器和数据卷。

完整的日常启停、健康检查、日志、备份恢复、故障排查和高风险操作说明见 [`../../docs/05-评审与报告/Docker操作指南.md`](../../docs/05-评审与报告/Docker操作指南.md)。

## 组件版本

| 组件 | 镜像 |
|---|---|
| MySQL | `mysql:8.0.36` |
| Redis | `redis:7.2.14-alpine` |
| Elasticsearch | `docker.elastic.co/elasticsearch/elasticsearch:8.15.3` |
| Kibana | `docker.elastic.co/kibana/kibana:8.15.3` |
| MinIO | `minio/minio:RELEASE.2025-09-07T16-13-09Z` |
| MinIO Client | `minio/mc:RELEASE.2025-08-13T08-35-41Z` |

所有宿主端口只绑定 `127.0.0.1`。MySQL、Redis、Elasticsearch 和 MinIO 使用独立命名卷；`minio-init` 幂等创建私有桶并关闭匿名访问。

## 启动

```bash
cd backend/deploy
cp env.example .env
# 填写 .env 中本地开发凭据；不要提交该文件
docker compose --env-file .env -f docker-compose.yml config
docker compose --env-file .env -f docker-compose.yml pull
docker compose --env-file .env -f docker-compose.yml up -d
docker compose --env-file .env -f docker-compose.yml ps -a
```

默认不启动 `apps` profile。主应用建议从 IntelliJ IDEA 使用 `dev` profile 启动；如需连同应用容器一起构建，显式增加 `--profile apps`。

停止基础设施但保留数据：

```bash
docker compose --env-file .env -f docker-compose.yml stop
```

不要在包含有效数据时执行 `down -v`。生产环境不得沿用示例凭据、关闭 Elasticsearch 安全功能或直接暴露 MCP 协议端点。
