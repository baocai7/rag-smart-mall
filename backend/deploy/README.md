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

MinIO 客户端的连接、写入、读取超时分别默认 `2s`、`5s`、`5s`，可通过
`MINIO_CONNECT_TIMEOUT`、`MINIO_WRITE_TIMEOUT`、`MINIO_READ_TIMEOUT` 调整，最小为 1 毫秒。
这些值约束网络操作，不表示整个上传请求的总时限。服务失联时上传返回 503，文件元数据为
`FAILED`；无附件下单继续可用。知识索引读取文件或 Embedding 暂时不可用时进入
`RETRY_WAIT`，沿用任务的 `max_retry` 与 30 秒指数退避（最高 15 分钟）；次数耗尽后保留
`FAILED`。额度耗尽、维度错误和损坏文档仍需处理原因后按已有管理流程决定是否重试。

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

## 中文知识索引：IK 8.15.3

IK 使用项目镜像 `smart-mall-elasticsearch:8.15.3-ik`。Dockerfile 固定 ES/插件版本和官方安装包 SHA-256；插件在镜像内安装，不向宿主机安装软件。官方发布页已改用 `get.infini.cloud` 下载，旧 GitHub 版本下载地址不可用。

从本目录执行：

```bash
docker compose --env-file .env -f docker-compose.yml -f docker-compose.ik.yml build elasticsearch
docker compose --env-file .env -f docker-compose.yml -f docker-compose.ik.yml up -d --no-deps --no-build --wait --wait-timeout 60 elasticsearch
docker exec smart-mall-elasticsearch bin/elasticsearch-plugin list
curl -fsS http://127.0.0.1:9200/_analyze -H 'Content-Type: application/json' -d '{"analyzer":"ik_smart","text":"智能购物商城商品售后说明"}'
```

两个 Compose 文件顺序固定；日后 `up`、重建 ES 和 `build` 时保持带上 IK override，防止恢复成没有插件的基础镜像。`up` 只重建 ES 容器并复用 `smart-mall_elasticsearch-data`，会短暂中断 ES。不要执行 `down -v`。

回退到无 IK 基础镜像：仅在没有使用 IK 的索引时可省略 override 重建 ES；已有 IK mapping 时应保留插件并通过新索引版本迁移，不能直接卸载插件。

## 百炼 Embedding

已选择中国内地百炼兼容端点 `https://dashscope.aliyuncs.com/compatible-mode/v1`、模型 `text-embedding-v4` 和预期维度 1024。Key 必须来自同一区域，填入被忽略的 `deploy/.env` 的 `MODEL_EMBEDDING_API_KEY`。若账号属于其他区域，须同时修改地址和对应区域 Key，不能混用。

`env.example` 提供非敏感配置，Docker `apps` profile 显式传入相同变量；IDE 的 dev profile 从本地 `.env` 导入。Key 不在聊天、日志或仓库中记录。预期 1024 不等于实测已通过，未验证前不启用数据库禁用占位模型、不关闭 OQ-02、不发布知识索引。最小探针及输出规范见 `../tools/model-probe/README.md`。
