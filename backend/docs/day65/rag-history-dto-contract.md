# 既有会话与消息DTO的Java契约对齐

2026-10-30，接续引用SSE投影。修商城既有session/message类型声明及契约检查，不改变Java、接口传输、UI或P1功能接收。

## 类型边界

RagMessageDto用真实senderType、sequenceNo，移除不存在的role/seq；引用为RagMessageCitationDto数组，保留ordinal/sourceTitle、可空且可能省略的sourceVersion/pageNo/quote/productId，字符串大ID不转Number。数据库quote_snapshot本就允许NULL，不能因为前述FAQ示例有quote就将其误定必填。

发送方按Java USER/ASSISTANT/AGENT/SYSTEM，消息状态PENDING/STREAMING/COMPLETED/FAILED/CANCELLED。会话状态ACTIVE/CLOSED/DELETED；title/productId/expiresAt按当前NON_NULL序列化允许省略或null。日期保持传输字符串，不自行加时区/重写原值。

导购投影声明为判别联合：AVAILABLE有公开只读对象guidePlan与guidePlanHistorical=true；NONE/UNAVAILABLE的两个字段可省略/null。公开plan对象保留unknown值边界，调用方须先收窄解释具体内容；不将其等同本地导购UI状态、可执行购买计划或新增完整plan渲染器。服务端原有有界白名单投影保持。

## 实际编译门禁

发现常规tsconfig.app只含src，原测试的satisfies不会自动由type-check检查。新tsconfig.rag-contract只加入tests/contracts/rag-history.ts与既有rag-session-client.spec.ts；现有type-check脚本在应用检查后执行这一窄范围检查，无依赖或生成器变更。

三个预期类型错误守卫拒绝旧role、旧seq以及NONE/UNAVAILABLE的plan被当作可用对象。独立negative副本仅移除三个expected-error注释，真实编译退出2，恰为2条TS2339和1条TS2322；正例固定副本未改。解析后的配置证实两份根文件实际进入编译。该预期拒绝不是产品失败，也不累计为3项unit。

既有两项传输测试改用satisfies的真实字段/可省略字段夹具，消息夹具保留四消息、三种plan状态和大ID引用；仍通过原API传输，不加运行时JSON解析/校验/归一化器。只修类型不能证明任意远端JSON都合法。

## 最终验证与证据

独立固定278输入，5自有文件=2新3改。应用类型检查、窄契约类型检查、129既有测试/34文件和3改动TS文件lint均通过，零失败/警告，无新增Vitest/JUnit/HTTP用例。Node22.22.2满足项目engines，未装依赖；已有node_modules链接未独立固定，无.env/auth/Git。正副本278及当前5自有源一致；独立negative的278输入也前后稳定，仅探针文件因移除注释不同。

Java/DDL/运行时API/UI不改，故未重跑之前24/1、1459/85后端或342管理端，不把旧真实HTTP当作新请求。重用citation-wire-projection-backend-workflow原不可变证据说明实际wire/历史HTTP字段来源，绑定7个未变Java/SQL锚点。

rag-history-dto-*20261030共5新文件（validation/snapshot-inputs/summary/manifest/integrity），manifest另引用1份旧HTTP证据，共4个evidence声明。7个Java/SQL锚点与4证据HASHES_MATCH；TS/config/package278与5自有文件另作hash核对，不扩大Java校验器白名单。主manifest SHA-256 e14ab08a1efdefa980b867b90fda0bf103fa7cdc9ef565366acce66c9f7f1d22。所有Gate仍NOT_EVALUATED；证据仅安全case/状态/类型诊断代码、输入和日志hash，不含真实环境/凭证/消息原文。

完整历史UI/导购plan语义建模、B08版本对比、协调发布、正式资料/provider质量/容量/多实例和P1接收另验。下一项只读审查B21现有参数实际消费者及并行/保护边界，不接手仍待具体批准的Embedding补丁，也不重复已关闭的类型检查。
