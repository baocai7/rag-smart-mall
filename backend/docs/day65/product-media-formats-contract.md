# 商品媒体真实类型与签名 HTTP 契约

适用既有 `POST /api/v1/admin/files/product-media`。本轮只新增独立集成测试与合成数据 helper，生产上传逻辑、安全链、共享异常处理及默认配置均未修改。

## 验证矩阵

| 合成文件 | 请求正常情况 | 错误情况，各一次 | 正常结果 |
| --- | --- | --- | --- |
| ImageIO 16×16 JPEG | `.jpg`、`image/jpeg` | 前16字节清零；声明octet-stream；换成有效WebP内容 | 201/ACTIVE、长度/hash/字节一致 |
| 同一 JPEG 的规范化 | `.JPEG`、`IMAGE/JPEG; charset=binary` | 由上述JPEG代表类型拒绝项，不重复计数 | 原名保留、对象扩展名`.jpeg`、存储MIME统一`image/jpeg` |
| cwebp 16×16 lossless WebP | `.webp`、`image/webp` | 前16字节清零；声明octet-stream；换成有效PDF内容 | 201/ACTIVE、长度/hash/字节一致 |
| PDFBox 一页 PDF | `.pdf`、`application/pdf` | 前16字节清零；声明octet-stream；换成有效MP4内容 | 201/ACTIVE、长度/hash/字节一致 |
| FFmpeg 16×16 一帧 H264 MP4 | `.mp4`、`video/mp4` | 前16字节清零；声明octet-stream；换成有效JPEG内容 | 201/ACTIVE、长度/hash/字节一致 |

共5次接受、12次拒绝；拒绝均422/ERR-007，每次之后 SQL 文件记录与递归对象数仍为5，无 UPLOADING/FAILED 假写入。接受项核对 HTTP 元数据、SQL 原名/创建人/MIME/长度/二进制 SHA、对象扩展名、真实存储 stat 的 MIME/长度和所有 GET 字节。

## 合成数据与可重复性

`SyntheticProductMediaFormats` 在测试内使用 ImageIO 创建并解码 JPEG，PDFBox3.0.5 创建并重新加载单页 PDF。WebP/MP4 在准备时由本机 cwebp1.6.0 / FFmpeg8.1.2 编码纯蓝图像与单帧视频，ffprobe识别格式/codec/16×16，FFmpeg 实际解码到 null 成功。随后以 Base64 常量嵌入普通 Java helper；运行 Maven 不依赖这些命令、不联网获取样本。编码样本 hash 与探测/解码结果归档到 summary，不记录媒体原文。

测试采用真实随机端口 HTTP、真实登录与数据库角色、MySQL/Redis/MinIO，缓存镜像禁止拉取；只预置合成身份与空桶。最终5 ACTIVE文件/5对象，商品/消息/索引任务均0。未绑定媒体到产品，不将本结果当成每类型发布、公开访问或业务消费验收。

## 证据强度

`ProductMediaFormatsHttpIT` 首轮1/1通过，18应用HTTP（1登录、5接受、12拒绝），另5次直接MinIO GET分列。5次显式stat与14次递归list为内部验证操作，不计应用HTTP。5项模块边界检查首轮通过；没有重复PNG大小/权限或旧商品发布专项。

证据：`evidence/product-media-formats-{http,summary,build-inputs,manifest,freshness}-20261026.json`，绑定实际896份普通输入快照；895份Java/迁移/POM和3证据一次HASHES_MATCH，另两个新测试文件及默认YAML匹配。hash只证明声明内容，不代表全量或持续共享工作区通过。

生产检测只比较前缀签名（JPEG前三字节、RIFF/WEBP、%PDF-、MP4的ftyp等）；本轮不把它升级为完整结构解析、所有codec/变体覆盖、抗恶意内容或安全扫描。PNG真实大小与邻近超限响应已有独立证据，未累计到本轮。容量/并发、真实激活失败补偿/孤儿对账、多进程清理、正式数据/provider、UI与系统P0仍未验收。
