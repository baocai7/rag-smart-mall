# B06/B07 知识版本与任务的公开失败摘要契约

2026-10-29，接续本人失败上传明确清理。知识版本列表此前直接返回持久化 error_code/error_message；任务列表/详情已有独立白名单，两者口径不一致。现由 API 层 KnowledgeFailureSummary 统一映射，版本和任务响应均不读取原始 errorMessage。数据库、解析器/worker及内部仓储仍保留原诊断，本项没有迁移或清洗历史数据。

## 对外响应

涉及 GET /api/v1/admin/knowledge/versions?sourceId=...、GET /api/v1/admin/knowledge/jobs 和 GET /api/v1/admin/knowledge/jobs/{jobId}；分页与筛选也走相同映射。DTO 字段名称、类型、状态/计数/hash/parserVersion/时间/分页均保留；不是新增版本详情路由。成功仍 no-store，当前DB R3/R4/R6+knowledge:manage不变，额外获权客服不需要商品双权限，FAQ-only/错误工作角色带grant仍拒绝。

| 存储代码 | 公开代码/摘要 |
|---|---|
| null | errorCode/errorMessage 均为空；孤立诊断文本也不输出，不凭状态猜测错误 |
| 精确命中下述21种代码 | 保留代码，摘要为服务端固定文字，不使用历史error_message |
| 其他非null值 | KNOWLEDGE_INDEX_FAILED / Knowledge indexing could not be completed. |

按大小写、空白及完整字符串精确匹配；不 trim、改大小写或截断成认可前缀。空字符串、空白、未知供应商代码、大小写变体、前后空格、换行后缀均降级。未认可代码本身也可能携带敏感信息，因此不能只替换 message 后仍透传未知 code。

## 固定公开词汇

| 代码 | 固定摘要 |
|---|---|
| DOCUMENT_PARSE_FAILED | Knowledge document could not be parsed. |
| DOCUMENT_NEEDS_REVIEW | Knowledge document requires manual review. |
| UNSUPPORTED_DOCUMENT | Knowledge document format is unsupported. |
| DOCUMENT_SIZE_LIMIT | Knowledge document exceeds the size limit. |
| DOCUMENT_TYPE_MISMATCH | Knowledge document type could not be verified. |
| DOCUMENT_PAGE_LIMIT | Knowledge document exceeds the page limit. |
| DOCUMENT_CHARACTER_LIMIT | Knowledge document exceeds the character limit. |
| KNOWLEDGE_INDEX_TIMEOUT | Knowledge indexing timed out. |
| MODEL_DAILY_CALL_LIMIT | The daily model call limit has been reached. |
| MODEL_QUOTA_EXHAUSTED | The model quota has been exhausted. |
| EMBEDDING_DIMENSION_MISMATCH | Embedding dimensions do not match the index. |
| EMBEDDING_UNAVAILABLE | Embedding service is currently unavailable. |
| KNOWLEDGE_DEPENDENCY_UNAVAILABLE | Knowledge indexing dependencies are currently unavailable. |
| KNOWLEDGE_INDEX_FAILED | Knowledge indexing could not be completed. |
| KNOWLEDGE_LEASE_EXPIRED | Knowledge index worker lease expired and the retry budget is exhausted. |
| DOCUMENT_READ_FAILED | Knowledge document could not be read. |
| KNOWLEDGE_FILE_UNAVAILABLE | Knowledge file is currently unavailable. |
| KNOWLEDGE_FILE_INVALID | Knowledge file metadata is invalid. |
| KNOWLEDGE_FILE_MISMATCH | Knowledge file does not match its metadata. |
| KNOWLEDGE_INLINE_CONTENT_INVALID | Inline knowledge content could not be verified. |
| KNOWLEDGE_SOURCE_DISABLED | Knowledge source is disabled. |

任务原有15种代码/摘要保持，补入现有文档读取/文件完整性/内联校验/来源停用实际生产代码6种；先前在任务接口可能降级为通用失败，现在可公开区分。版本采用同一词汇。HTTP/DTO权限与业务状态机没有因此扩大。

## 验证边界

KnowledgeFailureResponseTests 验证21种认可代码、8种未知/异常形式、无code孤立文本、超长代码不会截断成认可前缀，以及序列化/分页与非错误字段保留；共32项新unit。原 KnowledgeIndexJobResponseTests 3项保留，35定向通过。

新 KnowledgeFailureRedactionHttpIT 以真实登录/JWT/MySQL/Redis，预置31组历史版本/任务：21种认可、8种未知、1份孤立诊断、1份无错误。覆盖运营/管理员/明确获权客服版本列表、分页/FAILED/NEEDS_REVIEW筛选、任务列表/逐份详情/版本筛选；匿名、FAQ-only、错误角色、暖缓存当前撤权拒绝；连接池占满503与恢复。逐响应断言不含合成SQL/存储地址、授权片段、内部trace，数据库版本/任务完整行与前态一致。没有真实秘密，原文不归档。

合成历史数据并非实际诱发31种解析/模型/存储故障；worker关闭/模型预算0仅证明响应边界。其他合法业务元数据（如标题、parserVersion、hash）保留，不将本项夸大为任意字段/任意字符串的通用内容过滤器。数据库内部诊断保留，内部诊断读取权限/日志保留治理仍需独立评估。B08明确确认/原因、UI/正式知识质量、容量、多实例、G3/G4/P0仍未由此关闭。

最终同一命令1246应用单测/195类与63相关IT/16类通过，03:42，2026-10-29 14:02:08结束；所有IT筛选名先核对实际文件。新增32unit/1类、1HTTP IT/66观察（含5登录），35定向不累加。新夹具31版本/31任务、来源version0、审计/模型新增0，完整数据库行不变。旧清理64观察、上传40、来源69、发布旅程27/授权31、重试50及调度34另作回归，不混作新增脱敏HTTP。

固定复制1399输入前后无漂移；独立校验器覆盖1382 Java/迁移/POM及9证据，额外17资源/config/seed单独hash（pending SQL未执行）。当前原工作区6自有Java+22迁移+3POM=31及11证据，两根HASHES_MATCH。6 Java=4新增/2修改，无新迁移，V1–V22不变；相对前清理快照没有额外并行Java差异，历史库存/告警/履约内容仍仅为基线上下文。knowledge-failure-redaction-*20261029 共11份数据+主manifest/integrity共13文件；原日志/XML环境、原诊断、真实凭证/token不入归档。Gate均NOT_EVALUATED，详见summary/snapshot-inputs。
