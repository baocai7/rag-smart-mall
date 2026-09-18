# Case Contract

## Locked constants

- Product: 智能购物商城
- Release: 毕业设计首期可答辩版本
- NSM: 有效智能购物闭环率（待 Gate 1 确认）
- Decision shape: solo，项目负责人负责日常决策，指导教师负责 Gates
- Model: 单一外部 Chat API + 单一外部 Embedding API（OpenAI-compatible 优先）；不使用 Ollama；具体 provider/model/dimension 待 OQ-01/OQ-02 锁定
- Mode: STANDALONE，未配置工程下游注册表和 seam check

## Invariants

1. MySQL is the transaction source of truth; ES is a read model.
2. ACTIVE knowledge and verified citations only enter RAG.
3. Dynamic facts require a current business query/MCP result.
4. Order, inventory and permissions cannot be bypassed by AI or admin UI.

## Kill criteria

- P0 demo cannot complete login -> search -> cart -> simulated order.
- RAG returns unsupported dynamic facts or citations cannot be located.
- Inventory becomes negative or duplicate idempotency keys create multiple orders.
- External model API cost/limit makes the project unable to run its agreed evaluation set.

## Gate status

Gate 1: `REVISE/CONFIRM` pending OQ-01 to OQ-03.  
Gate 2: not opened.  
Gate 3: not opened; `design-gate.json` remains `approved=false`.

## Diagram and data baseline

- `backend-owner-domain-diagrams.md` is the authoritative visual baseline for module dependencies, bounded contexts, transaction sequences, and state machines.
- The checked-in SQL currently has 75 tables and 155 foreign-key constraints. `mall_payment` is still a single legacy table; `mall_payment_intent`/`mall_payment_attempt`/`mall_payment_callback` are target migration semantics. `mall_user_behavior` is a target P1 table and is not present in the current SQL.
- Any implementation or code generation that depends on a target table is gated on a reviewed Flyway migration and an updated schema/seal check.

## Seal numbers

The sealed artifact set is listed in `.seal.txt` and mirrored here for review:

| Artifact | SHA-256 |
|---|---|
| PRD.md | `6b6c36f26fc7f7d7a8061d10f13697cc96f23d674d53954218883a478b8bdaf2` |
| HANDOFF.md | `2fb9a0452db49913c29d6f811da474ca4fec97fd0c845567f31eff4721188d46` |
| spec.md | `52f11ab3da9b04154562bc8d249d0124d7fbfac5ba6ba022f1b135184bfc304f` |
| plan.md | `4e41128212f8e98b62fa7d912470f5915312ef57853a3be259e441278b6ba9dc` |
| data-model.md | `cfce22b8e39a925f5ea95666bda5fdcdfd3f1f50ca4f9317a3db7ef4b25b647e` |
| backend-owner-database-design.md | `882616c176dfd5e8b9809a2212be48b8625b166bdb824a7ca2047764e2ce9e20` |
| backend-code-generator-selection.md | `62b13c40358decadf4df4623393939a0f715e03ccb5dc1eaec7b5f3dd1e6f9f4` |
| slices.json | `95b86835b35e5eb5f7882ef22685ba052cbc8eeb737f4cf9d895e761514dee0e` |
| contracts/assistant-chat.md | `71717b00835704a2af2898f42424f2f38eb2b915ca2b418bf74f9360cbda48a0` |
| contracts/catalog-search.md | `85a12039c89de3496f859122d35a656bc4b5c19009a08bd66f3fd03cd3884256` |
| contracts/checkout-order.md | `e6f2eede2b41157bf8f427351e3beec796e43ff8b6e66d7315d7dac6ea8796ad` |
| contracts/knowledge-ingest.md | `1a1010cebbe34101a6fdf46c5078e75619886df31466736bf65d87cd74670f7b` |
| contracts/recommendation.md | `a397aa70c13909a16489d546e55d5c73840eb5ed2ba05712654ff675c228c408` |
| contracts/model-provider.md | `590d34688bf0686eae8fad47f5e77c6fbabf3c338885c3e1fbe92ad6399559e3` |
| contracts/evidence-policy.md | `b1aecff05030b6715e94588917d98920660afc1842f10b6c0d5b71c990be3b9f` |
| contracts/payment.md | `0e24dffc62f9f664e15d305946cd70d1c0f1e1e7a06d4cc4d40971ce254a156a` |
| contracts/sse-reconnect.md | `88783c6970abc0dc911448a988ab1240e39fee6b543ff496bf11c98285e09395` |
