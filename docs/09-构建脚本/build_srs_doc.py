from pathlib import Path

from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.shared import Inches, Pt

from build_doc import (
    BLACK,
    BLUE,
    DARK_BLUE,
    GOLD,
    INK,
    LIGHT_BLUE,
    LIGHT_GRAY,
    MUTED,
    RISK,
    add_body,
    add_bullet,
    add_callout,
    add_flow_block,
    add_heading,
    add_metadata_row,
    add_page_border_rule,
    add_small_note,
    add_table,
    clear_paragraph,
    configure_styles,
    set_page_number,
    set_run_font,
)


OUT = Path('/Users/ahs/Documents/毕设/rag_smart_mall_srs.docx')


def configure_srs_section(section):
    section.page_width = Inches(8.5)
    section.page_height = Inches(11)
    section.top_margin = Inches(1)
    section.bottom_margin = Inches(1)
    section.left_margin = Inches(1)
    section.right_margin = Inches(1)
    section.header_distance = Inches(0.492)
    section.footer_distance = Inches(0.492)

    header = section.header
    hp = header.paragraphs[0]
    clear_paragraph(hp)
    hp.alignment = WD_ALIGN_PARAGRAPH.LEFT
    hp.paragraph_format.space_before = Pt(0)
    hp.paragraph_format.space_after = Pt(2)
    r = hp.add_run('软件需求规格说明书（SRS）')
    set_run_font(r, size=9, color=MUTED, bold=True)
    r2 = hp.add_run('    |    Spring AI × Elasticsearch RAG 智能购物商城')
    set_run_font(r2, size=9, color=MUTED)

    footer = section.footer
    fp = footer.paragraphs[0]
    clear_paragraph(fp)
    fp.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    fp.paragraph_format.space_before = Pt(2)
    fp.paragraph_format.space_after = Pt(0)
    r3 = fp.add_run('毕业设计需求基线 v1.0    ·    第 ')
    set_run_font(r3, size=9, color=MUTED)
    set_page_number(fp)
    r4 = fp.add_run(' 页')
    set_run_font(r4, size=9, color=MUTED)


def add_function_table(doc, rows):
    add_table(
        doc,
        ['需求编号', '功能点', '输入', '处理逻辑', '输出', '优先级 / 追踪'],
        rows,
        [950, 1300, 1450, 3150, 1350, 1160],
        header_fill=LIGHT_BLUE,
        font_size=7.65,
    )


def add_api_table(doc, rows):
    add_table(
        doc,
        ['接口编号', '方法与端点', '权限', '请求要点', '响应要点', '主要错误'],
        rows,
        [1050, 2450, 1050, 1850, 1850, 1110],
        header_fill=LIGHT_GRAY,
        font_size=7.7,
    )


def add_acceptance_table(doc, rows):
    add_table(
        doc,
        ['验收编号', '模块 / 场景', '前置与测试数据', '可测试通过条件', '关联需求'],
        rows,
        [1150, 1700, 2000, 3310, 1200],
        header_fill=LIGHT_BLUE,
        font_size=8.0,
    )


def build_document():
    doc = Document()
    configure_styles(doc)
    for section in doc.sections:
        configure_srs_section(section)

    doc.core_properties.title = '基于 Spring AI 与 Elasticsearch 的 RAG 智能购物商城软件需求规格说明书'
    doc.core_properties.subject = '功能需求、接口、数据流、非功能需求、验收标准与需求追踪'
    doc.core_properties.author = ''
    doc.core_properties.comments = 'SRS baseline derived from the approved technical and product requirement documents'

    # memo_masthead opening pattern; title size is a named technical-report override.
    kicker = doc.add_paragraph()
    kicker.paragraph_format.space_before = Pt(22)
    kicker.paragraph_format.space_after = Pt(10)
    kr = kicker.add_run('毕业设计 · 需求基线')
    set_run_font(kr, size=11, color=GOLD, bold=True)

    title = doc.add_paragraph(style='Doc Title')
    tr = title.add_run('基于 Spring AI 与 Elasticsearch 的\nRAG 智能购物商城软件需求规格说明书')
    set_run_font(tr, size=24, color=INK, bold=True)

    subtitle = doc.add_paragraph(style='Doc Subtitle')
    sr = subtitle.add_run('Software Requirements Specification · Version 1.0')
    set_run_font(sr, size=13, color=MUTED)

    rule = doc.add_paragraph()
    rule.paragraph_format.space_before = Pt(0)
    rule.paragraph_format.space_after = Pt(14)
    add_page_border_rule(rule, BLUE)

    add_metadata_row(doc, '文档状态', '需求基线；用于概要设计、详细设计、开发任务拆分、测试和答辩验收')
    add_metadata_row(doc, '编制日期', '2026-08-04')
    add_metadata_row(doc, '适用范围', '模块化单体商城、Elasticsearch 混合检索、Spring AI RAG、三个只读 MCP 工具')
    add_metadata_row(doc, '上游依据', '《技术方案与可行性分析》《产品完整开发需求说明书》')
    add_metadata_row(doc, '冻结基线', 'Java 21 / Spring Boot 3.4.5 / Spring AI 1.0.0 / Elasticsearch 8.15.3')

    add_callout(
        doc,
        '基线结论',
        '系统以 MySQL 作为交易事实源，以 Elasticsearch 作为商品搜索和知识检索读模型，以 Spring AI 负责编排检索、提示词和生成，以 MCP 提供受控实时查询。所有功能、接口、非功能指标和验收项均使用唯一编号，并通过追踪列形成闭环。',
        fill='EAF2F8',
        label_color=DARK_BLUE,
    )

    add_heading(doc, '章节导航', 2)
    add_table(doc, ['章节', '内容', '主要编号'], [
        ['1–2', '文档范围、产品边界与总体协作关系', 'SCOPE / BR'],
        ['3–4', '用户角色权限、系统上下文与数据流', 'ROLE / DFD'],
        ['5', '按模块定义输入、处理和输出', 'FR-*'],
        ['6–7', '外部接口、数据模型和状态约束', 'API / ERR / DATA'],
        ['8', '性能、并发、安全、可用性等质量属性', 'NFR-*'],
        ['9–12', '验收、追踪、约束与交付边界', 'AC-* / TRC-* / CON-* / DEP-*'],
    ], [1200, 5000, 3160], font_size=9.0)

    # 1. Scope and conventions.
    add_heading(doc, '1. 文档概述与需求约定', 1)
    add_heading(doc, '1.1 目的与读者', 2)
    add_body(doc, '本说明书将已经确定的技术方案和产品需求转化为可实现、可测试、可追踪的软件需求。主要读者包括开发人员、测试人员、指导教师、答辩评审和系统运维人员；实现与测试不得以口头约定替代本说明书中的需求编号。')

    add_heading(doc, '1.2 产品范围', 2)
    add_table(doc, ['范围编号', '范围', '本期定义'], [
        ['SCOPE-001', 'P0 核心商城', '账号与 RBAC、商品目录、混合搜索、购物车、订单、模拟支付、库存和履约。'],
        ['SCOPE-002', 'P0 智能能力', '知识入库、BM25+kNN+RRF、带引用 RAG、无证据拒答、SSE 流式响应和质量追踪。'],
        ['SCOPE-003', 'P0 实时工具', 'getProductRealtimeInfo、getOrderStatus、estimateDelivery 三个只读 MCP 工具。'],
        ['SCOPE-004', 'P1 运营增强', '咨询队列、FAQ、会话历史、知识版本、评测报表、售后占位和备份恢复。'],
        ['SCOPE-005', '明确排除', '真实支付退款、自动下单、开放 SQL/Shell/URL 工具、复杂推荐、多智能体、微服务和多租户。'],
    ], [1400, 1900, 6060], font_size=9.0)

    add_heading(doc, '1.3 唯一编号与优先级', 2)
    add_table(doc, ['编号前缀', '含义', '示例'], [
        ['FR-*', '功能需求；按业务域分组。', 'FR-RAG-004'],
        ['NFR-*', '非功能需求；按质量属性分组。', 'NFR-PERF-003'],
        ['API-* / ERR-*', '接口契约与错误定义。', 'API-ORDER-002 / ERR-007'],
        ['DFD-* / DATA-*', '数据流与数据约束。', 'DFD-005 / DATA-004'],
        ['AC-*', '可执行的验收标准。', 'AC-KB-002'],
        ['CON-* / DEP-* / TRC-*', '技术、环境、依赖与跨章节追踪。', 'CON-TECH-001 / DEP-003 / TRC-009'],
    ], [2000, 4300, 3060], font_size=9.0)
    add_body(doc, '优先级定义：P0 为毕业设计必须交付且阻塞核心链路的需求；P1 为主链路稳定后交付的重要增强；P2 只作为扩展储备，不计入首期完成判定。所有“应”“必须”“不得”均为可验收约束。')

    add_heading(doc, '1.4 术语', 2)
    add_table(doc, ['术语', '定义'], [
        ['RAG', '先检索可信知识，再将证据作为上下文交给大模型生成回答。'],
        ['MCP', 'Model Context Protocol；为模型提供受控工具发现、参数 Schema 和调用结果。'],
        ['SPU / SKU', '标准商品单元 / 具体可售规格单元。'],
        ['BM25 / kNN / RRF', '关键词检索、向量近邻检索、两路结果倒数排序融合。'],
        ['Outbox', '与业务事务一并写入的事件表，用于异步同步 Elasticsearch。'],
        ['p95', '95% 请求的响应时间不超过该值。'],
        ['SSE', 'Server-Sent Events；服务器向前端单向流式推送问答事件。'],
    ], [1900, 7460], font_size=9.1)

    # 2. Product overview.
    add_heading(doc, '2. 产品总体描述', 1)
    add_heading(doc, '2.1 业务目标', 2)
    add_table(doc, ['目标编号', '目标', '可观测结果'], [
        ['BR-001', '缩短商品发现与决策路径。', '用户可从关键词或自然语言问题进入相关商品、详情和购买流程。'],
        ['BR-002', '保证 AI 回答可解释。', '知识结论带来源；无有效证据时拒答，不伪造事实。'],
        ['BR-003', '保证动态事实不过期。', '价格、库存、订单和配送通过业务服务或 MCP 查询，并显示时间戳。'],
        ['BR-004', '形成可运营、可评测闭环。', '商品和文档更新可追踪到 ES；回答、工具调用和反馈可审计。'],
    ], [1450, 3200, 4710], font_size=9.0)

    add_heading(doc, '2.2 系统边界与职责', 2)
    add_flow_block(doc, [
        'Vue 3 前端：商品浏览、交易、问答、运营工作台',
        '    ↓ REST / SSE',
        'Spring Boot 模块化单体：Auth、Catalog、Search、Cart、Order、Knowledge、RAG、MCP、Admin',
        '    ├─ MySQL：用户、商品、库存、购物车、订单、任务、审计的权威事实',
        '    ├─ Redis：缓存、限流、刷新令牌和短 TTL 实时结果',
        '    ├─ MinIO：商品图片与知识原文件',
        '    ├─ Elasticsearch：product 与 knowledge_chunk 检索读模型',
        '    ├─ Ollama：bge-m3 Embedding 与 qwen2.5:7b-instruct ChatModel',
        '    └─ MCP Client → mall-ops-mcp：实时商品、本人订单、配送估算',
    ])
    add_callout(doc, '事实优先级', '订单、支付、库存和履约状态以 MySQL/业务服务为准；MCP 的实时结果优先于 ES 中同名旧字段；ES 片段优先于模型先验；无可靠来源时不得输出确定性结论。', fill='FFF8E8', label_color=GOLD)

    add_heading(doc, '2.3 运行假设', 2)
    add_bullet(doc, '毕设部署以单机 Docker Compose 为基准，面向教学演示和中小规模压测，不承诺生产级弹性扩容。')
    add_bullet(doc, '模型和 Embedding 默认由本地 Ollama 提供；其不可用时系统保留普通商城与关键词搜索能力。')
    add_bullet(doc, '模拟支付只改变订单状态，不连接真实资金渠道；物流服务使用可控 Mock 数据。')

    # 3. Roles and permissions.
    add_heading(doc, '3. 用户角色与权限矩阵', 1)
    add_table(doc, ['角色编号', '角色', '主要职责', '数据边界'], [
        ['ROLE-001', '游客', '浏览、搜索、查看详情、公开知识问答、注册登录。', '仅公开上架商品和已发布知识；无个人订单。'],
        ['ROLE-002', '注册消费者', '购物车、地址、下单、模拟支付、本人订单、AI 购物咨询。', '本人资料、购物车、订单和会话。'],
        ['ROLE-003', '客服/智能运营专员', '咨询接管、FAQ、反馈分类、回答质量观察。', '咨询必要字段脱敏；不可改库存和安全策略。'],
        ['ROLE-004', '商品/内容运营', '分类、SPU/SKU、图片、价格展示、商品知识和索引任务。', '商品与知识域；不得直接写 ES。'],
        ['ROLE-005', '仓储/履约专员', '库存调整、拣货、发货和履约状态。', '被授权仓库和订单履约字段。'],
        ['ROLE-006', '平台管理员', '用户角色、配置、工具白名单、审计和系统健康。', '系统级配置；敏感数据仍按最小权限。'],
        ['ROLE-007', 'AI 助手系统角色', '检索、生成、引用、工具编排和降级。', '当前会话与经授权的最小数据。'],
        ['ROLE-008', '外部服务参与者', '模型、Embedding、对象存储、搜索、MCP/物流服务。', '仅接收完成当前调用所需字段。'],
    ], [1300, 1650, 3450, 2960], font_size=8.7)

    add_heading(doc, '3.1 权限矩阵', 2)
    add_table(doc, ['权限域', '游客', '消费者', '客服', '商品运营', '仓储', '管理员'], [
        ['公开商品/搜索', '读', '读', '读', '读写', '读', '读写'],
        ['购物车/地址', '无', '本人读写', '无', '无', '无', '审计只读'],
        ['订单', '无', '本人读/限定操作', '脱敏读', '无', '履约读写', '审计只读'],
        ['商品/库存', '公开读', '公开读', '公开读', '商品读写', '库存读写', '授权/审计'],
        ['知识库/RAG', '公开问答', '问答/反馈', 'FAQ/评测', '文档读写', '无', '配置/审计'],
        ['MCP 商品工具', '无', '调用', '调用', '调用', '调用', '配置/调用'],
        ['MCP 订单工具', '无', '仅本人', '授权工单内脱敏', '无', '履约订单', '审计'],
        ['RBAC/系统配置', '无', '无', '无', '无', '无', '读写'],
    ], [1600, 1050, 1370, 1250, 1450, 1250, 1390], font_size=8.0)

    add_heading(doc, '3.2 权限执行规则', 2)
    add_table(doc, ['规则编号', '规则'], [
        ['AUTHZ-001', '页面可见性不能代替 API 鉴权；每个后端接口必须校验 JWT、权限点和数据范围。'],
        ['AUTHZ-002', '订单、地址、会话等对象必须校验 ownerId；禁止信任前端传入的 userId。'],
        ['AUTHZ-003', 'MCP Server 必须再次校验调用身份、工具白名单和订单归属。'],
        ['AUTHZ-004', '后台写操作、订单状态变更、知识发布和 MCP 调用必须关联 traceId 并写审计记录。'],
        ['AUTHZ-005', '同一演示账号可以组合多个后台角色，但角色代码和权限点必须保持独立。'],
    ], [1600, 7760], font_size=9.0)

    # 4. Data flow descriptions.
    add_heading(doc, '4. 系统数据流图描述', 1)
    add_body(doc, '本章以文字化 DFD 描述外部实体、处理过程、数据存储和输出，可直接据此绘制上下文图与 0 层/1 层数据流图。箭头只表示数据流向，不表示组件部署关系。')

    add_heading(doc, '4.1 系统上下文图', 2)
    add_flow_block(doc, [
        '游客 / 消费者 / 运营人员',
        '        ↕ 页面、REST、SSE',
        'Vue 前端 ↔ Spring Boot 智能商城平台',
        '        ↔ MySQL / Redis / MinIO / Elasticsearch',
        '        ↔ Ollama Chat + Embedding',
        '        ↔ mall-ops-mcp ↔ 订单、库存、物流 Mock 服务',
    ])
    add_table(doc, ['DFD 编号', '输入 / 数据源', '处理过程', '数据存储', '输出 / 异常'], [
        ['DFD-001', '用户操作、后台维护、外部服务结果。', '统一鉴权、业务编排、检索与生成。', 'MySQL、Redis、MinIO、ES。', '页面/API/SSE；失败带 traceId。'],
        ['DFD-002', '关键词、过滤条件、用户问题。', 'BM25 与 kNN 并行，RRF 融合、过滤、分页。', 'ES product。', '商品列表；无结果建议；ES 故障降级。'],
        ['DFD-003', '购物车、地址、幂等键、模拟支付动作。', '重算价格、校验库存、事务建单、状态机推进。', 'MySQL、Redis、Outbox。', '订单快照、状态时间线；冲突/缺货。'],
        ['DFD-004', 'PDF/DOCX/HTML/TXT 与元数据。', '存储、解析、清洗、切分、Embedding、批量索引。', 'MinIO、MySQL、ES knowledge_chunk。', '任务状态、分片与来源；失败可重试。'],
        ['DFD-005', '问题、会话、可选 productId。', '意图识别、混合检索、证据阈值、Prompt、ChatModel。', 'ES、MySQL/Redis 会话、AI trace。', 'SSE 文本、引用、拒答或降级。'],
        ['DFD-006', '含价格/库存/订单/配送意图的问题。', 'RAG 证据 + MCP 工具；Schema、权限、时效校验。', 'ES、业务服务、MCP 审计。', '实时字段+时间戳；超时不猜测。'],
        ['DFD-007', 'MySQL 商品/知识变更与 Outbox 事件。', '异步幂等 upsert、重试、版本对账。', 'MySQL Outbox、ES、任务表。', '新读模型；≤60 秒目标；失败告警。'],
    ], [1050, 1800, 2700, 1900, 1910], font_size=8.0)

    add_heading(doc, '4.2 关键数据流细化', 2)
    add_flow_block(doc, [
        '商品搜索：query/filter → Search API → ES BM25 ∥ kNN → RRF → 权限/状态过滤 → Product DTO',
        '订单交易：Cart → Preview → MySQL 实时校验 → Transaction(order+items+reserve+outbox) → 模拟支付 → 履约',
        '知识入库：File → MinIO → Tika/PDFBox → TokenTextSplitter → bge-m3 → ES chunks → 发布版本',
        'RAG：Question → Intent → Hybrid Retrieval → Evidence Gate → PromptTemplate → Qwen → SSE+citation',
        'RAG+MCP：Question → ES evidence + authorized tools/call → JSON Schema/owner/time check → final answer',
        '索引同步：MySQL commit → Outbox → Worker → ES alias/upsert → sync status / retry / audit',
    ])

    # 5. Functional requirements.
    add_heading(doc, '5. 功能需求', 1)
    add_body(doc, '每条功能需求给出输入、服务端处理、可观察输出、优先级以及接口/验收追踪。输入未通过校验时，系统必须返回第 6.5 节定义的错误结构，不得静默忽略。')

    add_heading(doc, '5.1 身份认证与个人资料', 2)
    add_function_table(doc, [
        ['FR-AUTH-001', '账号注册', '用户名/手机号、密码、验证码占位。', '校验格式与唯一性；BCrypt 哈希；创建默认消费者角色。', 'userId、账号状态；不返回密码。', 'P0\nAPI-AUTH-001\nAC-AUTH-001'],
        ['FR-AUTH-002', '登录', '账号、密码、客户端信息。', '校验密码与账号状态；失败限流；签发 access/refresh token。', '令牌、过期时间、角色权限。', 'P0\nAPI-AUTH-002\nAC-AUTH-001'],
        ['FR-AUTH-003', '续期与退出', 'refreshToken 或当前会话。', '校验令牌族；轮换刷新令牌；退出时撤销并清理缓存。', '新令牌或退出成功。', 'P0\nAPI-AUTH-003/004\nAC-AUTH-003'],
        ['FR-AUTH-004', 'RBAC 鉴权', 'JWT、接口权限点、目标对象。', '校验签名、角色、权限、ownerId；拒绝越权并审计。', '允许执行或 401/403。', 'P0\nAPI-ADMIN-002\nAC-AUTH-002'],
        ['FR-AUTH-005', '个人资料', '昵称、手机号等可编辑字段。', '字段白名单、格式校验；敏感字段加密；记录更新时间。', '脱敏后的个人资料。', 'P0\nAPI-AUTH-005/006\nAC-AUTH-003'],
        ['FR-AUTH-006', '收货地址', '联系人、手机号、行政区、详细地址、默认标识。', '校验归属与必填项；同一用户仅一个默认地址；订单保存快照。', '地址列表/地址对象。', 'P0\nAPI-AUTH-007/008\nAC-AUTH-003'],
    ])

    add_heading(doc, '5.2 商品目录与商品管理', 2)
    add_function_table(doc, [
        ['FR-CAT-001', '分类/品牌浏览', '分类层级、启用状态。', '读取已启用分类和品牌，按排序字段组装树。', '分类树、品牌列表。', 'P0\nAPI-CAT-001\nAC-CAT-001'],
        ['FR-CAT-002', '商品列表', '页码、每页数量、分类/品牌。', '只返回 ON_SALE；分页上限 100；组装主图与价格区间。', '分页商品摘要。', 'P0\nAPI-CAT-002\nAC-CAT-001'],
        ['FR-CAT-003', '商品详情', 'productId。', '校验上架状态；读取 SPU、SKU、图片、说明；动态库存读取业务服务。', '详情、SKU、价格、库存时效。', 'P0\nAPI-CAT-003\nAC-CAT-001'],
        ['FR-CAT-004', '商品/SPU 维护', '名称、分类、品牌、卖点、参数、售后说明。', '校验必填与版本；MySQL 事务保存；写 Outbox；禁止直接写 ES。', 'productId、版本、同步状态。', 'P0\nAPI-CAT-004/005\nAC-CAT-002'],
        ['FR-CAT-005', 'SKU/价格/库存维护', 'skuCode、规格、价格、库存调整量与原因。', '校验 SKU 唯一、价格非负、库存不为负；库存调整写流水。', 'SKU/库存新值与审计号。', 'P0\nAPI-CAT-008/009\nAC-CAT-002'],
        ['FR-CAT-006', '图片和附件', '图片/PDF 等文件、排序、主图标识。', '校验类型与大小；写 MinIO 私有桶；生成受控访问地址。', 'fileId、对象键、预览地址。', 'P0\nAPI-CAT-007\nAC-CAT-002'],
        ['FR-CAT-007', '上下架与索引同步', 'productId、目标状态、版本。', '检查完整性和可售 SKU；状态机变更；Outbox 异步 upsert；失败可重试。', '状态、ES 版本、同步任务。', 'P0\nAPI-CAT-006/010\nAC-CAT-003'],
    ])

    add_heading(doc, '5.3 商品搜索', 2)
    add_function_table(doc, [
        ['FR-SEARCH-001', '混合检索', 'query、可选语义开关。', '并行 BM25 与 1024 维 kNN；RRF 融合；只保留可见商品。', '相关商品、分数摘要。', 'P0\nAPI-SEARCH-001\nAC-SEARCH-001'],
        ['FR-SEARCH-002', '筛选/排序/分页', '分类、品牌、价格区间、库存、sort、page。', '结构化过滤先应用；校验价格区间；按相关度/价格/上新排序。', '分页结果、聚合项。', 'P0\nAPI-SEARCH-001\nAC-SEARCH-001'],
        ['FR-SEARCH-003', '搜索联想', '前缀、用户匿名标识。', '匹配商品名、品牌、型号和热门词；过滤敏感词；最多 10 条。', '联想词与类型。', 'P1\nAPI-SEARCH-002\nAC-SEARCH-002'],
        ['FR-SEARCH-004', '无结果处理', '零命中查询。', '尝试同义词/纠错；返回建议分类；不得伪造不存在商品。', '空列表、建议、traceId。', 'P0\nAPI-SEARCH-001\nAC-SEARCH-002'],
        ['FR-SEARCH-005', '检索诊断', '管理员查询、topK、过滤条件。', '返回 BM25/kNN/RRF 分路排名、耗时和来源；隐藏向量原值。', '诊断结果与指标。', 'P1\nAPI-SEARCH-003\nAC-SEARCH-003'],
    ])

    add_heading(doc, '5.4 购物车与结算校验', 2)
    add_function_table(doc, [
        ['FR-CART-001', '查看购物车', '当前用户。', '读取本人购物车；关联 SKU 当前状态、库存和价格，标记失效项。', '购物车项、选中态、金额提示。', 'P0\nAPI-CART-001\nAC-CART-001'],
        ['FR-CART-002', '加入商品', 'skuId、quantity。', '校验登录、上架、数量 1–99 和库存；同 SKU 合并数量。', '更新后的购物车项。', 'P0\nAPI-CART-002\nAC-CART-001'],
        ['FR-CART-003', '修改数量/选中', 'skuId、quantity、selected。', '校验归属和实时库存；版本冲突返回 409；更新购物车。', '新数量、选中态、金额。', 'P0\nAPI-CART-003\nAC-CART-001'],
        ['FR-CART-004', '删除商品', 'skuId。', '校验购物车归属；幂等删除。', '删除成功与剩余数量。', 'P0\nAPI-CART-004\nAC-CART-001'],
        ['FR-CART-005', '游客车合并', '本地 SKU/数量列表。', '登录后校验并与账号车合并；数量取合法合计；返回失效项。', '合并结果与冲突清单。', 'P1\nAPI-CART-005\nAC-CART-003'],
        ['FR-CART-006', '结算前校验', '选中 SKU、地址 ID。', '重新读取 MySQL；校验上下架、价格、库存、地址；不信任前端金额。', '可结算项、变更提示、预估总额。', 'P0\nAPI-CART-006\nAC-CART-002'],
    ])

    add_heading(doc, '5.5 订单与模拟支付', 2)
    add_function_table(doc, [
        ['FR-ORDER-001', '订单预览', '选中购物车项、addressId。', '实时读取商品/库存/运费规则；生成短期 previewToken。', '商品快照、费用明细、总额。', 'P0\nAPI-ORDER-001\nAC-ORDER-001'],
        ['FR-ORDER-002', '创建订单', 'previewToken、Idempotency-Key。', '事务内重校验、创建订单/订单项快照、预占库存、写 Outbox；重复键返回同一结果。', 'orderId、金额、待支付状态。', 'P0\nAPI-ORDER-002\nAC-ORDER-001'],
        ['FR-ORDER-003', '模拟支付', 'orderId、模拟结果。', '校验订单归属和 PENDING_PAYMENT；成功转 PAID；重复调用幂等。', '支付模拟号、订单新状态。', 'P0\nAPI-ORDER-006\nAC-ORDER-002'],
        ['FR-ORDER-004', '订单列表', '当前用户、状态、分页。', '按 ownerId 过滤；返回订单摘要和状态时间。', '本人订单分页列表。', 'P0\nAPI-ORDER-003\nAC-ORDER-003'],
        ['FR-ORDER-005', '订单详情', 'orderId。', '校验 ownerId/后台权限；读取快照、地址、支付、物流、时间线。', '订单详情与可执行动作。', 'P0\nAPI-ORDER-004\nAC-ORDER-003'],
        ['FR-ORDER-006', '取消订单', 'orderId、原因。', '仅待支付允许用户取消；状态机校验；释放预占库存；写审计。', 'CANCELLED 状态与释放结果。', 'P0\nAPI-ORDER-005\nAC-ORDER-002'],
        ['FR-ORDER-007', '确认收货', 'orderId。', '仅 SHIPPED 且本人可操作；幂等转 COMPLETED。', '完成状态与时间。', 'P0\nAPI-ORDER-007\nAC-ORDER-002'],
        ['FR-ORDER-008', '客服订单查询', '订单号、用户、状态、时间。', '按权限筛选；PII 默认脱敏；操作均写审计。', '后台订单列表/详情。', 'P0\nAPI-ORDER-008\nAC-ORDER-003'],
        ['FR-ORDER-009', '简化售后', '订单项、原因、图片。', '校验订单完成时间窗；创建售后单；客服审核，不接真实退款。', '售后单与处理状态。', 'P1\nAPI-ORDER-010\nAC-ORDER-004'],
    ])

    add_heading(doc, '5.6 库存与履约', 2)
    add_function_table(doc, [
        ['FR-FULFILL-001', '库存预占/释放', 'skuId、数量、orderId、幂等键。', '行锁/乐观锁校验 available；预占、释放和扣减写流水，库存不得为负。', '库存结果与流水号。', 'P0\nAPI-ORDER-002/005\nAC-FULFILL-001'],
        ['FR-FULFILL-002', '人工库存调整', 'skuId、调整量、原因。', '仓储权限校验；计算前后值；拒绝负库存；写审计。', '新库存和调整记录。', 'P0\nAPI-CAT-009\nAC-FULFILL-001'],
        ['FR-FULFILL-003', '拣货与发货', 'orderId、物流单号、承运商。', '仅 PAID/PICKING 可推进；校验单号；扣减预占并转 SHIPPED。', '履约状态、物流时间线。', 'P0\nAPI-ORDER-009\nAC-FULFILL-002'],
        ['FR-FULFILL-004', '物流节点维护', 'orderId、节点、时间、备注。', '追加不可覆盖的物流事件；按时间排序；敏感备注不对用户展示。', '用户可见物流轨迹。', 'P0\nAPI-ORDER-009\nAC-FULFILL-002'],
        ['FR-FULFILL-005', '配送估算', '地址摘要、sku。', '调用 MCP 工具；校验返回结构和时效；失败返回不可用标识。', '预计送达范围、来源、时间戳。', 'P0\nAPI-MCP-004\nAC-FULFILL-003'],
        ['FR-FULFILL-006', '状态追踪', 'orderId。', '记录每次合法/拒绝的状态变更、操作者、时间和 traceId。', '状态时间线与审计记录。', 'P0\nAPI-ORDER-004\nAC-FULFILL-002'],
    ])

    add_heading(doc, '5.7 知识库与索引任务', 2)
    add_function_table(doc, [
        ['FR-KB-001', '文档上传', 'PDF/DOCX/HTML/TXT、productId、类型、版本。', '校验格式≤20MB、权限和 contentHash；原件写 MinIO；创建异步任务。', 'sourceId、jobId、UPLOADED。', 'P0\nAPI-KB-001\nAC-KB-001'],
        ['FR-KB-002', '解析与清洗', 'MinIO 对象、元数据。', 'Tika/PDFBox 抽取文本和页码；去页眉噪声；文本过短标 NEEDS_REVIEW。', '解析文本、页码、状态。', 'P0\nAPI-KB-002\nAC-KB-001'],
        ['FR-KB-003', '分块', '清洗文本。', 'TokenTextSplitter 约 800 tokens、重叠约 120；继承来源/商品/版本元数据。', '有序 Document chunks。', 'P0\nAPI-KB-002\nAC-KB-002'],
        ['FR-KB-004', '向量化与索引', 'chunks。', 'bge-m3 生成 1024 维向量；维度校验；批量写 knowledge_chunk。', 'chunkId、索引数、INDEXED。', 'P0\nAPI-KB-003\nAC-KB-002'],
        ['FR-KB-005', '版本/去重', 'sourceId、version、contentHash。', '相同 hash 幂等；新版本激活后停用旧版本；引用保留历史可追踪。', '活动版本与变更记录。', 'P0\nAPI-KB-004/005\nAC-KB-002'],
        ['FR-KB-006', '检索测试', '问题、过滤、topK。', '显示 BM25、kNN、RRF 排名、分数、片段和来源。', '诊断结果。', 'P0\nAPI-KB-006\nAC-KB-003'],
        ['FR-KB-007', '失败重试', 'jobId/sourceId。', '从失败阶段幂等重试；限制次数；保存原因和处理人。', '新任务状态/错误详情。', 'P0\nAPI-KB-002/003\nAC-KB-003'],
        ['FR-KB-008', '黄金集评测', '100–300 条问题、期望来源/答案。', '批量运行检索与生成；计算 Recall@5、MRR、引用正确率、拒答率。', '评测报告与版本对比。', 'P0\nAPI-KB-007\nAC-KB-003'],
    ])

    add_heading(doc, '5.8 RAG 智能问答', 2)
    add_function_table(doc, [
        ['FR-RAG-001', '创建会话/提问', 'message、sessionId?、productId?。', '鉴权/游客限流；清洗输入；创建会话和 traceId。', 'SSE 连接与 accepted 事件。', 'P0\nAPI-RAG-001\nAC-RAG-003'],
        ['FR-RAG-002', '意图路由', '问题、会话上下文。', '区分商品知识、搜索、实时商品、本人订单、配送和高风险请求。', 'route、允许工具集。', 'P0\nAPI-RAG-001\nAC-RAG-001'],
        ['FR-RAG-003', '混合证据检索', '规范化问题、过滤元数据。', 'BM25+kNN 各取 top10，RRF 融合，最终约 top5；只用 ACTIVE 知识。', '证据片段、分数、来源。', 'P0\nAPI-RAG-001\nAC-RAG-001'],
        ['FR-RAG-004', '证据门槛/拒答', '融合结果、阈值。', '最高证据低于校准阈值或来源冲突时拒答/请求澄清；不得补写事实。', '拒答原因和可选建议。', 'P0\nAPI-RAG-001\nAC-RAG-002'],
        ['FR-RAG-005', '提示词与生成', 'question、context、toolResults、constraints。', '来源分区；防提示注入；限制上下文；ChatClient 调用 Qwen。', '基于证据的候选回答。', 'P0\nAPI-RAG-001\nAC-RAG-001'],
        ['FR-RAG-006', '流式回答与引用', '模型 token、引用元数据。', '按 accepted/retrieval/token/citation/done/error 事件推送；断线可停止生成。', '文本、引用、traceId、耗时。', 'P0\nAPI-RAG-001\nAC-RAG-003'],
        ['FR-RAG-007', '反馈与追踪', 'messageId、点赞/点踩、原因。', '校验会话归属；保存检索、模型、工具、耗时和匿名反馈。', 'feedbackId、已记录。', 'P0\nAPI-RAG-002/005\nAC-RAG-003'],
        ['FR-RAG-008', '会话历史', '当前用户、分页/删除。', '按 ownerId 查询；引用与工具摘要可见；删除执行软删除/保留审计。', '会话列表/删除结果。', 'P1\nAPI-RAG-003/004\nAC-RAG-004'],
    ])

    add_heading(doc, '5.9 MCP 实时工具', 2)
    add_function_table(doc, [
        ['FR-MCP-001', '工具白名单', '工具注册信息、JSON Schema、角色策略。', '仅注册三个只读工具；拒绝 SQL/Shell/任意 URL/写操作。', '可用工具清单。', 'P0\nAPI-MCP-001\nAC-MCP-001'],
        ['FR-MCP-002', '实时商品信息', 'productId、身份上下文。', '调用业务服务并校验商品可见性；短 TTL 缓存；返回最小字段。', '价格、库存、促销、source、timestamp。', 'P0\nAPI-MCP-002\nAC-MCP-001'],
        ['FR-MCP-003', '订单状态查询', 'orderId、JWT 身份。', 'MCP Server 二次校验订单归属；敏感字段脱敏。', '订单状态、物流阶段、更新时间。', 'P0\nAPI-MCP-003\nAC-MCP-001'],
        ['FR-MCP-004', '配送估算', '地址摘要、sku。', '调用物流 Mock；参数最小化；校验服务区域和返回时间。', '预计日期范围、可服务性、时间戳。', 'P0\nAPI-MCP-004\nAC-MCP-003'],
        ['FR-MCP-005', '结果校验与融合', '工具 JSON、ES 证据。', '按 Schema/字段白名单/时间戳校验；实时值覆盖索引旧值；分区注入 Prompt。', '可信 toolResults。', 'P0\nAPI-MCP-001\nAC-MCP-003'],
        ['FR-MCP-006', '超时与降级', '工具异常或 >3 秒。', '取消调用、熔断计数；保留静态知识；明确实时信息不可用。', 'DEGRADED 事件，不猜测。', 'P0\nAPI-MCP-001\nAC-MCP-002'],
        ['FR-MCP-007', '工具审计', 'traceId、工具、参数摘要、耗时、结果码。', '去除 PII/密钥后记录；管理员可检索；高风险参数触发告警。', 'mcp_call 记录。', 'P0\nAPI-ADMIN-006\nAC-MCP-003'],
    ])

    add_heading(doc, '5.10 客服与智能运营', 2)
    add_function_table(doc, [
        ['FR-CS-001', '咨询队列', '时间、意图、满意度、失败类型。', '按权限查询；PII 脱敏；聚合无答案/工具失败会话。', '咨询分页列表。', 'P1\nAPI-CS-001\nAC-CS-001'],
        ['FR-CS-002', '人工接管', 'sessionId、客服回复。', '创建工单；暂停 AI 自动回复；消息进入同一时间线。', '接管状态和回复事件。', 'P1\nAPI-CS-002\nAC-CS-001'],
        ['FR-CS-003', 'FAQ 维护', '问题、答案、来源、商品、版本。', '审核、发布、停用；发布触发知识索引；保留版本。', 'FAQ 与索引任务。', 'P1\nAPI-CS-003\nAC-CS-002'],
        ['FR-CS-004', '反馈分类', '回答反馈、traceId、问题类型。', '标记召回不足/生成错误/数据过期/工具失败；关联知识源。', '分类结果和改进任务。', 'P1\nAPI-CS-004\nAC-CS-002'],
        ['FR-CS-005', '质量报表', '日期、模型/Prompt/索引版本。', '聚合引用率、拒答率、首 token、工具成功率和反馈。', '可导出指标报表。', 'P1\nAPI-CS-005\nAC-CS-002'],
    ])

    add_heading(doc, '5.11 平台管理、审计与监控', 2)
    add_function_table(doc, [
        ['FR-ADMIN-001', '用户与角色', '用户状态、角色、权限点。', '管理员鉴权；角色组合；启停与变更审计；不能删除最后一个管理员。', '用户/角色新状态。', 'P0\nAPI-ADMIN-001/002\nAC-ADMIN-001'],
        ['FR-ADMIN-002', '系统配置', '模型、索引、阈值、topK、超时、限流。', '字段校验；敏感值加密/隐藏；版本化；变更后受控生效。', '配置版本与生效状态。', 'P0\nAPI-ADMIN-003\nAC-ADMIN-003'],
        ['FR-ADMIN-003', '服务健康', '健康检查请求。', '探测 MySQL、Redis、ES、MinIO、Ollama、MCP；区分 UP/DEGRADED/DOWN。', '组件健康与延迟。', 'P0\nAPI-ADMIN-004\nAC-ADMIN-002'],
        ['FR-ADMIN-004', '审计检索', '操作者、动作、目标、时间、traceId。', '只读过滤分页；敏感字段遮蔽；记录不可由普通管理员修改。', '审计日志列表。', 'P0\nAPI-ADMIN-005\nAC-ADMIN-002'],
        ['FR-ADMIN-005', '索引任务管理', '任务类型、状态、source/product。', '查看 Outbox/索引任务；单项重试；全量重建需二次确认。', '任务状态与错误。', 'P0\nAPI-ADMIN-007\nAC-CAT-003'],
        ['FR-ADMIN-006', '限流/告警', '阈值、窗口、服务指标。', 'Redis 限流；依赖失败、索引积压、工具超时触发告警。', '429 或告警事件。', 'P0\nAPI-ADMIN-003/004\nAC-ADMIN-002'],
        ['FR-ADMIN-007', '备份恢复', '备份计划/恢复点。', '备份 MySQL 与 MinIO 元数据；ES 可重建；恢复操作二次确认。', '备份记录/恢复报告。', 'P1\nAPI-ADMIN-008\nAC-ADMIN-003'],
    ])

    # 6. Interface requirements.
    add_heading(doc, '6. 接口需求', 1)
    add_heading(doc, '6.1 通用 API 约定', 2)
    add_table(doc, ['接口约束编号', '约定'], [
        ['API-CONV-001', '基础路径 /api；JSON 使用 UTF-8；时间使用 ISO 8601 且包含 +08:00；金额使用 decimal 字符串或两位小数。'],
        ['API-CONV-002', '访问令牌放在 Authorization: Bearer <token>；创建订单必须携带 Idempotency-Key。'],
        ['API-CONV-003', '分页参数 page 从 1 开始，size 默认 20、最大 100；分页响应包含 total/page/size/items。'],
        ['API-CONV-004', '普通成功 HTTP 200；创建 201；无响应体删除可用 204；业务错误仍使用匹配的 4xx/5xx。'],
        ['API-CONV-005', '所有响应和 SSE 终止事件包含 traceId；服务端日志通过 traceId 串联业务、ES、模型和 MCP。'],
    ], [1800, 7560], font_size=9.0)

    add_heading(doc, '6.2 统一请求与响应格式', 2)
    add_flow_block(doc, [
        '成功响应',
        '{',
        '  "code": "0", "message": "success",',
        '  "data": { ... }, "traceId": "tr_01J...",',
        '  "timestamp": "2026-08-04T10:00:00+08:00"',
        '}',
        '',
        '错误响应',
        '{',
        '  "code": "ORDER_OUT_OF_STOCK", "message": "商品库存不足",',
        '  "details": {"skuId":"SKU-001"}, "traceId": "tr_01J...",',
        '  "timestamp": "2026-08-04T10:00:00+08:00"',
        '}',
    ])

    add_heading(doc, '6.3 消费者与交易 API', 2)
    add_api_table(doc, [
        ['API-AUTH-001', 'POST /api/auth/register', '公开', 'username/mobile/password', 'userId,status', 'INVALID_ARGUMENT, CONFLICT'],
        ['API-AUTH-002', 'POST /api/auth/login', '公开', 'account,password', 'access/refresh,roles', 'UNAUTHORIZED, RATE_LIMITED'],
        ['API-AUTH-003', 'POST /api/auth/refresh', '刷新令牌', 'refreshToken', 'new token pair', 'UNAUTHORIZED'],
        ['API-AUTH-004', 'POST /api/auth/logout', '登录', 'refreshToken/session', 'success', 'UNAUTHORIZED'],
        ['API-AUTH-005', 'GET /api/users/me', '本人', '无', 'masked profile', 'UNAUTHORIZED'],
        ['API-AUTH-006', 'PATCH /api/users/me', '本人', 'editable profile fields', 'updated profile', 'INVALID_ARGUMENT'],
        ['API-AUTH-007', 'GET, POST /api/users/me/addresses', '本人', 'address fields', 'list/created address', 'INVALID_ARGUMENT'],
        ['API-AUTH-008', 'PATCH, DELETE /api/users/me/addresses/{id}', '本人', 'addressId, fields', 'updated/deleted', 'FORBIDDEN, NOT_FOUND'],
        ['API-CAT-001', 'GET /api/categories', '公开', 'enabled=true', 'category tree', 'DEPENDENCY_UNAVAILABLE'],
        ['API-CAT-002', 'GET /api/products', '公开', 'page,size,category,brand', 'product page', 'INVALID_ARGUMENT'],
        ['API-CAT-003', 'GET /api/products/{productId}', '公开', 'productId', 'SPU/SKU/detail', 'NOT_FOUND'],
        ['API-SEARCH-001', 'GET /api/search/products', '公开', 'q,filters,sort,page', 'hybrid result page', 'INVALID_ARGUMENT, DEPENDENCY_UNAVAILABLE'],
        ['API-SEARCH-002', 'GET /api/search/suggestions', '公开限流', 'prefix', 'suggestions', 'RATE_LIMITED'],
        ['API-CART-001', 'GET /api/cart', '消费者', '无', 'cart with validity', 'UNAUTHORIZED'],
        ['API-CART-002', 'POST /api/cart/items', '消费者', 'skuId,quantity', 'cart item', 'OUT_OF_STOCK'],
        ['API-CART-003', 'PATCH /api/cart/items/{skuId}', '本人', 'quantity,selected', 'updated item', 'CONFLICT, OUT_OF_STOCK'],
        ['API-CART-004', 'DELETE /api/cart/items/{skuId}', '本人', 'skuId', 'success', 'NOT_FOUND'],
        ['API-CART-005', 'POST /api/cart/merge', '消费者', 'guest items', 'merged/conflicts', 'INVALID_ARGUMENT'],
        ['API-CART-006', 'POST /api/cart/validate', '消费者', 'selectedSkuIds,addressId', 'valid items/changes', 'OUT_OF_STOCK'],
        ['API-ORDER-001', 'POST /api/orders/preview', '消费者', 'items,addressId', 'snapshot,previewToken', 'OUT_OF_STOCK'],
        ['API-ORDER-002', 'POST /api/orders', '消费者', 'previewToken + idempotency', 'orderId,status,amount', 'OUT_OF_STOCK, IDEMPOTENCY_REPLAY'],
        ['API-ORDER-003', 'GET /api/orders', '消费者', 'status,page,size', 'own order page', 'UNAUTHORIZED'],
        ['API-ORDER-004', 'GET /api/orders/{orderId}', '本人/授权后台', 'orderId', 'order timeline/detail', 'FORBIDDEN, NOT_FOUND'],
        ['API-ORDER-005', 'POST /api/orders/{orderId}/cancel', '本人', 'reason', 'CANCELLED', 'INVALID_STATE'],
        ['API-ORDER-006', 'POST /api/orders/{orderId}/mock-pay', '本人', 'result=SUCCESS / CANCEL', 'payment/order status', 'INVALID_STATE'],
        ['API-ORDER-007', 'POST /api/orders/{orderId}/confirm', '本人', 'orderId', 'COMPLETED', 'INVALID_STATE'],
        ['API-ORDER-010', 'POST /api/orders/{orderId}/after-sales', '本人', 'itemId,reason,fileIds', 'afterSaleId,status', 'INVALID_STATE'],
    ])

    add_heading(doc, '6.4 管理、知识、AI 与 MCP 接口', 2)
    add_api_table(doc, [
        ['API-CAT-004', 'POST /api/admin/products', '商品运营', 'SPU fields', 'productId,version', 'INVALID_ARGUMENT'],
        ['API-CAT-005', 'PUT /api/admin/products/{id}', '商品运营', 'version + SPU fields', 'new version', 'CONFLICT'],
        ['API-CAT-006', 'PATCH /api/admin/products/{id}/status', '商品运营', 'ON_SALE / OFF_SALE', 'status,syncJob', 'INVALID_STATE'],
        ['API-CAT-007', 'POST /api/admin/products/{id}/files', '商品运营', 'multipart file', 'fileId,url', 'FILE_TYPE_NOT_ALLOWED'],
        ['API-CAT-008', 'POST, PUT /api/admin/products/{id}/skus', '商品运营', 'SKU fields', 'skuId,version', 'CONFLICT'],
        ['API-CAT-009', 'POST /api/admin/inventory/adjustments', '仓储', 'skuId,delta,reason', 'balance,recordId', 'OUT_OF_STOCK'],
        ['API-CAT-010', 'POST /api/admin/products/{id}/sync', '商品运营', 'productId', 'jobId', 'INDEX_SYNC_FAILED'],
        ['API-SEARCH-003', 'POST /api/admin/search/diagnostics', 'AI/商品运营', 'q,filters,topK', 'rank lists/timing', 'DEPENDENCY_UNAVAILABLE'],
        ['API-ORDER-008', 'GET /api/admin/orders', '客服/仓储', 'filters,page', 'masked order page', 'FORBIDDEN'],
        ['API-ORDER-009', 'POST /api/admin/orders/{id}/shipments', '仓储', 'carrier,trackingNo,event', 'shipment/status', 'INVALID_STATE'],
        ['API-KB-001', 'POST /api/admin/knowledge/sources', '知识运营', 'multipart + metadata', 'sourceId,jobId', 'FILE_TYPE_NOT_ALLOWED'],
        ['API-KB-002', 'GET /api/admin/knowledge/jobs/{jobId}', '知识运营', 'jobId', 'stage,progress,error', 'NOT_FOUND'],
        ['API-KB-003', 'POST /api/admin/knowledge/{sourceId}/reindex', '知识运营', 'sourceId', 'new jobId', 'INDEX_SYNC_FAILED'],
        ['API-KB-004', 'POST /api/admin/knowledge/{sourceId}/publish', '知识运营', 'version', 'ACTIVE version', 'INVALID_STATE'],
        ['API-KB-005', 'POST /api/admin/knowledge/{sourceId}/disable', '知识运营', 'reason', 'DISABLED', 'INVALID_STATE'],
        ['API-KB-006', 'POST /api/admin/knowledge/retrieval-test', '知识运营', 'question,filters,topK', 'BM25/kNN/RRF', 'DEPENDENCY_UNAVAILABLE'],
        ['API-KB-007', 'POST /api/admin/evaluations', '知识运营', 'datasetId,versions', 'evaluationJobId', 'INVALID_ARGUMENT'],
        ['API-RAG-001', 'POST /api/assistant/chat/stream', '公开限流/消费者', 'message,sessionId,productId', 'SSE events', 'RAG_NO_EVIDENCE, RATE_LIMITED'],
        ['API-RAG-002', 'POST /api/assistant/feedback', '会话所有者', 'messageId,rating,reason', 'feedbackId', 'FORBIDDEN'],
        ['API-RAG-003', 'GET /api/assistant/sessions', '消费者', 'page,size', 'session page', 'UNAUTHORIZED'],
        ['API-RAG-004', 'DELETE /api/assistant/sessions/{id}', '会话所有者', 'sessionId', 'deleted', 'FORBIDDEN'],
        ['API-RAG-005', 'GET /api/admin/ai/traces/{traceId}', 'AI 运营', 'traceId', 'redacted trace', 'NOT_FOUND'],
        ['API-MCP-001', 'POST /mcp (JSON-RPC)', '服务身份', 'initialize/tools/list/tools/call', 'MCP result/error', 'MCP_TOOL_DENIED'],
        ['API-MCP-002', 'tools/call getProductRealtimeInfo', '允许角色', 'productId', 'price/stock/source/time', 'MCP_TOOL_TIMEOUT'],
        ['API-MCP-003', 'tools/call getOrderStatus', '本人/授权', 'orderId + identity', 'order stage/time', 'MCP_TOOL_DENIED'],
        ['API-MCP-004', 'tools/call estimateDelivery', '允许角色', 'address summary,sku', 'date range/source/time', 'MCP_TOOL_TIMEOUT'],
        ['API-CS-001', 'GET /api/admin/support/conversations', '客服', 'filters,page', 'masked queue', 'FORBIDDEN'],
        ['API-CS-002', 'POST /api/admin/support/conversations/{id}/takeover', '客服', 'message', 'ticket/status', 'CONFLICT'],
        ['API-CS-003', 'POST, PUT /api/admin/faqs', '客服', 'FAQ/version/source', 'faqId,indexJob', 'INVALID_ARGUMENT'],
        ['API-CS-004', 'POST /api/admin/ai/issues', '客服/AI 运营', 'traceId,category', 'issueId', 'NOT_FOUND'],
        ['API-CS-005', 'GET /api/admin/ai/quality', 'AI 运营', 'date,version', 'metrics/export', 'INVALID_ARGUMENT'],
        ['API-ADMIN-001', 'GET, PATCH /api/admin/users', '管理员', 'filters/status', 'users/new status', 'FORBIDDEN'],
        ['API-ADMIN-002', 'GET, PUT /api/admin/roles', '管理员', 'role permissions', 'role version', 'CONFLICT'],
        ['API-ADMIN-003', 'GET, PUT /api/admin/config', '管理员', 'versioned config', 'masked config/status', 'INVALID_ARGUMENT'],
        ['API-ADMIN-004', 'GET /api/admin/health', '管理员/监控', 'deep=false / true', 'component status', 'DEPENDENCY_UNAVAILABLE'],
        ['API-ADMIN-005', 'GET /api/admin/audit-logs', '审计权限', 'filters,page', 'redacted logs', 'FORBIDDEN'],
        ['API-ADMIN-006', 'GET /api/admin/mcp-calls', '管理员', 'tool,result,date', 'redacted calls', 'FORBIDDEN'],
        ['API-ADMIN-007', 'GET, POST /api/admin/index-jobs', '管理员/运营', 'filters or retry id', 'job/status', 'INDEX_SYNC_FAILED'],
        ['API-ADMIN-008', 'POST /api/admin/backups / restores', '管理员', 'scope,confirmation', 'job/report', 'INVALID_STATE'],
    ])

    add_heading(doc, '6.5 关键请求、SSE 与 MCP 格式', 2)
    add_flow_block(doc, [
        '创建订单请求',
        'POST /api/orders  |  Idempotency-Key: 01JORDER...',
        '{"previewToken":"pv_01J..."}',
        '→ {"code":"0","data":{"orderId":"O202608040001","status":"PENDING_PAYMENT","amount":"399.00"},...}',
        '',
        '问答请求与事件',
        '{"sessionId":"s_01J...","message":"这款耳机现在有货吗？续航多久？","productId":"P1001"}',
        'event: accepted   data: {"traceId":"tr_..."}',
        'event: retrieval  data: {"count":5}',
        'event: token      data: {"text":"根据产品说明..."}',
        'event: citation   data: {"sourceId":"KS-10","page":3}',
        'event: done       data: {"status":"COMPLETED","durationMs":4820}',
        '',
        'MCP 工具结果',
        '{"productId":"P1001","price":"399.00","stock":17,"promotion":null,',
        ' "source":"inventory-service","timestamp":"2026-08-04T10:30:00+08:00"}',
    ])

    add_heading(doc, '6.6 错误码定义', 2)
    add_table(doc, ['错误编号', 'code', 'HTTP', '触发条件', '客户端处理'], [
        ['ERR-001', 'INVALID_ARGUMENT', '400', '参数缺失、格式/范围非法。', '标出字段并允许修正。'],
        ['ERR-002', 'UNAUTHORIZED', '401', '未登录、令牌无效或过期。', '尝试刷新或跳转登录。'],
        ['ERR-003', 'FORBIDDEN', '403', '角色不足或对象不属于当前用户。', '提示无权限，不暴露对象详情。'],
        ['ERR-004', 'NOT_FOUND', '404', '资源不存在或对当前用户不可见。', '展示不存在/已失效。'],
        ['ERR-005', 'CONFLICT', '409', '版本冲突、重复唯一键或人工接管冲突。', '刷新数据后重试。'],
        ['ERR-006', 'IDEMPOTENCY_REPLAY', '409', '相同幂等键已处理。', '读取并展示原结果，不重复提交。'],
        ['ERR-007', 'OUT_OF_STOCK', '409', '库存不足或预占失败。', '展示缺货 SKU，返回购物车。'],
        ['ERR-008', 'INVALID_STATE', '409', '订单/商品/知识状态不允许操作。', '刷新状态和可操作项。'],
        ['ERR-009', 'RATE_LIMITED', '429', '游客问答、登录或 AI 并发超限。', '读取 Retry-After 后再试。'],
        ['ERR-010', 'DEPENDENCY_UNAVAILABLE', '503', 'ES、模型、MinIO 或 MCP 不可用。', '展示降级信息和 traceId。'],
        ['ERR-011', 'DEPENDENCY_TIMEOUT', '504', '外部依赖超过配置超时。', '允许重试；AI 保留可靠内容。'],
        ['ERR-012', 'RAG_NO_EVIDENCE', '200/422', '没有达到阈值的可靠证据。', '展示拒答与澄清建议。'],
        ['ERR-013', 'MCP_TOOL_DENIED', '403', '工具不在白名单或参数/身份越权。', '停止调用并记录审计。'],
        ['ERR-014', 'MCP_TOOL_TIMEOUT', '504', 'MCP 工具超过 3 秒。', '标记实时信息不可用。'],
        ['ERR-015', 'INDEX_SYNC_FAILED', '500/503', '索引写入、mapping 或任务失败。', '后台展示失败阶段并允许重试。'],
        ['ERR-016', 'FILE_TYPE_NOT_ALLOWED', '415', '文件类型、大小或内容不允许。', '提示允许类型和限制。'],
        ['ERR-017', 'INTERNAL_ERROR', '500', '未分类服务器异常。', '展示通用提示和 traceId。'],
    ], [950, 2050, 650, 3400, 2310], font_size=8.0)

    # 7. Data requirements.
    add_heading(doc, '7. 数据需求与状态约束', 1)
    add_heading(doc, '7.1 核心数据对象', 2)
    add_table(doc, ['数据编号', '对象 / 事实源', '关键字段', '约束'], [
        ['DATA-001', 'user/address · MySQL', 'userId,status,passwordHash,roleIds,addressCipher', '账号唯一；密码不可逆；地址加密；订单使用地址快照。'],
        ['DATA-002', 'product/sku · MySQL', 'productId,skuId,version,status,price', '价格非负；SKU 唯一；状态机；ES 仅可重建副本。'],
        ['DATA-003', 'inventory · MySQL', 'skuId,available,reserved,version', 'available/reserved 不得为负；每次变化有流水与幂等键。'],
        ['DATA-004', 'cart/order/order_item · MySQL', 'ownerId,orderNo,status,amountSnapshot', '订单号唯一；订单项、金额和地址快照不可随主数据变化。'],
        ['DATA-005', 'knowledge_source · MinIO+MySQL', 'sourceId,objectKey,hash,version,status', '原文件私有；hash 去重；只有 ACTIVE 参与检索。'],
        ['DATA-006', 'knowledge_chunk · ES', 'chunkId,content,embedding[1024],source,page,version', 'cosine/HNSW；元数据完整；sourceId 可追溯。'],
        ['DATA-007', 'chat/ai_trace/mcp_call · MySQL/日志', 'sessionId,traceId,citations,tool,duration,result', '按 ownerId；不记录 PII/密钥明文；支持质量评测。'],
        ['DATA-008', 'outbox/index_job/audit_log · MySQL', 'eventId,targetVersion,status,retry,actor,before/after', '幂等消费；失败可重试；审计追加写，不允许业务端修改。'],
    ], [1200, 2300, 2800, 3060], font_size=8.5)

    add_heading(doc, '7.2 状态机', 2)
    add_table(doc, ['状态编号', '对象', '合法流转', '拒绝条件'], [
        ['STATE-001', '商品', 'DRAFT → PENDING_REVIEW → ON_SALE → OFF_SALE', '缺少分类/主图/可售 SKU 不得上架；下架后不可新加车。'],
        ['STATE-002', '订单', 'PENDING_PAYMENT → PAID → PICKING → SHIPPED → COMPLETED', '不得跳跃/逆向；只有本人可确认收货。'],
        ['STATE-003', '订单异常', 'PENDING_PAYMENT → CANCELLED；PAID/SHIPPED → AFTER_SALE（P1）', '发货后用户不得直接取消；释放/退款必须幂等。'],
        ['STATE-004', '知识源', 'UPLOADED → PARSING → INDEXING → ACTIVE；任一步 → FAILED/NEEDS_REVIEW；ACTIVE → DISABLED', '失败未修复不得发布；旧版本停用后不参与新检索。'],
        ['STATE-005', 'AI 请求', 'RECEIVED → RETRIEVING → TOOL_CALLING? → GENERATING → COMPLETED/DEGRADED/FAILED', '工具失败不能伪装 COMPLETED；无证据不得生成事实回答。'],
    ], [1200, 1250, 4300, 2610], font_size=8.6)

    add_heading(doc, '7.3 数据保留与删除', 2)
    add_table(doc, ['数据编号', '保留要求'], [
        ['DATA-RET-001', '订单、库存流水和管理员审计在毕设环境至少保留 180 天；删除采用软删除或状态停用。'],
        ['DATA-RET-002', 'AI 会话默认保留 90 天，用户可删除可见会话；安全审计仅保留匿名 trace 与必要元数据。'],
        ['DATA-RET-003', '原知识文件按版本保留；停用版本不得参与检索，但历史引用仍能定位来源和版本。'],
        ['DATA-RET-004', 'Redis 缓存可随时重建；ES 索引可由 MySQL/MinIO 重建，不作为唯一备份。'],
    ], [1700, 7660], font_size=9.0)

    # 8. Non-functional requirements.
    add_heading(doc, '8. 非功能需求', 1)
    add_heading(doc, '8.1 性能与容量', 2)
    add_table(doc, ['需求编号', '指标', '测量条件 / 通过口径', '优先级'], [
        ['NFR-PERF-001', '普通商品搜索 p95 ≤ 500 ms。', '预热后，1–10 万商品，20 并发，连续 5 分钟；不含前端网络。', 'P0'],
        ['NFR-PERF-002', '除 AI/文件外普通 API p95 ≤ 800 ms、错误率 <1%。', '20 并发，核心读写混合场景，依赖正常。', 'P0'],
        ['NFR-PERF-003', 'RAG 首 token p95 ≤ 3 s；完整回答 p95 ≤ 15 s。', '2–5 并发，本地 7B 模型，回答不超过 500 中文字；分别记录检索/模型耗时。', 'P0'],
        ['NFR-PERF-004', '单个本地 MCP 工具 p95 ≤ 500 ms；硬超时 ≤3 s。', '缓存命中/未命中分别测试；超时必须降级。', 'P0'],
        ['NFR-PERF-005', '商品/知识变更到 ES 可检索 p95 ≤60 s。', 'Outbox 正常；记录提交时间与 ES 版本。', 'P0'],
        ['NFR-PERF-006', '文档上传受理响应 ≤2 s。', '≤20MB 文件；解析、Embedding 和索引异步执行。', 'P0'],
        ['NFR-CAP-001', '支持 1–10 万商品、5–30 万知识分片。', '固定样本导入后搜索/RAG 指标仍满足目标。', 'P0'],
        ['NFR-CONC-001', '普通业务并发用户数 ≥20。', '登录、浏览、购物车和订单混合脚本。', 'P0'],
        ['NFR-CONC-002', 'AI 并发请求数 2–5；超限排队或 429。', '不得导致 JVM OOM 或普通商城不可用。', 'P0'],
    ], [1500, 3300, 3660, 900], font_size=8.5)

    add_heading(doc, '8.2 安全与隐私', 2)
    add_table(doc, ['需求编号', '安全要求', '验证方式'], [
        ['NFR-SEC-001', '生产/演示外部访问使用 TLS 1.2+；禁止明文 HTTP 传输令牌和个人信息。', '协议扫描与代理抓包。'],
        ['NFR-SEC-002', '密码使用 BCrypt（cost ≥10）存储；任何接口、日志和备份不得出现明文密码。', '数据库与日志抽查。'],
        ['NFR-SEC-003', '地址、手机号等敏感字段使用 AES-256-GCM 或等价应用层加密；密钥通过环境变量/秘密管理注入。', '数据库字段与配置检查。'],
        ['NFR-SEC-004', 'JWT + RBAC + 对象归属三层校验；越权访问他人订单、地址、会话返回 403/404。', '水平/垂直越权测试。'],
        ['NFR-SEC-005', 'MinIO 使用私有桶和短时签名 URL；禁止公开匿名读写。', '桶策略与过期 URL 测试。'],
        ['NFR-SEC-006', '输入执行长度、类型、枚举和白名单校验；防 SQL/脚本/提示词注入；数据库使用参数化查询。', 'OWASP 用例与恶意提示测试。'],
        ['NFR-SEC-007', 'MCP 仅三个只读工具；参数按 JSON Schema 校验；工具结果视为不可信内容。', '工具越权、额外字段和注入测试。'],
        ['NFR-SEC-008', '日志含 traceId 但不记录 JWT、密码、完整地址、手机号、模型密钥或 PII 明文。', '日志关键词与采样审计。'],
        ['NFR-SEC-009', '登录、游客问答、管理写操作和 MCP 调用配置 Redis 限流；429 返回 Retry-After。', '突发流量测试。'],
    ], [1600, 5650, 2110], font_size=8.5)

    add_heading(doc, '8.3 可用性、可靠性与恢复', 2)
    add_table(doc, ['需求编号', '指标 / 行为', '通过口径'], [
        ['NFR-AVL-001', '核心商城月度在线率目标 ≥99.9%，计划维护除外。', '健康探针按 1 分钟采样；月度不可用时间不超过约 43.8 分钟。'],
        ['NFR-AVL-002', 'ES/模型/MCP 单点故障不得造成全站白屏。', '商城交易继续可用；搜索/AI 显示明确降级和 traceId。'],
        ['NFR-REL-001', '外部调用具备超时、有限重试、熔断和隔离；非幂等写操作不得自动重试。', '故障注入验证次数和状态。'],
        ['NFR-REL-002', '订单创建、支付模拟、库存预占/释放和索引消费必须幂等。', '重复请求结果一致且无重复扣减。'],
        ['NFR-REL-003', 'MySQL 每日备份；MinIO 原件可备份；ES 可从事实源重建。', '恢复演练：RPO ≤24h，RTO ≤4h（毕设环境）。'],
        ['NFR-REL-004', 'SSE 断开后服务端在 5 秒内停止无消费者生成或记录取消。', '主动断网/关闭页面测试。'],
    ], [1600, 4400, 3360], font_size=8.7)

    add_heading(doc, '8.4 易用性、兼容性、可维护性与可观测性', 2)
    add_table(doc, ['需求编号', '要求', '验收方式'], [
        ['NFR-USE-001', '加载、空结果、缺货、权限不足、模型失败和工具不可用均显示可操作提示，不得白屏或静默失败。', '全状态 UI 冒烟测试。'],
        ['NFR-USE-002', '商城支持 Chrome/Edge 最近两个稳定版本；≥1280px 桌面完整，移动端可完成浏览、问答和下单主流程。', '桌面与 390px 视口测试。'],
        ['NFR-OBS-001', '每个请求记录 traceId、模块、耗时、结果码；AI 额外记录检索、首 token、完整生成和工具耗时。', '日志/指标关联查询。'],
        ['NFR-OBS-002', 'Actuator/Micrometer 暴露健康、JVM、HTTP、ES、AI、MCP 和索引队列指标；敏感端点受保护。', '监控端点与权限测试。'],
        ['NFR-MAIN-001', '代码按模块化单体划分；模块间通过服务接口/事件协作，不跨模块直接修改表。', '架构测试与代码评审。'],
        ['NFR-MAIN-002', '数据库变更使用 Flyway；接口使用 OpenAPI；依赖和模型版本固定，不使用 SNAPSHOT。', '全新环境迁移与构建。'],
        ['NFR-TEST-001', '核心领域单元测试覆盖率目标 ≥70%；订单、RAG、MCP 与索引具备集成/契约测试。', 'CI 报告和测试清单。'],
    ], [1600, 5500, 2260], font_size=8.5)

    # 9. Acceptance.
    add_heading(doc, '9. 验收标准', 1)
    add_body(doc, '验收使用固定测试数据、可重复脚本和可核对输出。每个验收编号至少形成一个测试用例；性能与安全按第 9.3 节独立验收。')

    add_heading(doc, '9.1 业务功能模块验收', 2)
    add_acceptance_table(doc, [
        ['AC-AUTH-001', '注册/登录', '新账号、重复账号、错误密码。', '注册成功后密码仅存哈希；重复账号 409；正确登录返回令牌；连续错误触发限流。', 'FR-AUTH-001/002'],
        ['AC-AUTH-002', '权限/归属', '消费者 A/B、后台各角色。', 'A 查询 B 的订单/地址/会话返回 403/404；商品运营不能发货；仓储不能改商品正文。', 'FR-AUTH-004'],
        ['AC-AUTH-003', '令牌/资料/地址', '过期刷新令牌、多地址。', '令牌轮换后旧令牌失效；默认地址唯一；个人字段脱敏返回。', 'FR-AUTH-003/005/006'],
        ['AC-CAT-001', '目录/详情', '上架、下架、多个 SKU 商品。', '公开列表只显示上架商品；详情包含 SKU/图片/参数；下架直访不可见。', 'FR-CAT-001~003'],
        ['AC-CAT-002', '商品维护', '商品运营账号、缺字段商品。', '完整商品可保存并上架；缺主图/可售 SKU 被拒；库存负数被拒并审计。', 'FR-CAT-004~006'],
        ['AC-CAT-003', '同步', '商品更新、模拟 ES 首次失败。', 'MySQL 先成功；60 秒目标内 ES 版本一致；失败可见并重试成功，无重复文档。', 'FR-CAT-007, FR-ADMIN-005'],
        ['AC-SEARCH-001', '混合搜索', '品牌、型号、同义问法与筛选。', '关键词和语义问题均召回目标商品；过滤/排序/分页正确；p95 满足指标。', 'FR-SEARCH-001/002'],
        ['AC-SEARCH-002', '联想/无结果', '短前缀、无匹配词。', '最多 10 条合法联想；零结果返回空列表和建议，不返回虚构商品。', 'FR-SEARCH-003/004'],
        ['AC-SEARCH-003', '检索诊断', '管理员问题与 topK。', '能查看 BM25/kNN/RRF 排名和耗时；无向量原值和敏感信息。', 'FR-SEARCH-005'],
        ['AC-CART-001', '购物车 CRUD', '可售 SKU、缺货 SKU。', '加入/改量/选中/删除结果正确；失效或超库存项明确标记；他人不可操作。', 'FR-CART-001~004'],
        ['AC-CART-002', '结算校验', '加入后修改价格/库存。', '预览使用最新 MySQL 值并返回变更提示；客户端旧金额不能成为成交金额。', 'FR-CART-006'],
        ['AC-CART-003', '游客车合并', '重复 SKU、下架 SKU。', '数量按规则合并；下架项进入冲突清单；不产生非法购物车项。', 'FR-CART-005'],
        ['AC-ORDER-001', '预览/建单/幂等', '同一 previewToken 与幂等键提交两次。', '只生成一个订单和一次库存预占；第二次返回同一 orderId 和金额。', 'FR-ORDER-001/002'],
        ['AC-ORDER-002', '支付/状态机', '待支付、已支付、已发货订单。', '合法状态推进；非法跳转 409；取消释放库存；确认收货只在已发货可用。', 'FR-ORDER-003/006/007'],
        ['AC-ORDER-003', '订单查询权限', '消费者 A/B、客服、仓储。', '消费者仅见本人；客服脱敏；仓储可处理履约字段；操作留 traceId。', 'FR-ORDER-004/005/008'],
        ['AC-ORDER-004', '简化售后', '完成订单与超期订单。', '期限内创建售后单并可审核；超期拒绝；无真实退款调用。', 'FR-ORDER-009'],
        ['AC-FULFILL-001', '库存一致性', '并发下单、重复释放、负调整。', '库存不为负；重复操作不重复变更；流水前后值可对账。', 'FR-FULFILL-001/002'],
        ['AC-FULFILL-002', '发货与轨迹', 'PAID 订单、物流单号和节点。', '发货转 SHIPPED；节点顺序正确；内部备注不对消费者显示。', 'FR-FULFILL-003/004/006'],
        ['AC-FULFILL-003', '配送估算', '可服务/不可服务地址。', '返回日期范围、source、timestamp；工具失败明确不可用且不猜测。', 'FR-FULFILL-005'],
        ['AC-KB-001', '上传/解析', 'PDF/DOCX/TXT、重复文件、扫描 PDF。', '合法文件 2 秒内受理；重复 hash 不重复建库；无文本扫描件标待处理。', 'FR-KB-001/002'],
        ['AC-KB-002', '分块/向量/版本', '带页码文档两个版本。', '分片继承来源/页码；向量 1024 维；新版本激活后旧版不参与检索。', 'FR-KB-003~005'],
        ['AC-KB-003', '诊断/重试/评测', '失败任务与黄金集。', '失败阶段可幂等重试；诊断显示三路排名；输出 Recall@5、MRR、引用率、拒答率。', 'FR-KB-006~008'],
        ['AC-RAG-001', '有证据回答', '至少 20 个标准商品问题。', '回答关键事实与证据一致，包含来源/页码或商品，且检索 trace 可复现。', 'FR-RAG-002/003/005'],
        ['AC-RAG-002', '无证据拒答', '知识库外问题和冲突证据。', '系统明确不确定/请求澄清，不生成价格、库存或政策事实。', 'FR-RAG-004'],
        ['AC-RAG-003', 'SSE/反馈/追踪', '正常生成、断线、模型故障。', '事件顺序合法并有 done/error；断线停止；反馈绑定 messageId；trace 含各阶段耗时。', 'FR-RAG-001/006/007'],
        ['AC-RAG-004', '会话历史', '消费者 A/B 多会话。', '仅本人可查看/删除；引用可回看；B 无法访问 A。', 'FR-RAG-008'],
        ['AC-MCP-001', '工具与权限', '三个工具、伪造工具名、他人订单。', '仅白名单工具可调用；他人订单 403；正常结果字段最小且有时间戳。', 'FR-MCP-001~003'],
        ['AC-MCP-002', '超时降级', '工具延迟 >3 秒/服务断开。', '调用终止；RAG 静态内容仍可返回；明确实时信息不可用；无伪造字段。', 'FR-MCP-006'],
        ['AC-MCP-003', 'Schema/融合/审计', '缺字段、过期 timestamp、含注入文本结果。', '非法结果不进入 Prompt；实时合法值覆盖旧索引；审计无 PII 明文。', 'FR-MCP-004/005/007'],
        ['AC-CS-001', '咨询/接管', '工具失败会话、两名客服抢单。', '队列可筛选；仅一人接管成功；接管后 AI 暂停；用户收到客服回复。', 'FR-CS-001/002'],
        ['AC-CS-002', 'FAQ/质量闭环', '新增 FAQ、错误回答 trace。', '发布 FAQ 触发索引；错误可分类；报表按版本展示指标变化。', 'FR-CS-003~005'],
        ['AC-ADMIN-001', '用户角色', '管理员与最后管理员账号。', '角色变更即时影响 API；不能停用最后管理员；全部变更留审计。', 'FR-ADMIN-001'],
        ['AC-ADMIN-002', '健康/审计/告警', '依赖正常与故障场景。', '健康状态准确；故障触发告警；审计可按 traceId 查询且字段脱敏。', 'FR-ADMIN-003/004/006'],
        ['AC-ADMIN-003', '配置/备份', '非法阈值、合法配置、备份恢复。', '非法配置拒绝；敏感值不回显；备份可恢复核心数据，ES 可重建。', 'FR-ADMIN-002/007'],
    ])

    add_heading(doc, '9.2 端到端主线验收', 2)
    add_flow_block(doc, [
        'AC-E2E-001  注册登录 → 混合搜索 → 商品详情 → AI 询问说明与实时库存',
        '            → 加入购物车 → 订单预览 → 幂等建单 → 模拟支付',
        '            → 仓储发货 → 本人订单/MCP 查询 → 确认收货',
        '',
        'AC-E2E-002  后台修改商品 → MySQL/Outbox → ES 同步 → 前台搜索生效',
        '            → 上传新知识 → 解析/分块/向量化/发布 → RAG 引用新版本',
        '',
        '通过条件：全链路使用同一 traceId 体系；无越权；状态机合法；依赖故障有明确降级；',
        '          订单/库存可对账；AI 结论有证据或拒答；实时字段有来源和时间戳。',
    ])

    add_heading(doc, '9.3 非功能验收', 2)
    add_acceptance_table(doc, [
        ['AC-NFR-001', '性能/并发', '1–10 万商品、≥5 万分片；JMeter 混合负载。', '搜索 p95≤500ms；普通 API p95≤800ms；20 并发错误率<1%；AI 指标分别记录。', 'NFR-PERF-*, NFR-CONC-*'],
        ['AC-NFR-002', '安全', 'A/B 用户、各后台角色、恶意输入和过期 URL。', '越权阻断；密码/PII/密钥不进日志；MinIO 私有；MCP 非白名单工具拒绝。', 'NFR-SEC-001~009'],
        ['AC-NFR-003', '可用/可靠', '关闭 ES、Ollama、MCP；重复交易请求。', '商城不白屏；AI/搜索降级；幂等无重复扣减；健康状态反映故障。', 'NFR-AVL-*, NFR-REL-*'],
        ['AC-NFR-004', '可维护/可观测', '全新 Docker 环境和一次 AI 请求。', 'Flyway 自动完成；OpenAPI 可访问；traceId 串联 HTTP/ES/AI/MCP；指标端点受保护。', 'NFR-OBS-*, NFR-MAIN-*'],
    ])

    # 10. Traceability.
    add_heading(doc, '10. 需求追踪矩阵', 1)
    add_body(doc, '功能需求表已在每行给出接口与验收编号；下表进一步把角色、数据、非功能约束和验收模块关联起来。变更任一编号时，必须检查同一行的下游项目。')
    add_table(doc, ['追踪编号', '功能需求', '主要角色', '数据/数据流', '接口', '验收/关键 NFR'], [
        ['TRC-001', 'FR-AUTH-*', 'ROLE-001/002/006', 'DATA-001, DFD-001', 'API-AUTH-*, API-ADMIN-002', 'AC-AUTH-*, NFR-SEC-002/004'],
        ['TRC-002', 'FR-CAT-*', 'ROLE-001/002/004/005', 'DATA-002/003, DFD-002/007', 'API-CAT-*', 'AC-CAT-*, NFR-PERF-005'],
        ['TRC-003', 'FR-SEARCH-*', 'ROLE-001/002/004', 'DATA-002/006, DFD-002', 'API-SEARCH-*', 'AC-SEARCH-*, NFR-PERF-001'],
        ['TRC-004', 'FR-CART-*', 'ROLE-002', 'DATA-003/004, DFD-003', 'API-CART-*', 'AC-CART-*, NFR-SEC-004'],
        ['TRC-005', 'FR-ORDER-*', 'ROLE-002/003/005', 'DATA-003/004/008, DFD-003', 'API-ORDER-*', 'AC-ORDER-*, NFR-REL-002'],
        ['TRC-006', 'FR-FULFILL-*', 'ROLE-002/005', 'DATA-003/004, DFD-003/006', 'API-CAT-009, API-ORDER-009, API-MCP-004', 'AC-FULFILL-*'],
        ['TRC-007', 'FR-KB-*', 'ROLE-003/004/006', 'DATA-005/006/008, DFD-004', 'API-KB-*', 'AC-KB-*, NFR-PERF-006'],
        ['TRC-008', 'FR-RAG-*', 'ROLE-001/002/003/007', 'DATA-006/007, DFD-005', 'API-RAG-*', 'AC-RAG-*, NFR-PERF-003'],
        ['TRC-009', 'FR-MCP-*', 'ROLE-002/003/005/007/008', 'DATA-007, DFD-006', 'API-MCP-*, API-ADMIN-006', 'AC-MCP-*, NFR-PERF-004'],
        ['TRC-010', 'FR-CS-*', 'ROLE-003', 'DATA-005/007, DFD-004/005', 'API-CS-*', 'AC-CS-*'],
        ['TRC-011', 'FR-ADMIN-*', 'ROLE-004/005/006', 'DATA-008, DFD-001/007', 'API-ADMIN-*', 'AC-ADMIN-*, NFR-OBS-*'],
        ['TRC-012', '所有 FR-*', '全部角色', '全部 DATA/DFD', '全部 API/ERR', 'AC-E2E-001/002, AC-NFR-*'],
    ], [950, 1350, 1550, 2000, 1850, 1660], font_size=7.8)

    add_heading(doc, '10.1 变更控制', 2)
    add_bullet(doc, '新增需求必须分配未使用的唯一编号，并补充输入、处理、输出、优先级、接口、验收和追踪关系。')
    add_bullet(doc, '删除或延期需求不得复用原编号；标记为 RETIRED/P1/P2 并记录原因，以保持论文和测试记录可追溯。')
    add_bullet(doc, '涉及订单写操作、个人数据、MCP 写工具或模型安全策略的变更，必须重新执行权限、幂等和故障降级验收。')

    # 11. Constraints and dependencies.
    add_heading(doc, '11. 约束条件与第三方依赖', 1)
    add_heading(doc, '11.1 技术栈约束', 2)
    add_table(doc, ['约束编号', '层次', '冻结选型', '约束理由'], [
        ['CON-TECH-001', '后端', 'Java 21、Spring Boot 3.4.5、Spring AI 1.0.0、Spring MVC/SSE', '版本锁定，兼顾 LTS、AI 编排和模块化单体交付。'],
        ['CON-TECH-002', '前端', 'Vue 3.5、TypeScript 5、Vite 6、Element Plus、Pinia、Axios/fetch', '统一消费者端与后台开发栈；SSE 使用 fetch/EventSource 适配。'],
        ['CON-TECH-003', '事务数据', 'MySQL 8.0.36、MyBatis-Plus、Flyway', 'MySQL 是交易事实源；迁移可重复。'],
        ['CON-TECH-004', '缓存/文件', 'Redis 7.2、MinIO', '缓存与限流可重建；原文件私有存储。'],
        ['CON-TECH-005', '检索', 'Elasticsearch 8.15.3 + IK；dense_vector 1024、HNSW、cosine', '同一引擎完成 BM25、kNN、过滤和 RRF。'],
        ['CON-TECH-006', '文档/RAG', 'Tika 2.9.x、PDFBox 3.x、TokenTextSplitter、PromptTemplate', '保留来源和页码；分块参数可配置并版本化。'],
        ['CON-TECH-007', '模型', 'Ollama bge-m3 + qwen2.5:7b-instruct', '本地可复现；更换 Embedding 必须新建索引并全量重建。'],
        ['CON-TECH-008', '架构', '模块化单体 + Outbox 异步同步；MCP 只读工具层', '控制 3–4 个月周期，不拆微服务，不以 ES 承担交易。'],
    ], [1500, 1450, 3300, 3110], font_size=8.4)

    add_heading(doc, '11.2 部署环境约束', 2)
    add_table(doc, ['约束编号', '要求'], [
        ['CON-ENV-001', '开发/验收使用 Docker Compose；目标操作系统 Ubuntu 22.04+ x86_64/arm64 或兼容 Linux。'],
        ['CON-ENV-002', '建议主机 ≥8 CPU、16GB RAM、50GB 可用磁盘；本地 7B 模型若纯 CPU 运行，响应以实测 p95 为准。'],
        ['CON-ENV-003', '容器包括 app、web、mysql、redis、minio、elasticsearch、ollama、mall-ops-mcp 与物流 Mock。'],
        ['CON-ENV-004', '所有配置外置；数据库密码、JWT 密钥、加密密钥和对象存储凭据不得写入代码库。'],
        ['CON-ENV-005', 'Elasticsearch 开发环境可单节点运行；生产级集群、跨区容灾和自动扩缩容不在本毕设范围。'],
        ['CON-ENV-006', '浏览器支持 Chrome/Edge 最近两个稳定版本；推荐 1280×720 以上用于后台和答辩展示。'],
    ], [1700, 7660], font_size=9.0)

    add_heading(doc, '11.3 第三方依赖与降级', 2)
    add_table(doc, ['依赖编号', '依赖', '用途', '主要风险', '应对 / 降级'], [
        ['DEP-001', 'Elasticsearch + IK', '商品/知识混合检索。', '不可用、mapping 不兼容。', '健康检查；固定镜像；关键词搜索不可用时提示，商城交易保留。'],
        ['DEP-002', 'Ollama ChatModel', '生成回答。', '资源不足、超时。', 'SSE、并发限制、15 秒目标；失败返回检索摘要/明确不可用。'],
        ['DEP-003', 'Ollama bge-m3', '1024 维向量。', '模型变化、维度不一致。', '启动校验；模型变更创建新索引并重建。'],
        ['DEP-004', 'MinIO', '图片和知识原件。', '对象丢失、公开访问。', '私有桶、签名 URL、备份；故障时禁止新上传。'],
        ['DEP-005', 'MySQL', '交易事实和任务。', '单点故障、事务冲突。', '每日备份、事务/幂等；不可用时所有写操作失败关闭。'],
        ['DEP-006', 'Redis', '缓存、限流、令牌。', '缓存丢失。', '业务事实不放 Redis；可重建；必要时保守限流。'],
        ['DEP-007', 'Spring AI/MCP SDK', '模型与工具编排。', '版本 API 变化。', 'BOM 锁定、契约测试、规则式意图路由回退。'],
        ['DEP-008', '物流 Mock 服务', '配送估算与轨迹。', '响应脏数据/超时。', 'Schema 校验、3 秒超时、明确“实时信息不可用”。'],
    ], [1200, 1700, 1900, 2100, 2460], font_size=8.1)

    # 12. Delivery boundary.
    add_heading(doc, '12. 交付边界与完成定义', 1)
    add_table(doc, ['完成编号', '完成条件'], [
        ['DONE-001', 'P0 功能需求、对应 API 和 AC 测试全部通过；P1 未完成项明确标记且不阻塞核心链路。'],
        ['DONE-002', '能够连续演示 AC-E2E-001 与 AC-E2E-002，数据、状态和 traceId 可核对。'],
        ['DONE-003', '性能、安全、故障降级和索引一致性有固定脚本、原始结果和结论。'],
        ['DONE-004', 'Docker Compose、Flyway、初始化数据、OpenAPI、测试报告和部署说明可在新环境复现。'],
        ['DONE-005', '论文中的系统设计、实现、实验和风险分析可以引用本说明书的需求/验收编号。'],
    ], [1600, 7760], font_size=9.0)
    add_callout(doc, '最终完成定义', '本项目的完成不是“聊天窗口能够输出文本”，而是商城交易、混合检索、知识入库、带引用 RAG、实时 MCP、权限、审计、故障降级和可量化验收共同形成闭环。任何动态事实必须来自实时业务数据，任何知识型事实必须可追溯到证据。', fill='EAF2F8', label_color=DARK_BLUE)
    add_small_note(doc, '文档版本：v1.0。后续变更应保留原编号、记录状态与原因，并同步更新接口、验收和追踪矩阵。')

    doc.save(OUT)
    return OUT


if __name__ == '__main__':
    path = build_document()
    print(path)
