# Data Model

> 后端负责人表结构细化见 [`backend-owner-database-design.md`](backend-owner-database-design.md)；全量字段字典与 DDL 的历史兼容说明以该文件第 10 节为准。

## 1. Ownership rules

| Domain | Source of truth | Read models / cache |
|---|---|---|
| 用户、角色、地址 | MySQL `sys_*` | Redis session/rate limit |
| 商品、SKU、订单、库存、履约 | MySQL `mall_*` | ES product read model; never a settlement source |
| 知识源、版本、FAQ、引用 | MySQL `ai_knowledge_*`, `ai_faq_*` | MinIO originals; ES `knowledge_chunk` |
| 会话、追踪、反馈、评测 | MySQL `ai_chat_*`, `ai_trace`, `ai_eval_*` | Redis short-lived conversation state |
| 推荐行为和相似商品 | MySQL `mall_user_behavior` | Redis `cf:item:{itemId}` |
| 异步事件、索引和审计 | MySQL `ops_*`, `sys_audit_log` | none |

## 2. Core entities

| Entity | Required fields | State/constraint |
|---|---|---|
| User | id, login, passwordHash, status, createdAt | login unique; password never returned |
| Product | id, title, brandId, categoryId, status, version | only ON_SALE enters public read model |
| SKU | id, productId, skuCode, specs, price, status | skuCode unique; price from MySQL at checkout |
| Inventory | skuId, warehouseId, onHand, reserved, version | available = onHand - reserved; never negative |
| CartItem | cartId, skuId, quantity | quantity > 0; checkout revalidates |
| Order | id, orderNo, userId, totalAmount, status, idempotencyKey | status state machine; ownerId required |
| OrderItem | orderId, skuId, titleSnapshot, priceSnapshot, quantity | immutable after creation |
| KnowledgeSource | id, productId?, type, status | source may be product-bound or generic |
| KnowledgeVersion | sourceId, version, contentHash, status | draft/active/retired; only active searchable |
| KnowledgeChunk | versionId, chunkNo, content, page, embedding, esDocId | embedding dimension must match mapping |
| ChatSession | id, ownerId/deviceHash, status, title | guest data isolated by device/session |
| ChatMessage | sessionId, seq, role, content, traceId | append-only sequence |
| Citation | messageId, sourceId, version, page, quote, esDocId | snapshot for later audit |
| Trace | traceId, intent, modelVersion, promptVersion, latency, outcome | redact PII and secrets |
| MCPCall | traceId, tool, inputSummary, outputSummary, status, timestamp | read-only allowlist and schema check |
| UserBehavior | userId/deviceHash, itemId, eventType, source, occurredAt | used for ItemCF; append-only |
| PromptVersion | templateId, version, status | one ACTIVE version per template |
| AuditLog | actor, action, target, result, traceId | append-only; sensitive values masked |

## 3. Elasticsearch mappings

- `product_v*`: title, brand, category, description, priceDisplay, status, attributes, `dense_vector(dimension, cosine)`, version. `dimension` must equal the locked value in `contracts/model-provider.md`.
- `knowledge_chunk_v*`: content, productId, sourceId, version, page, contentHash, updatedAt, `dense_vector(dimension, cosine)`. A dimension change requires a new versioned index and alias migration.
- Read aliases are switched only after count/hash verification; failed or draft versions never enter aliases.

## 4. Redis keys

| Key | Purpose | TTL |
|---|---|---:|
| `auth:refresh:{sessionId}` | refresh token hash and rotation state | token lifetime |
| `ratelimit:{scope}:{id}` | user/IP/tool/model limits | configured window |
| `rag:session:{sessionId}` | recent context and stream state | 30 min |
| `checkout:preview:{token}` | server-calculated preview snapshot | 10 min |
| `guide:session:{userOrDevice}` | recommendation slots and candidates | 30 min |
| `cf:item:{itemId}` | ItemCF top similar products | 7 days |
| `cache:dynamic:{skuId}` | short-lived dynamic display result | 5-60 sec |

Dynamic cache TTL is not a universal contract: price, stock, order status and delivery each require a separate freshness budget. Order status must not use the product-display cache TTL.

## 5. Consistency

MySQL writes are authoritative. Product and knowledge changes emit Outbox events; workers create versioned ES documents and record `ops_index_job`. Order creation, inventory reservation, order snapshots and status log share one transaction. RAG stores citation snapshots, not only generated text. `mall_user_behavior` is append-only and can be rebuilt into ItemCF Redis hashes.
