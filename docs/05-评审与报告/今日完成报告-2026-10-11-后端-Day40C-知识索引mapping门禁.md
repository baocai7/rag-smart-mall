# 今日完成报告（2026-10-11）· 后端 Day40C 知识索引 mapping 门禁

## 切片与问题

对应 BE-KB-007 索引契约校验。上轮 provisioner 只检查物理索引是否存在，无法发现配置维度、分词器或字段结构与已存在索引冲突；同名不兼容索引可能被继续使用。

现在创建后和重用前均读取 ES mapping，按当前知识索引契约递归校验：严格字段模式、必需元数据及页码字段类型、正文 analyzer/search_analyzer、dense_vector 维度、索引启用、cosine 与 HNSW 参数。允许 ES 返回额外字段；`search_analyzer` 缺省时按 ES 语义继承 `analyzer`。冲突错误只显示契约字段路径，不回显业务内容。

发现冲突时拒绝继续，提示使用新物理索引版本，不修改 mapping、不删除索引，也不执行后续 alias 操作。创建索引失败立即停止。

## 验证

- 专项单元测试：7 项通过（provisioner 4 项、契约 3 项），失败/错误/跳过均为 0。
- Elasticsearch 8.15.3 实际容器集成测试：9 项通过，失败/错误/跳过均为 0。覆盖合法创建/重用、维度变更拒绝、新版本接受、analyzer/search_analyzer 冲突、字段缺失、dynamic 模式、similarity、HNSW 参数和元数据类型冲突。错误索引保留，不发布读别名。
- 主应用本次 Maven `test`：159 项通过，失败/错误/跳过均为 0，包含上下文与架构边界检查；只统计本次执行结果。
- 首次沙箱执行无法访问 Docker socket，授权后使用临时容器重跑；真实测试发现 ES 省略相同 `search_analyzer`，以及缺失 alias 查询返回异常，已按实际语义修正后全量重跑通过。未跳过失败测试。
- 临时 ES 容器没有挂载原有卷，由 Testcontainers 回收；原有 MySQL、Redis、MinIO、Elasticsearch 和 Kibana 保持运行。
- 未修改 Flyway、密钥或用户/前端文件。没有调用外部收费模型。

复现（项目 Java 21、Docker 可用）：

```text
mvn -f backend/pom.xml -pl smart-mall-app -am -Dtest=KnowledgeSearchIndexProvisionerTests,KnowledgeSearchIndexContractTests -Dsurefire.failIfNoSpecifiedTests=false -Dit.test=KnowledgeSearchIndexProvisionerIT -Dfailsafe.failIfNoSpecifiedTests=false verify
mvn -f backend/pom.xml -pl smart-mall-app -am test
```

## 最新完成与未完成清单

- [x] Day40B / BE-KB-006 适配器协议修正，提交 `cc6cddb` 已推送至 `origin/main`。
- [x] Day40C / BE-KB-007：知识 mapping 创建后/重用前校验、错误索引保留、真实 ES 契约测试。
- [ ] BE-KB-006：真实 provider 探针、模型档案版本绑定和实际维度冻结（OQ-02）。
- [ ] BE-KB-007：IK 插件、bulk 写入、chunk 登记及写后数量/hash/页码核验。
- [ ] BE-KB-008：VERIFY 后发布门禁、单来源 ACTIVE、Outbox/alias/过滤一致性、回滚；当前 alias 基础工具不能当作已验收的发布流程。
- [ ] Day40–45：知识文件完整流水线、BM25/kNN/RRF、证据门禁、引用与前端联调。

下一切片应实现可独立验证的 bulk 写入与写后校验边界；发布与 alias 只能在验证及 ACTIVE 过滤设计落地后接通。当前未创建正式知识索引，未宣称 INDEXED/ACTIVE 或 Day40–45 全部完成。
