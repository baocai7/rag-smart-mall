# 商品媒体真实 multipart 大小边界

适用：`POST /api/v1/admin/files/product-media`，沿用既有数据库身份与 `catalog:manage`，未更改安全链、上传业务逻辑或全局异常处理器。

## 接收与拒绝

生产默认 `spring.servlet.multipart.max-file-size=10MB`、`max-request-size=11MB`；实际运行对象确认分别为 10,485,760 和 11,534,336 字节。整请求包含所有 multipart 边界、各 part 头与内容，不只文件字节。空文件、文件超过上限、整请求超过上限均沿用 422 / ERR-007。

本次真实 Servlet 验证：

| 输入 | 结果 |
| --- | --- |
| 空文件 | 422，文件记录/对象不增加 |
| 文件 10MiB−1 字节 | 201，ACTIVE，字节/长度/SHA-256 一致 |
| 文件恰好 10MiB | 201，ACTIVE，字节/长度/SHA-256 一致 |
| 文件 10MiB＋1 字节、整请求仍小于 11MiB | 422，已有两记录/对象不变 |
| 文件 10MiB，加合成 text part 后整请求恰好 11MiB | 201，只存绑定的 file，字节/长度/hash 一致 |
| 同上，整请求 11MiB＋1 字节 | 422，已有三记录/对象不变 |
| 文件 11MiB＋1 字节，整请求 11,534,498 字节 | 422，已有三记录/对象不变 |

## 有界吞读修复

修复前已实际观察：文件上限有效，整请求恰好 11MiB 有效，但整请求 11MiB＋1 的错误响应被截断，Java HTTP 客户端抛出 chunked transfer / Broken pipe。当前缓存的 Spring Boot 3.4.5 配置元数据声明 Tomcat 默认 `max-swallow-size=2MB`。

默认应用配置新增 `server.tomcat.max-swallow-size=12MB`，运行时直接检查 Tomcat connector 的值为 12,582,912 字节。它只提高拒绝后可吞读的有界字节数，未提高文件或整请求接收上限。修复后本表所有邻近超限请求能完整读取 JSON 错误信封。不使用无限吞读，也不声称任意大请求、慢客户端、chunked、Expect 或代理环境都能得到同样响应。部署若覆盖此属性，应重新验证。

现有共享异常处理器对整请求超限也使用“文件不得超过 10MiB”的既有文本；本轮固定状态/错误码边界，不修改并行工作中的共享处理器。总请求限制须由接口说明清楚表达。

## 证据与范围

`ProductMultipartBoundaryHttpIT` 使用真实随机端口 Spring Boot/Tomcat、登录、MySQL、Redis、MinIO，无 MockMvc 或业务 mock，不覆盖生产 multipart 配置。合成 PNG 是 Java ImageIO 创建的 1×1 图像，插入 CRC 正确的私有 ancillary chunk 达到目标字节数，并重新解码；不以此证明生产完整图片解析或其他类型验证。

7 项旧上传失败单测/架构检查在首轮通过；最终新集成 1/1、8 次应用 HTTP（含登录）、3 次直接 MinIO GET 分列。最终 ACTIVE 文件/对象各 3，其他状态 0；每个拒绝后均查 SQL 与递归对象列表。未创建商品或聊天消息。真实存储激活失败补偿并未触发，不能将 mock 单测冒充其整链验收。

证据：`evidence/product-multipart-boundary-{http,summary,build-inputs,manifest,freshness}-20261026.json`。包含首次非递归列表断言失败、第二次真实传输失败及最终通过，不累计失败样本。默认 YAML hash 单独绑定在 build-inputs；Java/迁移/POM 清单核对不自动覆盖 YAML。

这不是并发/吞吐/容量、多进程清理、完整类型、正式数据/provider、UI 或系统 P0 验收。下一项可针对真实 JPEG/WebP/PDF/MP4 的接受/拒绝与内容签名边界补证，先查既有覆盖；不要由本次 PNG 边界推断完整格式安全。
