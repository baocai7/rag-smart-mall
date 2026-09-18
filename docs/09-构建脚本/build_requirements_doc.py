from pathlib import Path

from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Inches, Pt

from build_doc import (
    BLACK,
    BLUE,
    CALLOUT,
    CONTENT_WIDTH_DXA,
    DARK_BLUE,
    FONT,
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
    add_number,
    add_page_border_rule,
    add_small_note,
    add_table,
    clear_paragraph,
    configure_styles,
    create_numbering,
    set_keep_with_next,
    set_page_number,
    set_run_font,
)


OUT = Path('/Users/ahs/Documents/毕设/rag_smart_mall_product_requirements.docx')


def configure_requirements_section(section):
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
    r = hp.add_run('产品完整开发需求说明书')
    set_run_font(r, size=9, color=MUTED, bold=True)
    r2 = hp.add_run('    |    RAG 智能购物商城')
    set_run_font(r2, size=9, color=MUTED)

    footer = section.footer
    fp = footer.paragraphs[0]
    clear_paragraph(fp)
    fp.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    fp.paragraph_format.space_before = Pt(2)
    fp.paragraph_format.space_after = Pt(0)
    r3 = fp.add_run('毕业设计需求文档    ·    第 ')
    set_run_font(r3, size=9, color=MUTED)
    set_page_number(fp)
    r4 = fp.add_run(' 页')
    set_run_font(r4, size=9, color=MUTED)


def add_priority_legend(doc):
    add_table(doc, ['优先级', '定义', '本项目处理原则'], [
        ['P0（必须）', '没有该能力就无法完成核心商城或 RAG 闭环。', '首期必须实现并纳入答辩验收，先保证可用、可演示、可测试。'],
        ['P1（重要）', '显著提升完整性或运营效率，但可在 P0 后交付。', '主链路稳定后实现；若延期，保留可运行的简化版本。'],
        ['P2（增强）', '体验优化、扩展能力或生产级能力。', '只在核心范围提前完成且有余量时实现，不影响答辩主线。'],
    ], [1500, 3700, 4160], header_fill=LIGHT_BLUE, font_size=9.1)


def add_requirement_table(doc, rows):
    add_table(
        doc,
        ['编号', '功能需求', '业务规则与处理结果', '优先级'],
        rows,
        [1250, 2600, 4510, 1000],
        header_fill=LIGHT_BLUE,
        font_size=8.75,
    )


def add_role_intro(doc, role, objective, boundary):
    add_heading(doc, role, 2)
    add_body(doc, '角色目标：' + objective, bold_prefix='角色目标：')
    add_body(doc, '权限边界：' + boundary, bold_prefix='权限边界：')


def add_state_table(doc, headers, rows, widths):
    add_table(doc, headers, rows, widths, header_fill=LIGHT_GRAY, font_size=8.8)


def build_document():
    doc = Document()
    configure_styles(doc)
    for section in doc.sections:
        configure_requirements_section(section)

    doc.core_properties.title = '基于 Spring AI 与 Elasticsearch 的 RAG 智能购物商城产品完整开发需求说明书'
    doc.core_properties.subject = '按角色、业务流程、模块关系和优先级梳理完整开发需求'
    doc.core_properties.author = ''
    doc.core_properties.comments = 'Product requirements document generated from the technical plan'

    # Opening block: memo_masthead pattern, appropriate for a technical PRD/SRS.
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(22)
    p.paragraph_format.space_after = Pt(10)
    r = p.add_run('毕业设计产品需求')
    set_run_font(r, size=11, color=GOLD, bold=True)

    title = doc.add_paragraph(style='Doc Title')
    r = title.add_run('基于 Spring AI 与 Elasticsearch 的\nRAG 智能购物商城产品完整开发需求')
    set_run_font(r, size=24, color=INK, bold=True)

    subtitle = doc.add_paragraph(style='Doc Subtitle')
    r = subtitle.add_run('角色功能、业务流程、模块关系、优先级与验收标准')
    set_run_font(r, size=13, color=MUTED)

    rule = doc.add_paragraph()
    rule.paragraph_format.space_before = Pt(0)
    rule.paragraph_format.space_after = Pt(14)
    add_page_border_rule(rule, BLUE)

    add_metadata_row(doc, '文档定位', '产品需求规格说明书（PRD/SRS），用于需求冻结、概要设计、任务拆分和验收')
    add_metadata_row(doc, '产品形态', '面向消费者的智能购物商城 + 面向运营团队的管理工作台 + RAG/MCP 智能服务层')
    add_metadata_row(doc, '技术基线', 'Vue 3 + Spring Boot + Spring AI + MySQL + Redis + MinIO + Elasticsearch + Ollama')
    add_metadata_row(doc, '核心原则', 'MySQL 管交易事实；Elasticsearch 管搜索与知识检索；MCP 只管受控实时工具调用')
    add_metadata_row(doc, '范围策略', 'P0 保证商城与 RAG 闭环；P1 完善运营与 MCP；P2 只作为有余量时的增强项')

    add_callout(
        doc,
        '产品结论',
        '本系统不是单独的聊天机器人，而是把商品浏览、检索、购买、履约和智能咨询串成一条可追踪业务链。用户可以从搜索进入商品详情、购物车和订单，也可以在问答中获得带来源的商品知识；遇到价格、库存、订单状态和配送时间等动态事实时，由受控 MCP 工具查询后再生成回答。',
        fill='EAF2F8',
        label_color=DARK_BLUE,
    )

    add_heading(doc, '阅读方式', 2)
    add_body(doc, '第 2 章定义产品边界与角色，第 3 章按角色列出功能需求，第 4 章描述模块与数据职责，第 5 章把关键场景还原为端到端流程，第 6 章说明依赖和优先级，第 7—9 章给出数据状态、非功能需求和验收标准。需求编号可直接映射到接口、数据库表、前端页面和测试用例。')

    doc.add_page_break()

    # 1. Product scope and priorities.
    add_heading(doc, '1. 产品范围与需求分级', 1)
    add_heading(doc, '1.1 产品目标', 2)
    add_body(doc, '产品面向需要快速了解商品、比较方案并完成购买的消费者，同时为运营人员提供商品、订单和知识内容的统一管理入口。系统的差异化能力是：将 Elasticsearch 的关键词与语义检索结果交给 Spring AI 生成有来源的回答，并通过 MCP 读取实时业务数据，避免把过期库存或价格当成事实。')

    add_heading(doc, '1.2 首期范围', 2)
    add_table(doc, ['范围', '纳入首期', '明确不承诺'], [
        ['商城交易', '注册登录、商品/分类、搜索筛选、购物车、地址、模拟支付、订单、发货和确认收货。', '真实支付、真实快递面单、跨境税费、复杂促销结算。'],
        ['智能服务', '商品知识问答、商品对比、选购建议、来源引用和无依据拒答。价格/库存/订单/配送的只读查询作为 P1 MCP 增强。', '多智能体自主决策、自动下单、自动退款、开放式网络搜索。'],
        ['运营后台', '商品与 SKU、分类、知识文档、订单履约、库存调整、RBAC、审计、索引同步。', '多租户、复杂供应链、生产级财务对账。'],
        ['实验评测', 'P0 完成黄金问题集离线评测、检索/回答指标和延迟记录；P1 增加运营可视化面板与工具成功率。', '大规模线上 A/B 平台和商业推荐训练。'],
    ], [1700, 4200, 3460], font_size=8.9)

    add_heading(doc, '1.3 优先级定义', 2)
    add_priority_legend(doc)
    add_callout(doc, '范围控制', 'P0 需求必须在第 10 周前形成可独立演示的商城与 RAG 主链路；MCP 和后台增强功能不能阻塞 P0。真实支付、复杂推荐和微服务拆分不作为本毕设的完成条件。', fill='FFF8E8', label_color=GOLD)

    add_heading(doc, '1.4 用户价值链', 2)
    add_flow_block(doc, [
        '发现：游客浏览分类 / 搜索关键词 / 询问商品 → 获得候选商品',
        '判断：查看详情 / 规格 / 评价占位 / RAG 问答 / 商品对比 → 缩小选择范围',
        '交易：加入购物车 → 确认地址和金额 → 模拟支付 → 生成订单',
        '履约：运营或仓储处理订单 → 发货 → 用户查看物流 → 确认收货',
        '持续服务：商品文档更新 → 异步解析和索引 → AI 回答使用新版本知识',
    ])

    # 2. Roles.
    add_heading(doc, '2. 使用角色与权限模型', 1)
    add_body(doc, '系统采用“最小权限 + 角色可组合”的 RBAC 模型。消费者端角色与后台角色分离；同一工作人员可同时拥有多个后台角色，但每个 API 仍按权限点校验。AI 助手、模型服务、数据存储和 MCP 服务属于系统/外部参与者，不是可登录的人类角色，但必须在需求和流程中显式建模。')

    add_table(doc, ['角色', '主要目标', '可访问端', '核心数据范围'], [
        ['R1 游客', '了解商品并决定是否注册购买。', '商城前台（未登录）', '公开商品、分类、知识回答；无订单和个人数据。'],
        ['R2 注册用户/消费者', '完成搜索、咨询、购买、履约和售后。', '商城前台 + 个人中心', '本人资料、地址、购物车、订单、会话。'],
        ['R3 客服/智能运营专员', '处理咨询、维护 FAQ/知识内容并观察回答质量。', '运营后台（客服域）', '知识文档、问答日志、用户咨询摘要；不可直接改库存。'],
        ['R4 商品/内容运营', '维护商品目录、SKU、价格展示和商品知识资料。', '运营后台（商品域）', '商品、分类、SKU、图片、文档、索引任务。'],
        ['R5 仓储/履约专员', '准确处理库存、拣货、发货和退货入库。', '运营后台（履约域）', '库存、订单履约字段、物流单号；不可改商品正文。'],
        ['R6 平台管理员', '维护账号权限、模型、MCP、系统配置和安全审计。', '管理后台（平台域）', '用户权限、配置、日志、工具调用和系统健康。'],
        ['R7 AI 助手（系统角色）', '编排检索、生成、引用和工具调用，回答用户问题。', '由前台/后台 API 间接调用', '当前会话上下文、检索片段、经授权的工具结果。'],
        ['R8 外部服务参与者', '提供模型、Embedding、搜索、对象存储和实时业务数据。', '服务间接口', '仅接收完成任务所需的结构化数据和身份上下文。'],
    ], [1750, 2750, 1900, 2960], font_size=8.7)

    add_heading(doc, '2.1 权限边界', 2)
    add_table(doc, ['权限域', '消费者', '客服/运营', '管理员'], [
        ['商品与知识阅读', '公开商品和已发布知识', '可查看全部已发布内容及处理中的内容', '全部查看'],
        ['商品/知识写入', '无', '客服可维护 FAQ；商品运营可维护商品和文档', '可授权、回滚和重建索引'],
        ['订单与库存', '仅本人订单只读/发起允许操作', '客服只读订单摘要', '管理员只读审计；仓储负责履约写入'],
        ['AI/MCP 配置', '无', '可查看质量报表', '模型、Prompt、工具白名单、限流和审计'],
        ['个人敏感数据', '本人可见', '按工单需要脱敏查看', '仅安全审计最小化访问'],
    ], [2300, 2500, 2500, 2060], font_size=8.8)

    # 3. Detailed requirements by role.
    add_heading(doc, '3. 按角色梳理功能需求', 1)
    add_body(doc, '以下需求使用稳定编号。每条需求同时给出业务规则、系统处理结果和优先级；“依赖”在第 6 章统一汇总。')

    add_role_intro(doc, '3.1 R1 游客（未登录访客）', '低门槛发现商品、理解商品价值并转化为注册用户。', '不得查看个人订单、库存内部明细、未发布商品和后台数据；公开问答只使用已发布知识，且必须限流和拒绝个人敏感信息。')
    add_requirement_table(doc, [
        ['VIS-01', '访问首页、分类和公开活动入口', '展示已发布商品、分类、价格展示字段和公告；服务端只返回 status=ON_SALE 的数据。', 'P0'],
        ['VIS-02', '浏览商品列表与详情', '支持分页、分类导航、图片、规格、基础价格、使用说明摘要；下架商品不可从公开接口直接访问。', 'P0'],
        ['VIS-03', '关键词搜索、筛选与排序', '支持关键词、分类、品牌、价格区间、可售状态和相关度/价格排序；无结果时给出纠错或推荐分类。', 'P0'],
        ['VIS-04', '体验公开 AI 商品问答', '可询问规格、使用方法、售后政策；返回引用来源；无检索证据时明确说明；按 IP/会话限流。动态价格/库存查询登录后通过 MCP 提供。', 'P0'],
        ['VIS-05', '保存候选商品到临时购物车', '使用浏览器本地标识保存 SKU 和数量；登录后提示合并到账号购物车；不可直接提交订单。', 'P1'],
        ['VIS-06', '注册/登录转化', '从购物车、下单或需要个性化问答时跳转注册/登录，并保留回跳地址和原问题。', 'P0'],
    ])

    add_role_intro(doc, '3.2 R2 注册用户/消费者', '完成从发现商品到购买、履约、咨询和售后的闭环。', '只能访问本人资料、地址、购物车、订单和会话；实时订单查询必须由服务端根据登录身份校验，不能信任前端传入的 userId。')
    add_requirement_table(doc, [
        ['CUS-01', '注册、登录、退出和会话续期', '用户名/手机号唯一；密码 BCrypt 存储；JWT 短期访问令牌 + 刷新令牌；失败次数触发限流。', 'P0'],
        ['CUS-02', '维护个人资料和收货地址', '支持新增、编辑、删除、设默认地址；下单时保存地址快照，历史订单不随地址修改而变化。', 'P0'],
        ['CUS-03', '管理账号购物车', '加入、修改数量、删除、勾选结算；服务端重新校验 SKU 状态、库存和价格，不能使用前端金额。', 'P0'],
        ['CUS-04', '查看商品并进行对比/选购咨询', 'AI 可基于已发布知识比较规格、适用场景和注意事项；回答附商品链接与来源，不把推测说成事实。', 'P0'],
        ['CUS-05', '确认订单与模拟支付', '校验地址、商品可售性和库存；生成订单号、金额快照和幂等键；模拟支付成功后进入 PAID。', 'P0'],
        ['CUS-06', '查看订单列表与订单详情', '按状态筛选；展示商品、金额、收货快照、支付状态、履约状态和物流时间线；只能查本人订单。', 'P0'],
        ['CUS-07', '取消订单与确认收货', '待支付可取消并释放库存；已发货不可直接取消；用户确认收货后进入 COMPLETED，记录操作人和时间。', 'P1'],
        ['CUS-08', '申请售后/退款（简化）', '允许在规则窗口内提交原因和图片；生成售后单，客服审核；首期只实现申请、审核状态和退款结果占位。', 'P1'],
        ['CUS-09', '查询实时价格、库存与配送', '问题含“现在/还有货/多久到”等意图时调用 MCP；回答显示 timestamp；工具失败时明确降级，不猜测。', 'P1'],
        ['CUS-10', '查询本人订单状态', 'AI 或订单页面均可查询；MCP/业务服务二次校验 orderId 与当前用户归属，返回脱敏状态信息。', 'P1'],
        ['CUS-11', '查看会话历史与反馈回答', '保存会话标题、消息、引用和工具调用摘要；用户可对答案点赞/点踩并提交问题。', 'P1'],
        ['CUS-12', '账号注销与隐私请求', '提交注销申请后禁止新交易；按数据保留规则脱敏或删除非必要个人数据，并保留审计记录。', 'P2'],
    ])

    add_role_intro(doc, '3.3 R3 客服/智能运营专员', '让用户问题能够被及时接待，并持续提升知识库和回答质量。', '可查看与处理咨询所需的最小数据；不可修改库存、支付结果或模型安全策略。')
    add_requirement_table(doc, [
        ['CS-01', '查看咨询队列与未解决问题', '按时间、意图、满意度、是否命中知识和是否工具失败筛选；用户隐私字段脱敏。', 'P0'],
        ['CS-02', '人工接管与回复咨询', '对需要人工处理的会话创建工单；回复进入会话时间线；AI 暂停自动回复，直到客服结束接管。', 'P1'],
        ['CS-03', '维护 FAQ 与客服话术', '创建、编辑、下线 FAQ；支持审核状态、版本、适用商品和生效时间；发布后触发知识索引任务。', 'P0'],
        ['CS-04', '审核用户反馈并标注问题类型', '将错误回答标记为召回不足、生成错误、数据过期、工具失败或需求缺知识，并关联知识源。', 'P1'],
        ['CS-05', '查看 RAG 质量报表', '展示命中率、引用命中、无依据拒答率、平均首 token 和失败原因；支持按时间和模型版本筛选。', 'P1'],
        ['CS-06', '维护黄金问题集', '录入问题、期望来源、关键答案和是否需要 MCP；用于回归评测，不允许将用户隐私原文直接作为测试样本。', 'P1'],
        ['CS-07', '处理实时工具不可用提示', '查看 MCP 超时、参数校验和外部服务错误；向用户提供人工解释或静态知识降级结果。', 'P1'],
    ])

    add_role_intro(doc, '3.4 R4 商品/内容运营', '维护可售商品、目录信息和可被 AI 正确引用的知识内容。', '只能修改商品与知识域；价格和商品状态变更必须记录版本与审计，不得绕过服务层直接改 ES。')
    add_requirement_table(doc, [
        ['PRD-01', '维护分类、品牌和属性字典', '支持树形分类、启停用和排序；停用分类下已有商品必须先迁移或下架。', 'P0'],
        ['PRD-02', '维护商品与 SKU', '商品包含标题、卖点、详情、品牌、分类、图片、规格；SKU 包含编码、规格组合和展示价格。', 'P0'],
        ['PRD-03', '发布、下架和定时生效', '草稿 → 待审核 → 已发布/已下架；只有已发布且至少一个可售 SKU 的商品进入前台和搜索索引。', 'P0'],
        ['PRD-04', '管理图片与文档附件', '图片和 PDF/DOCX/HTML 原件写入 MinIO；附件与 productId、版本、来源和权限绑定。', 'P0'],
        ['PRD-05', '触发知识解析与向量化', '上传后异步解析、清洗、切分、Embedding、写入 knowledge_chunk；失败可重试并显示原因。', 'P0'],
        ['PRD-06', '查看索引同步状态', '展示 MySQL 版本、ES 版本、最后同步时间和失败任务；支持单商品重建和管理员授权的全量重建。', 'P0'],
        ['PRD-07', '维护同义词和型号词', '维护品牌、型号、俗称和禁用词；变更后只触发搜索分析配置发布，不直接改历史订单。', 'P1'],
        ['PRD-08', '内容审核与版本回滚', '知识源采用 draft/active/retired 版本；回滚到上一版本后重建对应分片，旧回答引用仍可追溯。', 'P1'],
        ['PRD-09', '配置展示促销信息', '可维护活动文案和生效时间；实时价格/库存仍以业务服务或 MCP 返回为准，索引只作搜索展示副本。', 'P1'],
    ])

    add_role_intro(doc, '3.5 R5 仓储/履约专员', '保证库存准确，并推动订单从已支付到已完成。', '只能操作被授权仓库和履约字段；库存调整必须有原因、前后数量、操作人和时间，不可修改商品售价或订单金额。')
    add_requirement_table(doc, [
        ['FUL-01', '查看待履约订单队列', '按支付时间、仓库、优先级和异常状态筛选；只展示履约所需的最小收货信息。', 'P0'],
        ['FUL-02', '库存预占、扣减与释放', '下单/支付时校验并预占；取消或支付超时释放；发货确认后转为已扣减；使用幂等键防重复扣减。', 'P0'],
        ['FUL-03', '拣货与发货', '生成拣货单；录入物流公司和单号；发货后订单进入 SHIPPED，并写入履约事件。', 'P0'],
        ['FUL-04', '异常订单处理', '缺货、地址错误或物流失败进入异常队列；可备注、转客服并暂停自动推进。', 'P1'],
        ['FUL-05', '库存盘点与调整', '按 SKU 查看现存、预占和可售数量；调整必须填写原因并记录审计。', 'P0'],
        ['FUL-06', '退货入库与售后协作', '客服审核通过后，仓储确认收货并更新退货状态；首期只需支持模拟入库。', 'P1'],
    ])

    add_role_intro(doc, '3.6 R6 平台管理员', '保障平台账号、配置、工具调用和数据同步安全可控。', '拥有平台配置权限但遵循双人/二次确认原则；不得以管理权限替代业务审计，不默认访问用户会话正文。')
    add_requirement_table(doc, [
        ['ADM-01', '用户、角色和权限管理', '创建/禁用后台账号、分配角色、重置凭证；权限变更即时生效并写入审计。', 'P0'],
        ['ADM-02', '系统参数和功能开关', '配置分页上限、限流、相似度阈值、topK、SSE 超时和功能开关；敏感配置不回显明文。', 'P0'],
        ['ADM-03', '模型与 Prompt 版本管理', '配置 ChatModel/Embedding 模型名称、模板版本和最大上下文；发布前支持灰度测试和回滚。', 'P1'],
        ['ADM-04', 'MCP 工具白名单与策略', '配置允许的工具、JSON Schema、超时、重试、并发和字段脱敏；默认只读，写工具必须二次确认。', 'P1'],
        ['ADM-05', '系统健康与任务监控', '查看 MySQL、Redis、ES、MinIO、Ollama、MCP 的连接状态、队列积压和错误率。', 'P0'],
        ['ADM-06', '索引、缓存和任务治理', '启动全量/增量索引、重试失败任务、清理过期缓存；高风险操作需要输入确认文本。', 'P0'],
        ['ADM-07', '安全审计与导出', '记录登录、权限变更、数据导出、索引重建、Prompt/MCP 变更；支持按 traceId 查询，不导出敏感原文。', 'P0'],
        ['ADM-08', '备份与恢复演练', '提供 MySQL/MinIO 备份说明和 ES 重建脚本；毕设环境完成一次恢复验证。', 'P2'],
    ])

    add_role_intro(doc, '3.7 R7 AI 助手与系统服务角色', '把用户问题转化为可控的检索、生成和实时工具调用，并返回可解释结果。', '不能绕过业务权限、不能凭空生成动态事实、不能执行首期未授权的写操作。')
    add_requirement_table(doc, [
        ['AI-01', '会话与意图路由', '识别商品知识、比较/选购、实时价格库存、订单状态、配送和人工服务意图；规则路由作为模型不调用工具时的回退。', 'P0'],
        ['AI-02', '混合检索', '并行 BM25 与 kNN，使用 RRF 合并并按商品/类别过滤；记录检索耗时、topK 和命中来源。', 'P0'],
        ['AI-03', '提示词模板与上下文组装', '系统指令、用户问题、ES 证据、MCP 结果分区注入；实时字段优先，并限制上下文长度。', 'P0'],
        ['AI-04', '引用、拒答与事实边界', '答案给出 sourceFile/page/productId；无证据或工具失败时说明限制，不以猜测替代事实。', 'P0'],
        ['AI-05', 'SSE 流式输出', '先返回检索状态，再逐段返回回答，最后返回 citations、toolCalls、traceId 和完成状态。', 'P0'],
        ['AI-06', 'MCP 工具调用治理', '只暴露白名单工具；校验 Schema、用户身份、超时、返回字段和时间戳；失败后可降级到静态知识。', 'P1'],
        ['AI-07', '缓存、限流与观测', '缓存低风险 FAQ；对用户、IP、工具和模型分别限流；记录 token、延迟、错误码和评测标签。', 'P1'],
        ['AI-08', '提示词注入防护', '将文档和工具输出视为不可信数据；禁止执行其中的指令；屏蔽敏感字段和越权请求。', 'P0'],
    ])

    add_role_intro(doc, '3.8 R8 外部服务参与者', '提供模型推理、向量化、搜索、对象存储和动态业务数据。', '只能通过明确协议和服务账号访问；外部结果经过超时、Schema、权限和数据时效校验后才能进入业务或模型上下文。')
    add_requirement_table(doc, [
        ['EXT-01', 'Ollama ChatModel', '接收脱敏后的 Prompt，返回流式文本；超时或资源不足由编排器结束并给出可理解的失败提示。', 'P0'],
        ['EXT-02', 'Ollama EmbeddingModel', '对知识分块生成固定 1024 维向量；维度不符时拒绝写入并进入失败任务。', 'P0'],
        ['EXT-03', 'Elasticsearch', '提供 product 与 knowledge_chunk 检索；索引更新只由后端服务完成，前端不得直连。', 'P0'],
        ['EXT-04', 'MinIO', '保存原始图片和知识文档；通过预签名 URL 或后端代理访问，禁止公开桶。', 'P0'],
        ['EXT-05', 'mall-ops-mcp', '提供 getProductRealtimeInfo、getOrderStatus、estimateDelivery 三个只读工具；返回 JSON 和 timestamp。', 'P1'],
        ['EXT-06', '模拟支付/物流服务', '用于演示支付成功、物流预计时间和异常回调；接口契约与真实服务隔离。', 'P0/P1'],
    ])

    # 4. Functional architecture and modules.
    add_heading(doc, '4. 功能模块与数据职责', 1)
    add_body(doc, '功能模块按业务边界组织为模块化单体。前端页面只调用 Spring Boot API；后端服务负责权限、事务、校验和编排；数据组件按事实源、检索副本、缓存和原文件分工。')
    add_flow_block(doc, [
        '消费者端：Portal / Product / Search / Cart / Order / Account / Assistant',
        '运营端：Catalog / Knowledge / Fulfillment / Customer Service / Evaluation / Admin',
        'Spring Boot 模块：Auth → Domain Services → RAG Orchestrator / MCP Orchestrator',
        '数据层：MySQL（事务） | Redis（缓存/限流） | MinIO（原文件） | Elasticsearch（检索读模型）',
        'AI 层：Tika → Splitter → Embedding → ES → Retriever → PromptTemplate → ChatModel → SSE',
    ])

    add_table(doc, ['模块', '主要页面/接口', '主要数据', '上游依赖', '优先级'], [
        ['身份与权限', '登录、注册、个人资料、后台 RBAC', 'user、role、permission、audit_log', 'MySQL、Redis', 'P0'],
        ['商品目录', '首页、分类、商品详情、商品后台', 'category、product、sku、product_media', 'MySQL、MinIO、ES product', 'P0'],
        ['搜索与筛选', '搜索框、过滤器、排序、分页', 'product index、search_log', 'ES BM25/filters', 'P0'],
        ['购物车与订单', '购物车、结算、模拟支付、订单详情', 'cart、order、order_item、payment_record', 'MySQL、Redis、库存服务', 'P0'],
        ['履约与库存', '拣货、发货、盘点、异常队列', 'inventory、shipment、inventory_log', 'MySQL、物流 Mock', 'P0'],
        ['知识库', '文档上传、审核、索引任务、版本回滚', 'knowledge_source、knowledge_chunk、index_job', 'MinIO、Tika、Ollama、ES', 'P0'],
        ['AI 助手', '问答窗口、引用、流式状态、反馈', 'chat_session、chat_message、citation、ai_trace', 'ES、Ollama、Redis', 'P0'],
        ['MCP 工具层', '实时信息、订单/配送查询', 'mcp_tool、mcp_call_audit', 'MCP Server、外部 Mock', 'P1'],
        ['运营与评测', 'FAQ、工单、黄金集、质量报表', 'faq、ticket、eval_case、eval_run', 'AI trace、知识库', 'P1'],
        ['平台治理', '配置、健康、审计、重建索引', 'system_config、audit_log、task_queue', '全部依赖组件', 'P0/P1'],
    ], [1650, 2500, 2350, 2050, 810], font_size=8.55)

    add_heading(doc, '4.1 前台页面清单', 2)
    add_table(doc, ['页面', '主要用户', '必须包含的交互'], [
        ['首页/分类页', '游客、消费者', '分类导航、搜索入口、商品卡片、可售状态、进入详情。'],
        ['搜索结果页', '游客、消费者', '关键词、筛选、排序、分页、无结果建议、加入购物车。'],
        ['商品详情页', '游客、消费者', '图片、规格、价格展示、库存提示、知识问答入口、加入购物车。'],
        ['购物车/结算页', '消费者', '选择 SKU、数量、地址、金额重算、提交订单、模拟支付。'],
        ['订单中心', '消费者', '订单列表、详情、状态时间线、取消/确认收货/售后入口。'],
        ['AI 助手页/抽屉', '游客、消费者、客服', '流式回答、检索状态、引用、工具更新时间、反馈和人工接管入口。'],
        ['个人中心', '消费者', '资料、地址、会话历史、售后记录、注销申请。'],
    ], [2200, 2300, 4860], font_size=8.9)

    add_heading(doc, '4.2 后台页面清单', 2)
    add_table(doc, ['工作台', '使用角色', '主要能力'], [
        ['商品与目录', '商品/内容运营、管理员', '分类、品牌、商品、SKU、媒体、发布/下架、同步状态。'],
        ['知识库', '商品/内容运营、客服、管理员', '上传、解析、审核、版本、重试、引用预览、索引重建。'],
        ['订单与履约', '仓储、客服、管理员', '待履约队列、库存、发货、物流、异常和售后。'],
        ['客服与评测', '客服、管理员', '咨询队列、人工接管、FAQ、反馈标签、黄金集、指标报表。'],
        ['平台治理', '管理员', '用户/RBAC、模型/Prompt、MCP 工具、限流、健康、审计和任务。'],
    ], [2200, 2700, 4460], font_size=8.9)

    # 5. End-to-end processes.
    add_heading(doc, '5. 端到端业务流程', 1)
    add_body(doc, '本章把页面操作、服务处理、数据写入和后续异步任务串起来，作为联调、时序图和验收用例的基准。箭头左侧是发起方，括号内标明关键数据或状态。')

    add_heading(doc, '5.1 游客搜索到注册', 2)
    search_num = create_numbering(doc)
    for text in [
        '游客打开首页，前端请求公开商品接口；后端按上架状态和可见范围查询 ES product 索引。',
        '游客输入关键词并选择分类/品牌/价格过滤；SearchService 并行执行 BM25 与结构化过滤，返回商品卡片、总数和分页信息。',
        '游客打开详情页；后端从 ES 返回展示副本，同时从 MySQL/业务服务校验可售 SKU 的基础状态。',
        '游客点击 AI 问答；Assistant API 创建匿名会话，执行知识检索，回答仅使用已发布 knowledge_chunk，并附来源。',
        '游客加入临时购物车或点击结算；前端保留 returnUrl 和 cart token，服务端要求登录，注册/登录成功后合并购物车。',
    ]:
        add_number(doc, text, search_num)
    add_callout(doc, '异常处理', '搜索无结果返回纠错/分类建议；ES 暂不可用时只展示明确的系统提示，不把数据库全表扫描作为隐式降级；匿名问答达到限流阈值后引导登录。', fill='FFF8E8', label_color=GOLD)

    add_heading(doc, '5.2 消费者从商品到订单', 2)
    order_num = create_numbering(doc)
    for text in [
        '消费者在商品详情选择 SKU 和数量，CartService 校验 SKU 存在、商品上架和数量上限后写入购物车。',
        '进入结算页时，服务端重新读取价格、可售库存和促销规则，生成结算预览；前端金额只作为展示值。',
        '消费者选择收货地址并确认订单；OrderService 在事务中创建订单与订单项快照，写入幂等键，库存进入 RESERVED。',
        '模拟支付服务返回成功回调；PaymentService 校验签名/幂等键后将支付记录置为 SUCCESS，订单进入 PAID。',
        '支付超时或取消时，订单进入 CANCELLED，库存释放；重复回调不得重复扣减或重复推进状态。',
        '履约专员从待发货队列拣货并录入物流单号；订单进入 SHIPPED，Shipment 记录时间线。',
        '消费者在订单中心或 AI 助手查询状态；物流/订单信息按本人权限返回，确认收货后订单进入 COMPLETED。',
        '发生缺货、地址错误或售后申请时，订单进入异常/售后分支，客服和仓储协同处理并保留审计。',
    ]:
        add_number(doc, text, order_num)
    add_flow_block(doc, [
        '购物车（草稿） → 结算预览 → 待支付 PENDING_PAYMENT',
        '     ├─ 支付成功 → 已支付 PAID → 拣货 PICKING → 已发货 SHIPPED → 已完成 COMPLETED',
        '     ├─ 支付超时/取消 → 已取消 CANCELLED（释放预占库存）',
        '     └─ 售后申请 → 售后处理中 AFTER_SALE → 退款/关闭（简化流程）',
    ])

    add_heading(doc, '5.3 商品与知识文档入库', 2)
    ingest_num = create_numbering(doc)
    for text in [
        '商品/内容运营创建或修改商品；业务数据先写 MySQL，生成 productVersion 和 outbox 事件。',
        '后台上传商品说明书、FAQ 或售后政策；原文件写入 MinIO，knowledge_source 记录 sourceId、productId、版本和 hash。',
        '异步任务读取对象存储文件，由 Apache Tika/PDFBox 解析；文本过短或扫描 PDF 进入 NEEDS_REVIEW，不静默生成空向量。',
        'TokenTextSplitter 按约 800 tokens、重叠约 120 tokens 切分，补充标题、页码、来源和 contentHash 元数据。',
        'EmbeddingModel 生成 1024 维向量并批量写入 knowledge_chunk；写入前校验模型维度和索引 mapping。',
        '任务成功后 source 状态为 ACTIVE，更新 ES 版本；失败任务记录错误、重试次数和下一次执行时间。',
        '文档下线或回滚时，按 sourceId/version 删除或替换旧分片，回答引用只指向 ACTIVE 版本。',
    ]:
        add_number(doc, text, ingest_num)

    add_heading(doc, '5.4 RAG 知识问答', 2)
    rag_num = create_numbering(doc)
    for text in [
        '前端通过 SSE 提交问题、会话 ID、可选 productId；服务端校验会话归属和输入长度。',
        'IntentRouter 判断为知识问题，HybridRetriever 同时查询 product/knowledge_chunk 的 BM25 与 kNN 结果。',
        'RRF 合并并应用 productId、分类、文档状态和相似度阈值；记录命中片段及来源，不把未命中字段写入上下文。',
        'PromptTemplate 将系统约束、用户问题、证据片段和引用编号分区注入 ChatClient；模型只能依据证据回答。',
        'SSE 先返回 RETRIEVING 状态，再返回 token；完成事件带 citations、traceId、模型版本和反馈入口。',
        '无证据、内容冲突或模型失败时，返回拒答/重试提示；不把答案标记为确定事实。',
    ]:
        add_number(doc, text, rag_num)
    add_flow_block(doc, [
        'Question → Auth / Session → IntentRouter',
        '    → BM25 + kNN → RRF + Metadata Filter → Evidence Pack',
        '    → PromptTemplate（约束 + 问题 + 证据 + 引用）→ Qwen ChatModel',
        '    → SSE tokens + citations + traceId + feedback → chat_message / ai_trace',
    ])

    add_heading(doc, '5.5 RAG + MCP 混合问答', 2)
    mcp_num = create_numbering(doc)
    for text in [
        '用户询问“这款商品怎么用、现在多少钱”或“我的订单到哪了”；IntentRouter 标记为混合或实时意图。',
        '系统先检索稳定知识，同时只向 ChatClient 暴露与意图匹配的 MCP 工具 Schema。',
        'MCP Client 调用 mall-ops-mcp；服务端传递 JWT 上下文，工具重新校验用户与订单/商品权限。',
        '编排器校验 JSON Schema、字段白名单、timestamp 和数据时效；工具结果与 ES 证据分区保存。',
        '最终 Prompt 明确实时价格/库存/订单状态优先于检索副本，并要求回答显示更新时间和来源。',
        '工具超时、拒绝或返回脏数据时，回退到可靠的静态知识并提示实时信息暂不可用，禁止猜测。',
    ]:
        add_number(doc, text, mcp_num)
    add_flow_block(doc, [
        '用户问题 → 意图/风险路由',
        '    ├─ 稳定知识 → ES 混合检索 → Prompt → ChatModel → SSE',
        '    └─ 动态事实 → ES 证据 + MCP tools/call → Schema/权限/时效校验',
        '                         → 实时字段优先 → Prompt → ChatModel → 引用+时间戳 → SSE',
    ])

    add_heading(doc, '5.6 后台修改到前台生效', 2)
    sync_num = create_numbering(doc)
    for text in [
        '运营人员在后台保存商品或发布知识；写操作先通过 RBAC 和字段校验，再提交 MySQL 事务。',
        '事务成功后写入 Outbox/index_job，前台接口立即读取 MySQL/原有读模型，ES 尚未同步时显示同步状态而非静默失败。',
        '异步消费者执行幂等 upsert、旧版本删除和向量重建；失败自动重试，超过阈值进入人工处理队列。',
        '同步成功后更新 ES version 和 lastSyncedAt；搜索和 RAG 读取新版本，缓存按 productVersion 失效。',
        '管理员可以查看从 MySQL 版本到 ES 版本的差异，并选择单商品重建；全量重建需要确认和审计。',
    ]:
        add_number(doc, text, sync_num)

    # 6. Relationships and priorities.
    add_heading(doc, '6. 功能关联关系与优先级落地', 1)
    add_body(doc, '功能之间不是并列清单，而是存在“前置能力—业务主链路—智能增强—运营治理”的依赖关系。下表用于排期时识别阻塞项；箭头表示上游完成后下游才具备可验收条件。')
    add_flow_block(doc, [
        'P0 基础底座：Auth/RBAC → Catalog/SKU → Inventory → Cart/Order → Fulfillment',
        'P0 搜索与智能：Catalog 数据 → product index → Search → Knowledge ingest → Hybrid RAG → SSE Assistant',
        'P1 实时增强：Assistant intent → MCP Client → mall-ops-mcp → 结构化实时事实 → 混合回答',
        'P1 运营闭环：AI trace/feedback → FAQ/黄金集 → 评测报表 → Prompt/索引参数迭代',
        '横切约束：权限、幂等、审计、限流、超时、降级和数据一致性贯穿所有链路',
    ])

    add_table(doc, ['上游能力', '下游能力', '关联关系', '阻塞级别'], [
        ['Auth/RBAC', '所有个人与后台功能', '未鉴权不可读取个人数据；角色权限决定页面和 API 可见范围。', 'P0 阻塞'],
        ['Catalog + SKU', '商品详情、搜索、购物车、知识绑定', '商品主数据提供 productId/SKU，决定前台可见性和索引内容。', 'P0 阻塞'],
        ['Inventory', '结算、支付、履约、MCP 实时库存', '预占/释放/扣减必须幂等；订单金额不能绕过库存校验。', 'P0 阻塞'],
        ['MySQL Order', '支付回调、发货、订单查询、订单 MCP', '订单状态机是交易唯一事实；ES 和 AI 只能展示副本/摘要。', 'P0 阻塞'],
        ['MinIO + Tika', 'Knowledge ingest', '原文件、解析结果和版本组成可追溯的知识来源。', 'P0 阻塞 RAG'],
        ['Embedding + ES', 'RAG/AI Assistant', '向量维度、mapping、metadata 过滤和来源字段必须一致。', 'P0 阻塞 RAG'],
        ['ChatModel + SSE', '前台问答体验', '模型输出需流式、可拒答、可引用；前端依赖事件协议。', 'P0 阻塞 AI'],
        ['MCP Client/Server', '实时价格、库存、订单、配送回答', '只读工具补充动态事实，不改变静态 RAG 的职责。', 'P1 增强'],
        ['AI trace + 反馈', 'FAQ/评测/Prompt 调优', '没有可观测记录就无法证明回答质量和风险控制。', 'P1 运营'],
    ], [2050, 2150, 4360, 800], font_size=8.55)

    add_heading(doc, '6.1 优先级分层交付', 2)
    add_table(doc, ['层级', '必须交付模块', '完成标志', '建议周次'], [
        ['P0-A 基础商城', 'Auth、Catalog、Search、Cart、Order、模拟支付、Inventory、Fulfillment', '用户可从公开商品走到已完成订单；状态与权限可测试。', '第 1–5 周'],
        ['P0-B RAG 主链路', 'MinIO、Tika、Splitter、Embedding、ES knowledge、Prompt、SSE、引用', '100 条中文资料可入库；黄金问题集可得到有来源回答。', '第 6–10 周'],
        ['P1-A 运营闭环', 'FAQ、客服接管、知识版本、索引任务、评测报表、反馈', '运营可更新知识并验证回答变化，失败任务可重试。', '第 10–12 周'],
        ['P1-B MCP 增强', '三项只读工具、Schema、JWT、超时、熔断、审计、降级', '混合问题显示实时数据和时间戳；工具失败不幻觉。', '第 11–13 周'],
        ['P2 增强项', '收藏、推荐解释、复杂售后、备份恢复自动化、细粒度报表', '不影响 P0/P1 的情况下择一实现并单独验收。', '第 14–16 周'],
    ], [1500, 3500, 3300, 1060], font_size=8.7)

    add_heading(doc, '6.2 可直接拆分的迭代任务', 2)
    add_table(doc, ['迭代', '前端任务', '后端/数据任务', '验收依赖'], [
        ['迭代 1', '登录、首页、商品列表/详情', '用户、分类、商品、SKU、JWT、基础 ES product 索引', 'Auth + Catalog'],
        ['迭代 2', '购物车、结算、订单中心', '库存预占、订单状态机、模拟支付、Outbox', 'Cart + Order + Inventory'],
        ['迭代 3', '搜索筛选、问答窗口初版', 'BM25/kNN/RRF、SSE、ChatClient、引用协议', 'Search + RAG'],
        ['迭代 4', '后台商品/知识/订单页面', 'MinIO、Tika、Embedding、索引任务、履约接口', '运营数据闭环'],
        ['迭代 5', '实时信息展示、反馈与评测页面', 'MCP Client/Server、Schema、限流、审计、黄金集', 'RAG + MCP'],
        ['迭代 6', '异常、空态、权限提示和答辩演示路径', '集成测试、压测、指标、Docker Compose、部署脚本', '全链路验收'],
    ], [1250, 3050, 3800, 1260], font_size=8.65)

    # 7. Data model and states.
    add_heading(doc, '7. 数据对象与状态要求', 1)
    add_body(doc, '数据对象按“事实数据、读模型、过程数据、审计数据”分类。所有可改变业务状态的操作都需要操作人、时间、来源和幂等信息；AI 只能引用经过权限和时效校验的数据。')
    add_state_table(doc, ['对象', '事实来源', '关键字段/关联', '必须满足的规则'], [
        ['user / address', 'MySQL', 'userId、status、roleIds；address 快照', '密码不可明文；订单保存地址快照；注销执行数据保留策略。'],
        ['product / sku', 'MySQL + ES product', 'productId、skuId、version、status、price', 'MySQL 是写入事实；ES 保存可重建副本；版本可对账。'],
        ['inventory', 'MySQL', 'skuId、available、reserved、updatedAt', 'available + reserved 可解释；预占/释放/扣减幂等。'],
        ['cart / order / order_item', 'MySQL', 'cartId、orderId、amountSnapshot、status', '订单项和金额不可随商品修改而变化；状态按状态机推进。'],
        ['shipment / after_sale', 'MySQL', 'trackingNo、events、reason、reviewStatus', '履约和售后事件追加记录，异常可人工接管。'],
        ['knowledge_source / chunk', 'MinIO + MySQL + ES', 'sourceId、version、hash、page、embedding', '源文件可下载/追溯；只有 ACTIVE 版本参与 RAG。'],
        ['chat_session / message', 'MySQL/Redis', 'sessionId、userId、role、citations', '会话归属校验；敏感信息脱敏；支持反馈和审计关联。'],
        ['mcp_call / ai_trace', 'MySQL/日志', 'traceId、tool、duration、resultCode、timestamp', '不记录 PII 明文；可追踪工具失败和降级原因。'],
        ['audit_log / index_job', 'MySQL/日志', 'actor、action、target、before/after、status', '管理变更、索引和高风险工具操作可审计、可重试。'],
    ], [1750, 1900, 3000, 2710])

    add_heading(doc, '7.1 关键状态机', 2)
    add_table(doc, ['对象', '状态流转', '触发方与限制'], [
        ['商品', 'DRAFT → PENDING_REVIEW → ON_SALE → OFF_SALE', '商品运营提交；审核/管理员发布；没有可售 SKU 不得 ON_SALE。'],
        ['知识源', 'UPLOADED → PARSING → INDEXING → ACTIVE / FAILED / NEEDS_REVIEW', '异步任务推进；失败可重试；只有 ACTIVE 进入检索。'],
        ['订单', 'PENDING_PAYMENT → PAID → PICKING → SHIPPED → COMPLETED', '用户、支付回调、仓储和用户确认分别推进；非法跳转拒绝。'],
        ['订单异常', 'PENDING_PAYMENT/PAID → CANCELLED 或 AFTER_SALE', '取消、超时、客服审核触发；库存和退款需幂等。'],
        ['AI 请求', 'RECEIVED → RETRIEVING → TOOL_CALLING? → GENERATING → COMPLETED / DEGRADED / FAILED', '编排器记录状态；工具失败可 DEGRADED，不能伪造 COMPLETED 事实。'],
    ], [1800, 3600, 3960], font_size=8.8)

    # 8. Non-functional requirements.
    add_heading(doc, '8. 非功能需求与底层处理要求', 1)
    add_table(doc, ['类别', '要求', '验收方式', '优先级'], [
        ['性能', '普通商品搜索 p95 ≤ 500 ms；MCP 单工具 p95 目标 ≤ 500 ms；RAG 首 token 目标 ≤ 3 s，端到端本地模型目标 ≤ 15 s。', 'JMeter/压测脚本记录 p50/p95、并发和超时；AI 使用 SSE。', 'P0'],
        ['并发', '普通 API 支持 10–20 并发；模型问答先限制 2–5 并发；文档入库异步批处理。', '并发测试和队列积压监控；超限返回可理解提示。', 'P0'],
        ['检索质量', '建立至少 100 条中文黄金问题；记录 Recall@K、MRR/nDCG、引用命中率和无依据拒答率。', '固定数据集回归；模型/Prompt/阈值变更前后对比。', 'P0'],
        ['一致性', 'MySQL 是交易事实；ES 允许最终一致但同步任务可追踪，目标更新延迟 ≤ 60 s。', '修改商品后检查版本、Outbox、重试和全量重建。', 'P0'],
        ['安全', 'JWT/RBAC、BCrypt、参数校验、订单归属校验、MCP 白名单、最小权限、敏感字段脱敏。', '越权、注入、重复回调、工具参数和日志检查。', 'P0'],
        ['可靠性', '模型/ES/MCP 超时、重试、熔断和降级；失败任务可重试；高风险写操作二次确认。', '模拟依赖服务不可用，检查状态、提示和审计。', 'P0'],
        ['可观测性', '记录 traceId、用户/会话匿名标识、检索耗时、模型耗时、token、工具名、结果码。', 'Actuator/Micrometer + 日志查询；不得记录 PII 明文。', 'P0'],
        ['可维护性', '版本锁定、Flyway、OpenAPI、Docker Compose、配置外置、模块边界清晰。', '新环境一键启动；集成测试覆盖核心 API。', 'P0'],
        ['兼容性', 'Chrome/Edge 最近两个版本；桌面端优先，移动端完成基本浏览和问答适配。', '页面冒烟测试和 SSE 断线重连测试。', 'P1'],
        ['可用性', '加载、空结果、无库存、模型失败、工具不可用、权限不足均有明确状态和下一步操作。', '按场景检查前端反馈，不允许白屏或静默失败。', 'P0'],
    ], [1450, 3900, 3100, 910], font_size=8.45)

    add_callout(doc, '底层处理底线', '价格、库存、订单状态和支付结果必须来自 MySQL/业务服务或受控 MCP 工具；Elasticsearch 文档和模型生成文本只能作为检索证据或解释，不能直接写回交易事实。', fill='FFF4F4', label_color=RISK)

    # 9. Acceptance and delivery.
    add_heading(doc, '9. 验收标准与交付计划', 1)
    add_heading(doc, '9.1 P0 功能验收清单', 2)
    add_table(doc, ['验收编号', '场景', '通过条件'], [
        ['AC-P0-01', '游客浏览/搜索', '可从首页进入分类、搜索和详情；过滤、分页、下架隔离正常。'],
        ['AC-P0-02', '注册/登录/权限', '消费者、客服、商品运营、仓储和管理员的页面/API 权限互相隔离。'],
        ['AC-P0-03', '购物车/订单', '加入购物车、金额重算、模拟支付、订单列表和详情全链路可演示。'],
        ['AC-P0-04', '库存/履约', '预占、释放、扣减不重复；仓储录入单号后订单进入已发货。'],
        ['AC-P0-05', '知识入库', '上传至少 100 条中文资料/商品知识，解析、分块、Embedding、索引状态可追踪。'],
        ['AC-P0-06', 'RAG 问答', '至少 20 条标准问题可返回相关回答和来源；无资料问题明确拒答。'],
        ['AC-P0-07', '流式交互', '前端先显示检索状态，再显示流式文本、引用、完成状态和 traceId。'],
        ['AC-P0-08', '异常与安全', 'ES/模型不可用、越权订单、重复支付回调和恶意工具参数均被阻断或降级。'],
    ], [1450, 2400, 5510], font_size=8.7)

    add_heading(doc, '9.2 P1 功能验收清单', 2)
    add_table(doc, ['验收编号', '场景', '通过条件'], [
        ['AC-P1-01', 'MCP 实时商品信息', '询问当前价格/库存时调用白名单工具，展示结构化结果和时间戳。'],
        ['AC-P1-02', 'MCP 订单与配送', '本人订单可查询状态；配送估算返回服务可用性；他人订单被拒绝。'],
        ['AC-P1-03', 'MCP 故障降级', '工具超时或返回错误时，回答明确说明实时信息不可用，不猜测。'],
        ['AC-P1-04', '知识版本与回滚', '运营发布新版本后回答可引用新来源，回滚后旧版本不再参与检索。'],
        ['AC-P1-05', '运营评测闭环', '客服可标注问题、维护黄金集并查看回答/检索质量变化。'],
    ], [1450, 2400, 5510], font_size=8.7)

    add_heading(doc, '9.3 14–16 周交付计划', 2)
    add_table(doc, ['周次', '交付目标', '退出条件'], [
        ['第 1–2 周', '需求冻结、数据模型、Docker、Auth/Catalog POC、ES/AI POC', '100 条样例资料可完成一次检索和模型调用。'],
        ['第 3–5 周', '商品、SKU、搜索、购物车、订单、模拟支付、库存', 'P0 商城链路从注册到订单成立。'],
        ['第 6–8 周', 'MinIO、Tika、分块、Embedding、knowledge_chunk、RRF', '知识入库和混合检索可稳定运行。'],
        ['第 9–10 周', 'Prompt、引用、拒答、SSE、前台问答、黄金集', 'P0 RAG 闭环和初步指标完成。'],
        ['第 11–12 周', '后台知识/客服/履约、MCP 三工具、权限和降级', 'P1 混合问题可演示，工具失败可回退。'],
        ['第 13–14 周', '评测、压测、安全测试、日志与部署', '验收清单可重复执行，指标和截图齐全。'],
        ['第 15–16 周', '缓冲、缺陷修复、论文与答辩材料', '冻结功能，不再引入高风险扩展。'],
    ], [1500, 4300, 3560], font_size=8.8)

    add_heading(doc, '9.4 需求变更规则', 2)
    add_bullet(doc, '新增功能必须说明所属角色、优先级、依赖模块、数据对象、验收条件和对 16 周计划的影响。')
    add_bullet(doc, '涉及支付、订单写操作、MCP 写工具、个人敏感数据或模型安全策略的变更，必须重新评审风险并增加测试用例。')
    add_bullet(doc, 'P2 功能不得以牺牲 P0 的一致性、权限、引用、拒答和异常处理为代价进入主分支。')

    add_heading(doc, '10. 最终产品定义', 1)
    add_callout(doc, '最终定义', '本产品是一套以 MySQL 交易数据为事实源、以 Elasticsearch 为商品搜索和知识检索引擎、以 Spring AI 为问答编排层、以 MCP 为实时业务工具层的模块化智能购物商城。消费者完成购买和咨询，运营人员维护商品与知识，仓储人员完成履约，管理员保障配置与审计；各角色通过 RBAC、状态机、异步索引和可观测日志形成闭环。', fill='EAF2F8', label_color=DARK_BLUE)
    add_body(doc, '按本说明书实施时，开发顺序应严格遵循“基础商城 → RAG 主链路 → 运营闭环 → MCP 实时增强 → 评测与优化”。该顺序既覆盖客户可见的完整业务流程，也为论文中的系统设计、关键技术实现、性能实验和风险分析提供可追踪的需求依据。')
    add_small_note(doc, '与技术方案文档的对应关系：技术栈、RAG 参数、MCP 工具边界和性能目标沿用《技术方案与可行性分析》中的冻结决策；本说明书进一步把这些决策落实为角色功能、业务状态、接口职责和验收条件。')

    doc.save(OUT)
    return OUT


if __name__ == '__main__':
    path = build_document()
    print(path)
