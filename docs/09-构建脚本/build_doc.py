from docx import Document
from docx.enum.section import WD_SECTION
from docx.enum.table import WD_CELL_VERTICAL_ALIGNMENT, WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_BREAK, WD_LINE_SPACING
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Inches, Pt, RGBColor
from docx.enum.style import WD_STYLE_TYPE

from pathlib import Path


OUT = Path('/Users/ahs/Documents/毕设/rag_smart_mall_technical_plan.docx')

# standard_business_brief preset, with a named technical-report title override.
# Broad Unicode font available on macOS and suitable for Chinese LibreOffice QA.
FONT = 'Arial Unicode MS'
MONO = 'DejaVu Sans Mono'
INK = '17324D'
BLUE = '2E74B5'
DARK_BLUE = '1F4D78'
MUTED = '5B6770'
LIGHT_BLUE = 'E8EEF5'
LIGHT_GRAY = 'F2F4F7'
CALLOUT = 'F4F6F9'
GOLD = '8A6500'
RISK = '9B1C1C'
WHITE = 'FFFFFF'
BLACK = '202124'

PAGE_WIDTH_DXA = 12240
PAGE_HEIGHT_DXA = 15840
CONTENT_WIDTH_DXA = 9360
TABLE_INDENT_DXA = 120


def set_cell_shading(cell, fill):
    tc_pr = cell._tc.get_or_add_tcPr()
    shd = tc_pr.find(qn('w:shd'))
    if shd is None:
        shd = OxmlElement('w:shd')
        tc_pr.append(shd)
    shd.set(qn('w:fill'), fill)
    shd.set(qn('w:val'), 'clear')


def set_cell_margins(cell, top=80, start=120, bottom=80, end=120):
    tc = cell._tc
    tc_pr = tc.get_or_add_tcPr()
    tc_mar = tc_pr.first_child_found_in('w:tcMar')
    if tc_mar is None:
        tc_mar = OxmlElement('w:tcMar')
        tc_pr.append(tc_mar)
    for m, v in [('top', top), ('start', start), ('bottom', bottom), ('end', end)]:
        node = tc_mar.find(qn(f'w:{m}'))
        if node is None:
            node = OxmlElement(f'w:{m}')
            tc_mar.append(node)
        node.set(qn('w:w'), str(v))
        node.set(qn('w:type'), 'dxa')


def set_table_borders(table, color='C7D1DB', size='6'):
    tbl_pr = table._tbl.tblPr
    borders = tbl_pr.first_child_found_in('w:tblBorders')
    if borders is None:
        borders = OxmlElement('w:tblBorders')
        tbl_pr.append(borders)
    for edge in ('top', 'left', 'bottom', 'right', 'insideH', 'insideV'):
        tag = f'w:{edge}'
        el = borders.find(qn(tag))
        if el is None:
            el = OxmlElement(tag)
            borders.append(el)
        el.set(qn('w:val'), 'single')
        el.set(qn('w:sz'), size)
        el.set(qn('w:space'), '0')
        el.set(qn('w:color'), color)


def set_table_geometry(table, widths, indent=TABLE_INDENT_DXA):
    """Set fixed DXA geometry for tblW, tblInd, tblGrid, and every cell width."""
    assert sum(widths) == CONTENT_WIDTH_DXA, (sum(widths), widths)
    table.alignment = WD_TABLE_ALIGNMENT.LEFT
    table.autofit = False
    tbl = table._tbl
    tbl_pr = tbl.tblPr

    layout = tbl_pr.first_child_found_in('w:tblLayout')
    if layout is None:
        layout = OxmlElement('w:tblLayout')
        tbl_pr.append(layout)
    layout.set(qn('w:type'), 'fixed')

    tbl_w = tbl_pr.first_child_found_in('w:tblW')
    if tbl_w is None:
        tbl_w = OxmlElement('w:tblW')
        tbl_pr.append(tbl_w)
    tbl_w.set(qn('w:w'), str(CONTENT_WIDTH_DXA))
    tbl_w.set(qn('w:type'), 'dxa')

    tbl_ind = tbl_pr.first_child_found_in('w:tblInd')
    if tbl_ind is None:
        tbl_ind = OxmlElement('w:tblInd')
        tbl_pr.append(tbl_ind)
    tbl_ind.set(qn('w:w'), str(indent))
    tbl_ind.set(qn('w:type'), 'dxa')

    grid = tbl.tblGrid
    for child in list(grid):
        grid.remove(child)
    for width in widths:
        col = OxmlElement('w:gridCol')
        col.set(qn('w:w'), str(width))
        grid.append(col)

    for row in table.rows:
        for idx, cell in enumerate(row.cells):
            tc_pr = cell._tc.get_or_add_tcPr()
            tc_w = tc_pr.first_child_found_in('w:tcW')
            if tc_w is None:
                tc_w = OxmlElement('w:tcW')
                tc_pr.append(tc_w)
            tc_w.set(qn('w:w'), str(widths[idx]))
            tc_w.set(qn('w:type'), 'dxa')
            cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER
            set_cell_margins(cell)


def repeat_header(row):
    tr_pr = row._tr.get_or_add_trPr()
    header = OxmlElement('w:tblHeader')
    header.set(qn('w:val'), 'true')
    tr_pr.append(header)


def prevent_row_split(row):
    tr_pr = row._tr.get_or_add_trPr()
    cant_split = OxmlElement('w:cantSplit')
    tr_pr.append(cant_split)


def set_run_font(run, size=None, color=BLACK, bold=None, italic=None, font=FONT):
    run.font.name = font
    run._element.get_or_add_rPr().rFonts.set(qn('w:ascii'), font)
    run._element.get_or_add_rPr().rFonts.set(qn('w:hAnsi'), font)
    run._element.get_or_add_rPr().rFonts.set(qn('w:eastAsia'), font)
    if size is not None:
        run.font.size = Pt(size)
    if color:
        run.font.color.rgb = RGBColor.from_string(color)
    if bold is not None:
        run.bold = bold
    if italic is not None:
        run.italic = italic


def set_style_font(style, size, color=BLACK, bold=False, font=FONT):
    style.font.name = font
    style._element.get_or_add_rPr().rFonts.set(qn('w:ascii'), font)
    style._element.get_or_add_rPr().rFonts.set(qn('w:hAnsi'), font)
    style._element.get_or_add_rPr().rFonts.set(qn('w:eastAsia'), font)
    style.font.size = Pt(size)
    style.font.color.rgb = RGBColor.from_string(color)
    style.font.bold = bold


def set_para_spacing(fmt, before=0, after=6, line=1.10):
    fmt.space_before = Pt(before)
    fmt.space_after = Pt(after)
    fmt.line_spacing = line


def set_keep_with_next(paragraph, value=True):
    p_pr = paragraph._p.get_or_add_pPr()
    node = p_pr.find(qn('w:keepNext'))
    if node is None:
        node = OxmlElement('w:keepNext')
        p_pr.append(node)
    node.set(qn('w:val'), '1' if value else '0')


def set_page_number(paragraph):
    run = paragraph.add_run()
    fld_char1 = OxmlElement('w:fldChar')
    fld_char1.set(qn('w:fldCharType'), 'begin')
    instr = OxmlElement('w:instrText')
    instr.set(qn('xml:space'), 'preserve')
    instr.text = ' PAGE '
    fld_char2 = OxmlElement('w:fldChar')
    fld_char2.set(qn('w:fldCharType'), 'end')
    run._r.append(fld_char1)
    run._r.append(instr)
    run._r.append(fld_char2)
    set_run_font(run, size=9, color=MUTED)


def add_page_border_rule(paragraph, color=BLUE):
    p_pr = paragraph._p.get_or_add_pPr()
    p_bdr = p_pr.find(qn('w:pBdr'))
    if p_bdr is None:
        p_bdr = OxmlElement('w:pBdr')
        p_pr.append(p_bdr)
    bottom = OxmlElement('w:bottom')
    bottom.set(qn('w:val'), 'single')
    bottom.set(qn('w:sz'), '12')
    bottom.set(qn('w:space'), '5')
    bottom.set(qn('w:color'), color)
    p_bdr.append(bottom)


def clear_paragraph(paragraph):
    for child in list(paragraph._p):
        if child.tag != qn('w:pPr'):
            paragraph._p.remove(child)


def add_body(doc, text, bold_prefix=None, after=6):
    p = doc.add_paragraph(style='Normal')
    p.paragraph_format.first_line_indent = Pt(0)
    set_para_spacing(p.paragraph_format, 0, after, 1.10)
    if bold_prefix and text.startswith(bold_prefix):
        r1 = p.add_run(bold_prefix)
        set_run_font(r1, size=11, color=BLACK, bold=True)
        r2 = p.add_run(text[len(bold_prefix):])
        set_run_font(r2, size=11, color=BLACK)
    else:
        r = p.add_run(text)
        set_run_font(r, size=11, color=BLACK)
    return p


def add_small_note(doc, text):
    p = doc.add_paragraph(style='Table Citation')
    r = p.add_run(text)
    set_run_font(r, size=9.5, color=MUTED, italic=True)
    return p


def add_bullet(doc, text, level=0):
    style = 'List Bullet' if level == 0 else 'List Bullet 2'
    p = doc.add_paragraph(style=style)
    p.paragraph_format.left_indent = Inches(0.5 if level == 0 else 0.75)
    p.paragraph_format.first_line_indent = Inches(-0.25)
    set_para_spacing(p.paragraph_format, 0, 4, 1.167)
    r = p.add_run(text)
    set_run_font(r, size=11, color=BLACK)
    return p


def create_numbering(doc):
    """Create a real single-level decimal numbering definition that restarts at 1."""
    numbering = doc.part.numbering_part.element
    abstract_ids = []
    num_ids = []
    for child in numbering:
        if child.tag == qn('w:abstractNum'):
            value = child.get(qn('w:abstractNumId'))
            if value is not None:
                abstract_ids.append(int(value))
        elif child.tag == qn('w:num'):
            value = child.get(qn('w:numId'))
            if value is not None:
                num_ids.append(int(value))
    abstract_id = max(abstract_ids, default=0) + 1
    num_id = max(num_ids, default=0) + 1

    abstract = OxmlElement('w:abstractNum')
    abstract.set(qn('w:abstractNumId'), str(abstract_id))
    multi = OxmlElement('w:multiLevelType')
    multi.set(qn('w:val'), 'singleLevel')
    abstract.append(multi)
    lvl = OxmlElement('w:lvl')
    lvl.set(qn('w:ilvl'), '0')
    start = OxmlElement('w:start')
    start.set(qn('w:val'), '1')
    lvl.append(start)
    num_fmt = OxmlElement('w:numFmt')
    num_fmt.set(qn('w:val'), 'decimal')
    lvl.append(num_fmt)
    lvl_text = OxmlElement('w:lvlText')
    lvl_text.set(qn('w:val'), '%1.')
    lvl.append(lvl_text)
    lvl_jc = OxmlElement('w:lvlJc')
    lvl_jc.set(qn('w:val'), 'left')
    lvl.append(lvl_jc)
    p_pr = OxmlElement('w:pPr')
    ind = OxmlElement('w:ind')
    ind.set(qn('w:left'), '720')
    ind.set(qn('w:hanging'), '360')
    p_pr.append(ind)
    lvl.append(p_pr)
    abstract.append(lvl)
    numbering.append(abstract)

    num = OxmlElement('w:num')
    num.set(qn('w:numId'), str(num_id))
    abstract_ref = OxmlElement('w:abstractNumId')
    abstract_ref.set(qn('w:val'), str(abstract_id))
    num.append(abstract_ref)
    numbering.append(num)
    return num_id


def add_number(doc, text, num_id=None):
    p = doc.add_paragraph(style='List Number')
    p.paragraph_format.left_indent = Inches(0.5)
    p.paragraph_format.first_line_indent = Inches(-0.25)
    set_para_spacing(p.paragraph_format, 0, 4, 1.167)
    if num_id is not None:
        p_pr = p._p.get_or_add_pPr()
        num_pr = OxmlElement('w:numPr')
        ilvl = OxmlElement('w:ilvl')
        ilvl.set(qn('w:val'), '0')
        num_ref = OxmlElement('w:numId')
        num_ref.set(qn('w:val'), str(num_id))
        num_pr.append(ilvl)
        num_pr.append(num_ref)
        p_pr.append(num_pr)
    r = p.add_run(text)
    set_run_font(r, size=11, color=BLACK)
    return p


def add_heading(doc, text, level=1):
    p = doc.add_paragraph(style=f'Heading {level}')
    r = p.add_run(text)
    if level == 1:
        set_run_font(r, size=16, color=BLUE, bold=True)
    elif level == 2:
        set_run_font(r, size=13, color=BLUE, bold=True)
    else:
        set_run_font(r, size=12, color=DARK_BLUE, bold=True)
    set_keep_with_next(p, True)
    return p


def cell_text(cell, text, size=9.3, color=BLACK, bold=False, align=WD_ALIGN_PARAGRAPH.LEFT):
    cell.text = ''
    p = cell.paragraphs[0]
    p.alignment = align
    p.paragraph_format.space_before = Pt(0)
    p.paragraph_format.space_after = Pt(0)
    p.paragraph_format.line_spacing = 1.05
    for index, line in enumerate(str(text).split('\n')):
        if index:
            p.add_run().add_break()
        r = p.add_run(line)
        set_run_font(r, size=size, color=color, bold=bold)


def add_table(doc, headers, rows, widths, header_fill=LIGHT_BLUE, font_size=9.2):
    table = doc.add_table(rows=1, cols=len(headers))
    set_table_geometry(table, widths)
    set_table_borders(table)
    hdr = table.rows[0]
    repeat_header(hdr)
    for idx, header in enumerate(headers):
        set_cell_shading(hdr.cells[idx], header_fill)
        cell_text(hdr.cells[idx], header, size=9.3, color=INK, bold=True, align=WD_ALIGN_PARAGRAPH.CENTER)
    prevent_row_split(hdr)
    for row_data in rows:
        row = table.add_row()
        for idx, value in enumerate(row_data):
            cell_text(row.cells[idx], value, size=font_size)
        prevent_row_split(row)
    set_table_geometry(table, widths)
    p = doc.add_paragraph(style='Table Spacing')
    p.paragraph_format.space_before = Pt(2)
    p.paragraph_format.space_after = Pt(8)
    return table


def add_callout(doc, label, text, fill=CALLOUT, label_color=BLUE):
    table = doc.add_table(rows=1, cols=1)
    set_table_geometry(table, [CONTENT_WIDTH_DXA])
    set_table_borders(table, color='B9C7D6', size='8')
    prevent_row_split(table.rows[0])
    cell = table.cell(0, 0)
    set_cell_shading(cell, fill)
    cell.text = ''
    p = cell.paragraphs[0]
    p.paragraph_format.space_before = Pt(0)
    p.paragraph_format.space_after = Pt(0)
    p.paragraph_format.line_spacing = 1.08
    r1 = p.add_run(label + '  ')
    set_run_font(r1, size=10.5, color=label_color, bold=True)
    r2 = p.add_run(text)
    set_run_font(r2, size=10.5, color=BLACK)
    p_after = doc.add_paragraph(style='Table Spacing')
    p_after.paragraph_format.space_before = Pt(1)
    p_after.paragraph_format.space_after = Pt(8)
    return table


def add_flow_block(doc, lines):
    table = doc.add_table(rows=1, cols=1)
    set_table_geometry(table, [CONTENT_WIDTH_DXA])
    set_table_borders(table, color='D0D9E3', size='6')
    prevent_row_split(table.rows[0])
    cell = table.cell(0, 0)
    set_cell_shading(cell, 'F8FAFC')
    cell.text = ''
    p = cell.paragraphs[0]
    p.paragraph_format.space_before = Pt(0)
    p.paragraph_format.space_after = Pt(0)
    p.paragraph_format.line_spacing = 1.25
    for idx, line in enumerate(lines):
        if idx:
            p.add_run().add_break()
        r = p.add_run(line)
        set_run_font(r, size=9.5, color=INK, font=MONO)
    p_after = doc.add_paragraph(style='Table Spacing')
    p_after.paragraph_format.space_before = Pt(1)
    p_after.paragraph_format.space_after = Pt(8)


def add_metadata_row(doc, label, value):
    p = doc.add_paragraph(style='Normal')
    p.paragraph_format.space_before = Pt(0)
    p.paragraph_format.space_after = Pt(2)
    p.paragraph_format.line_spacing = 1.05
    r1 = p.add_run(label + '  ')
    set_run_font(r1, size=10.5, color=INK, bold=True)
    r2 = p.add_run(value)
    set_run_font(r2, size=10.5, color=BLACK)


def configure_styles(doc):
    styles = doc.styles
    normal = styles['Normal']
    set_style_font(normal, 11, BLACK)
    set_para_spacing(normal.paragraph_format, 0, 6, 1.10)

    for name, size, color, before, after in [
        ('Heading 1', 16, BLUE, 16, 8),
        ('Heading 2', 13, BLUE, 12, 6),
        ('Heading 3', 12, DARK_BLUE, 8, 4),
    ]:
        style = styles[name]
        set_style_font(style, size, color, True)
        set_para_spacing(style.paragraph_format, before, after, 1.10)
        style.paragraph_format.keep_with_next = True

    for name in ['List Bullet', 'List Bullet 2', 'List Number', 'List Number 2']:
        if name in styles:
            style = styles[name]
            set_style_font(style, 11, BLACK)
            set_para_spacing(style.paragraph_format, 0, 4, 1.167)

    for name in ['Table Spacing', 'Table Citation']:
        if name not in styles:
            styles.add_style(name, WD_STYLE_TYPE.PARAGRAPH)
    set_style_font(styles['Table Spacing'], 9, MUTED)
    set_para_spacing(styles['Table Spacing'], 0, 0, 1.0)
    set_style_font(styles['Table Citation'], 9.5, MUTED)
    set_para_spacing(styles['Table Citation'], 4, 4, 1.0)

    if 'Doc Title' not in styles:
        styles.add_style('Doc Title', WD_STYLE_TYPE.PARAGRAPH)
    title_style = styles['Doc Title']
    set_style_font(title_style, 24, INK, True)
    title_style.paragraph_format.alignment = WD_ALIGN_PARAGRAPH.LEFT
    set_para_spacing(title_style.paragraph_format, 0, 6, 1.0)

    if 'Doc Subtitle' not in styles:
        styles.add_style('Doc Subtitle', WD_STYLE_TYPE.PARAGRAPH)
    subtitle_style = styles['Doc Subtitle']
    set_style_font(subtitle_style, 13, MUTED, False)
    set_para_spacing(subtitle_style.paragraph_format, 0, 18, 1.05)


def configure_section(section):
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
    r = hp.add_run('技术方案与可行性分析')
    set_run_font(r, size=9, color=MUTED, bold=True)
    r2 = hp.add_run('    |    Spring AI × Elasticsearch RAG 智能购物商城')
    set_run_font(r2, size=9, color=MUTED)

    footer = section.footer
    fp = footer.paragraphs[0]
    clear_paragraph(fp)
    fp.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    fp.paragraph_format.space_before = Pt(2)
    fp.paragraph_format.space_after = Pt(0)
    r3 = fp.add_run('毕业设计技术文档    ·    第 ')
    set_run_font(r3, size=9, color=MUTED)
    set_page_number(fp)
    r4 = fp.add_run(' 页')
    set_run_font(r4, size=9, color=MUTED)


def build_document():
    doc = Document()
    configure_styles(doc)
    for section in doc.sections:
        configure_section(section)
    doc.core_properties.title = '基于 Spring AI 与 Elasticsearch 的 RAG 智能购物商城技术方案与可行性分析'
    doc.core_properties.subject = '技术栈选型、可行性分析与 MCP 集成方案'
    doc.core_properties.author = ''
    doc.core_properties.comments = 'Generated technical report'

    # Cover / opening page using the memo_masthead pattern.
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(22)
    p.paragraph_format.space_after = Pt(10)
    r = p.add_run('毕业设计技术方案')
    set_run_font(r, size=11, color=GOLD, bold=True)

    title = doc.add_paragraph(style='Doc Title')
    r = title.add_run('基于 Spring AI 与 Elasticsearch 的\nRAG 智能购物商城的设计与实现')
    set_run_font(r, size=24, color=INK, bold=True)

    subtitle = doc.add_paragraph(style='Doc Subtitle')
    r = subtitle.add_run('技术栈选型、可行性分析与 MCP 集成方案')
    set_run_font(r, size=13, color=MUTED)

    rule = doc.add_paragraph()
    rule.paragraph_format.space_before = Pt(0)
    rule.paragraph_format.space_after = Pt(14)
    add_page_border_rule(rule, BLUE)

    add_metadata_row(doc, '文档用途', '开题报告、系统设计说明或论文方案章节初稿')
    add_metadata_row(doc, '方案基线', 'Java 21 + Spring Boot 3.4.5 + Spring AI 1.0.0 + Elasticsearch 8.15.3')
    add_metadata_row(doc, '交付周期', '3–4 个月，按 14 周主计划并预留 2 周缓冲')
    add_metadata_row(doc, '系统形态', '模块化单体；MySQL 为事务事实源，Elasticsearch 为检索读模型')
    add_metadata_row(doc, '智能边界', 'RAG 负责稳定知识，MCP 负责实时业务数据与受控工具调用')

    doc.add_paragraph().paragraph_format.space_after = Pt(6)
    add_callout(
        doc,
        '核心结论',
        '采用“模块化单体 + 异步索引 + Elasticsearch 混合检索 + Spring AI RAG + 只读 MCP 工具层”的单一路线。该方案在本科毕设周期内能够形成完整的商城业务、知识问答、实时数据查询和可评测闭环。',
        fill='EAF2F8',
        label_color=DARK_BLUE,
    )

    add_heading(doc, '方案边界', 2)
    add_body(doc, '首期验收包含商品浏览、分类、搜索、购物车、订单、知识文档导入、RAG 问答和三个只读 MCP 工具。真实支付、复杂推荐训练、多智能体、OCR 全流程和自动下单不纳入首期承诺，以保证核心链路能够在 3–4 个月内完成并稳定演示。')

    doc.add_page_break()

    add_heading(doc, '1. 总体技术决策', 1)
    add_body(doc, '本项目建议采用模块化单体，而不是微服务。后端以 Spring Boot 为唯一应用入口，按用户、商品、订单、检索、知识库、RAG 和 MCP 划分内部模块。这样可以减少部署、联调和故障排查成本，同时为后续拆分保留清晰边界。')

    add_flow_block(doc, [
        'Vue 3 前端',
        '    ↓ REST：商城业务接口；fetch + SSE：AI 流式问答',
        'Spring Boot API（鉴权、商城模块、RAG/MCP 编排）',
        '    ├─ MySQL：用户、商品、库存、购物车、订单的事务事实源',
        '    ├─ Redis：会话、热点缓存、限流和短 TTL 动态缓存',
        '    ├─ MinIO：商品图片、说明书、FAQ 原文件',
        '    ├─ Elasticsearch：商品搜索与 knowledge_chunk 向量检索',
        '    ├─ Ollama：BGE-M3 Embedding + Qwen2.5-7B ChatModel',
        '    └─ MCP Client → mall-ops-mcp：价格、库存、订单、物流只读工具',
    ])

    add_heading(doc, '数据职责划分', 2)
    add_table(doc, ['数据或能力', '权威组件', '协作规则'], [
        ['用户、商品、SKU、库存、订单', 'MySQL 8.0', '所有写操作在事务库完成，使用 Outbox 或异步任务同步查询副本。'],
        ['商品关键词与语义搜索', 'Elasticsearch product', '保存反规范化商品数据；BM25、结构化过滤和向量检索服务于读场景。'],
        ['说明书、FAQ、售后政策', 'Elasticsearch knowledge_chunk', '文档切分、向量化后写入；保存来源、页码、版本和 contentHash。'],
        ['会话、热点问答、短期动态结果', 'Redis 7.2', '只做缓存和限流，不作为交易或知识的最终来源。'],
        ['实时价格、库存、订单状态、物流', 'MCP 工具连接的业务服务', '回答时按需查询，必须返回来源和时间戳，不能依赖旧索引值。'],
    ], [1900, 2150, 5310], font_size=9.2)

    add_heading(doc, '2. 技术栈选型', 1)
    add_body(doc, '以下版本作为可复现实验的基线。正式开发时使用 Spring AI BOM 固定依赖，锁定 Elasticsearch Docker 镜像、Embedding 模型名称和向量维度；不使用 SNAPSHOT 版本。')

    stack_rows = [
        ['语言与运行时', 'Java 21 LTS', '长期支持版本，与 Spring Boot 3.x 兼容，降低运行环境不确定性。'],
        ['后端框架', 'Spring Boot 3.4.5 + Maven 3.9', '生态成熟，便于整合安全、事务、缓存、监控和 AI 组件。'],
        ['AI 框架', 'Spring AI 1.0.0 BOM', '通过 ChatClient、EmbeddingModel、Document、Advisor 和 MCP Client 解耦模型与业务代码。'],
        ['Web 与流式接口', 'Spring MVC + REST + SSE', '普通商城接口使用 REST；AI 接口使用 SseEmitter 流式返回，避免全面响应式改造。'],
        ['认证授权', 'Spring Security 6 + JWT + BCrypt + RBAC', '隔离用户与管理员权限，保护订单查询和 MCP 工具调用。'],
        ['业务持久层', 'MyBatis-Plus 3.5.x + Flyway', 'SQL 可控，适合商品、SKU、订单的分页和条件查询；Flyway 固化数据库版本。'],
        ['事务数据库', 'MySQL 8.0.36', '用户、商品、库存、购物车和订单的强一致事实源。'],
        ['缓存', 'Redis 7.2 + Spring Data Redis', '会话、热点商品、FAQ、限流和短期动态数据缓存。'],
        ['文件存储', 'MinIO', '保存商品图片、PDF、DOCX、HTML 等原文件，Docker Compose 可一键部署。'],
        ['检索引擎', 'Elasticsearch 8.15.3 + IK Analyzer', '同一平台支持 BM25、dense_vector、kNN、品牌/类别/价格等结构化过滤。'],
        ['向量字段', 'dense_vector：1024 维、HNSW、cosine', 'BGE-M3 输出维度固定；建索引时校验 mapping，模型变更必须重建索引。'],
        ['聊天模型', 'Ollama + qwen2.5:7b-instruct', '中文商品咨询效果适合演示；本地部署无 API Key 和调用费用。'],
        ['Embedding 模型', 'Ollama + bge-m3', '中文和多语言能力较好，输出 1024 维向量，便于复现实验。'],
        ['文档解析', 'Apache Tika 2.9.x + PDFBox 3.x', '通过 Spring AI TikaDocumentReader 统一解析 PDF、DOCX、HTML、TXT。'],
        ['前端', 'Vue 3.5 + TypeScript 5 + Vite 6', '开发效率高，中文资料和组件生态成熟，适合商城和后台管理页面。'],
        ['UI 与状态', 'Element Plus + Pinia + Axios', '快速实现商品列表、购物车、订单、后台 CRUD 和 REST 调用。'],
        ['部署与测试', 'Docker Compose + JUnit 5 + Testcontainers + JMeter', '一键启动依赖服务，完成接口、ES 集成、性能和 RAG 评测。'],
    ]
    add_table(doc, ['层次', '明确选型', '协作方式与理由'], stack_rows, [1750, 2450, 5160], font_size=8.8)

    add_heading(doc, '3. RAG 组件与协作流程', 1)
    add_heading(doc, '3.1 知识入库流程', 2)
    ingest_num = create_numbering(doc)
    add_number(doc, '管理员上传说明书、FAQ、售后政策等资料，原文件保存到 MinIO，并记录 sourceId、商品编号、文档类型和版本。', ingest_num)
    add_number(doc, 'Apache Tika 解析文本，保留标题、页码和来源；扫描型 PDF 若抽取文本过短，标记为待人工处理。', ingest_num)
    add_number(doc, '清洗文本后使用 TokenTextSplitter 切分，每块约 800 tokens，重叠约 120 tokens。', ingest_num)
    add_number(doc, '使用 BGE-M3 生成 1024 维 Embedding，将文本、向量和元数据批量写入 knowledge_chunk 索引。', ingest_num)
    add_number(doc, '以 contentHash 实现幂等导入；文档更新时按 sourceId 删除旧分片后重建，失败任务进入重试队列。', ingest_num)

    add_heading(doc, '3.2 查询与生成流程', 2)
    query_num = create_numbering(doc)
    add_number(doc, '用户问题进入 /api/assistant/chat/stream，先完成鉴权、商品编号提取和知识/实时意图识别。', query_num)
    add_number(doc, 'HybridRetriever 并行执行 BM25 关键词检索与 kNN 向量检索，并使用 productId、类别、文档类型等元数据过滤。', query_num)
    add_number(doc, '使用 RRF 合并两路结果，初始各取 10 条，最终向提示词注入约 5 条证据；相似度阈值以 0.72 作为初始值，通过黄金问答集校准。', query_num)
    add_number(doc, 'PromptTemplate 注入 question、context、source、page 和约束条件，ChatClient 调用 Qwen 生成回答。', query_num)
    add_number(doc, '后端以 SSE 流式返回回答、引用和查询状态；无证据时明确拒答，不生成看似确定的答案。', query_num)

    add_heading(doc, '3.3 索引与提示词设计', 2)
    add_table(doc, ['对象', '关键字段或参数', '设计意图'], [
        ['product 索引', 'title、brand、category、description、price、embedding', '面向商品搜索，支持 BM25、语义召回和结构化过滤。'],
        ['knowledge_chunk 索引', 'content、embedding、productId、source、page、version、updatedAt、contentHash', '面向 RAG，保证证据可追溯、可去重和可按商品过滤。'],
        ['提示词模板', 'question、context、toolResults、constraints', '模板存放在 resources/prompts/*.st，按版本管理并支持回归测试。'],
        ['系统规则', '仅依据证据、无证据拒答、输出来源、实时数据标注时间', '降低幻觉，并使静态知识与动态业务事实边界清晰。'],
    ], [1800, 3400, 4160], font_size=9.0)

    add_callout(doc, '明确取舍', '首期不引入独立重排序模型、知识图谱、复杂查询改写或多智能体。先以 BM25 + kNN + 元数据过滤完成可评测的基础 RAG，再根据黄金集结果决定是否增加轻量增强。', fill='FFF8E7', label_color=GOLD)

    add_heading(doc, '4. 可行性分析', 1)
    add_heading(doc, '4.1 技术可行性', 2)
    add_body(doc, 'Spring Boot、Spring Security、MyBatis-Plus、MySQL、Redis 和 Vue 均具有成熟生态；Spring AI 已提供 ChatClient、Embedding、Document、VectorStore、Advisor 和 MCP 适配能力。Elasticsearch 8.x 同时支持 BM25、dense_vector、近似 kNN 和条件过滤，因此商品检索与知识检索不需要额外引入 Milvus 等第二向量平台。')
    add_body(doc, '文档处理链路可以通过 MinIO、Apache Tika、TokenTextSplitter、BGE-M3 和 Elasticsearch 串联完成。开发环境由 Docker Compose 统一启动，单机即可完成中小规模数据实验，符合本科毕设的资源条件。')

    add_heading(doc, '4.2 架构合理性', 2)
    add_body(doc, '采用模块化单体可以减少微服务注册、链路追踪、部署和联调开销。MySQL 负责强事务，Elasticsearch 负责查询读模型，Redis 负责缓存，MCP 负责实时业务数据，四类组件职责互不替代。商品更新使用 Outbox 表或事务提交后的异步任务同步 ES，避免将 Elasticsearch 误用为交易数据库。')
    add_body(doc, 'RAG 与 MCP 的边界也符合数据时效性原则：商品说明、规格和售后规则适合索引；价格、库存、订单和物流需要请求时查询。混合问题则将 ES 证据和 MCP 结构化结果分区注入提示词，由实时工具结果覆盖同名的旧索引字段。')

    add_heading(doc, '4.3 性能预期与评测', 2)
    add_table(doc, ['指标', '毕设目标', '测量方式'], [
        ['数据规模', '1–10 万商品或知识分片', '使用固定样本集导入并记录索引耗时。'],
        ['ES 检索 p95', '约 300–500 ms 以内', 'JMeter 或 Gatling 压测 BM25、kNN 和混合查询。'],
        ['MCP 工具 p95', '本地工具约 500 ms 以内', '分别测量正常、缓存命中和超时场景。'],
        ['端到端问答', '高性能机器约 2–8 秒；纯 CPU 可能更慢', '区分检索、工具、首 token 和完整生成耗时。'],
        ['检索质量', 'Recall@5、MRR 或 nDCG', '建立 100–300 条中文黄金问题集。'],
        ['生成质量', '引用正确率、基于证据回答率、拒答率', '人工标注与规则检查结合。'],
    ], [2050, 2700, 4610], font_size=9.0)
    add_small_note(doc, '上述数值是论文验收目标，不是生产环境容量承诺；大模型生成通常是端到端延迟的主要来源。')

    add_heading(doc, '4.4 开发周期', 2)
    add_table(doc, ['周期', '主要交付物', '阶段门槛'], [
        ['第 1–2 周', '需求冻结、数据库设计、Docker 环境、Spring AI/ES POC', '100 条中文资料完成索引和一次问答闭环。'],
        ['第 3–5 周', '用户、商品、SKU、购物车、订单和 RBAC', '商城基本流程可独立演示。'],
        ['第 6–7 周', '商品索引、知识索引、中文分词、混合检索', '关键词和语义查询均可返回可追溯结果。'],
        ['第 8–10 周', 'Tika、分块、Embedding、Prompt、SSE、引用', 'RAG-only 链路稳定并可评测。'],
        ['第 11–12 周', 'MCP Server、三项只读工具、权限、审计', 'RAG + MCP 混合问题可降级。'],
        ['第 13–14 周', '黄金集、压测、安全测试、论文实验', '指标、日志和部署脚本齐全。'],
        ['第 15–16 周', '缓冲、修复、答辩材料和演示数据', '冻结功能，避免扩展影响主链路。'],
    ], [1700, 4450, 3210], font_size=9.0)

    add_heading(doc, '4.5 主要风险与应对', 2)
    risk_rows = [
        ['版本兼容', 'Spring AI、MCP 或 ES API 变化', '固定 BOM、Docker 镜像和模型版本；用集成测试和契约测试验证启动与检索。'],
        ['向量配置', 'Embedding 维度与 Mapping 不一致', '启动时校验 dims=1024、模型名称和 similarity；更换模型时新建索引并重建。'],
        ['检索质量', '中文型号、品牌或同义表达召回不足', 'IK + BM25 + kNN + Metadata 过滤；用黄金集校准阈值和 topK。'],
        ['数据一致性', 'MySQL 更新而 ES 仍为旧数据', 'Outbox、幂等 upsert、失败重试、版本号和定时全量校验。'],
        ['模型资源', '本地 7B 延迟或内存占用过高', '量化模型、上下文上限、并发队列、SSE 和 FAQ 缓存；接口层隔离模型实现。'],
        ['幻觉与注入', '无证据生成、文档指令污染提示词', '相似度阈值、无证据拒答、来源引用、内容分区和提示词隔离。'],
        ['MCP 可用性', '工具超时、返回脏数据或模型不主动调用', 'Schema 校验、2–3 秒超时、熔断、短 TTL 缓存、规则路由和手工调用回退。'],
        ['范围失控', '同时实现支付、推荐、多代理和微服务', '冻结 MVP；核心 RAG 先交付，MCP 只做只读工具，预留两周缓冲。'],
    ]
    add_table(doc, ['风险类别', '可能表现', '应对策略'], risk_rows, [1700, 3000, 4660], font_size=8.8)

    add_heading(doc, '5. MCP 集成方案', 1)
    add_heading(doc, '5.1 角色定位', 2)
    add_body(doc, 'MCP 定位为动态业务数据与外部工具接入层，不替代 Elasticsearch RAG，也不作为第二个向量数据库。RAG 负责商品描述、使用方法、规格和售后政策；MCP 负责需要实时读取或授权校验的库存、价格、促销、订单和物流数据。')
    add_table(doc, ['问题或数据类型', '处理组件', '理由'], [
        ['商品介绍、规格、说明书', 'Elasticsearch RAG', '相对稳定，适合预先解析、向量化和引用。'],
        ['使用方法、FAQ、售后政策', 'Elasticsearch RAG', '需要结合来源和页码，适合知识检索。'],
        ['当前价格、库存、促销', 'MCP 工具', '易变数据不能依赖旧向量或旧商品索引。'],
        ['订单状态、物流预计时间', 'MCP 工具', '需要用户权限和查询时的最新状态。'],
        ['下单、支付、退款', '首期不开放', '属于高风险写操作，应在后续具备确认、幂等和审计后再扩展。'],
    ], [2800, 2500, 4060], font_size=9.1)

    add_heading(doc, '5.2 部署与工具范围', 2)
    add_body(doc, 'Spring Boot 后端增加 MCP Client 和 RagMcpOrchestrator，使用 Spring AI MCP Client 的工具回调机制接入一个独立的 mall-ops-mcp Server。毕设阶段采用 HTTP + SSE 单一传输方式，MCP Server 通过受控服务接口访问 MySQL、Redis 和物流 Mock REST 服务。')
    add_table(doc, ['工具', '数据来源', '返回内容'], [
        ['getProductRealtimeInfo(productId)', '商品、库存和促销服务', '当前价格、库存、促销、source、timestamp、available。'],
        ['getOrderStatus(orderId)', '订单服务或订单 Mock', '订单状态、更新时间和可展示的物流阶段。'],
        ['estimateDelivery(address, sku)', '物流 Mock REST', '预计配送时间、服务可用性和查询时间。'],
    ], [3300, 2850, 3210], font_size=9.0)
    add_callout(doc, '安全边界', 'MCP 不直接暴露 Elasticsearch、数据库 SQL、Shell 或任意 URL。工具采用白名单和 JSON Schema；MCP Server 根据 JWT 上下文重新校验用户与订单归属，工具输出只返回必要字段。', fill='FFF4F4', label_color=RISK)

    add_heading(doc, '5.3 MCP 与 RAG 协作流程', 2)
    mcp_num = create_numbering(doc)
    add_number(doc, '请求进入会话编排器，完成鉴权、意图识别和风险判断，区分纯知识、实时查询和混合问题。', mcp_num)
    add_number(doc, '纯知识问题执行 Elasticsearch 混合检索，再由 PromptTemplate 和 ChatClient 生成带来源回答。', mcp_num)
    add_number(doc, '混合问题先获取 ES 静态证据，再向模型暴露允许调用的 MCP 工具 Schema。', mcp_num)
    add_number(doc, '模型或规则路由器通过 MCP Client 发起 JSON-RPC tools/call；MCP Server 返回结构化 JSON。', mcp_num)
    add_number(doc, '编排器校验字段、权限和时间戳，将 MCP 数据与 ES 片段分区放入最终提示词。实时价格和库存覆盖同名旧索引字段。', mcp_num)
    add_number(doc, '工具超时或不可用时，仅返回可靠的静态知识，并明确提示实时信息暂时不可用；禁止模型猜测动态数据。', mcp_num)

    add_flow_block(doc, [
        '用户问题 → Intent / Risk Router',
        '    ├─ 纯知识：ES BM25 + kNN → PromptTemplate → Qwen → SSE',
        '    └─ 混合问题：ES 证据 + MCP tools/call → 结构化结果校验',
        '                     → 实时字段优先 → Qwen → 来源与时间戳 → SSE',
    ])

    add_heading(doc, '5.4 安全、性能与治理', 2)
    add_bullet(doc, 'MCP Client 传递 JWT 身份上下文，MCP Server 对 orderId、productId 和用户权限二次校验；模型不能自行决定越权身份。')
    add_bullet(doc, '参数执行 JSON Schema、枚举值、长度和数量上限校验；工具采用白名单，默认只读。')
    add_bullet(doc, '设置 2–3 秒超时、限流、熔断和最多并行 2 个工具；库存缓存约 5–15 秒，促销缓存约 30–60 秒，并标注时间。')
    add_bullet(doc, '工具结果视为不可信外部数据，防止其覆盖系统提示词；对订单和个人信息脱敏，记录 traceId、工具名、耗时和结果码。')
    add_bullet(doc, '测试中对比 RAG-only 与 RAG+MCP 的准确率、引用正确率、工具成功率、p95 延迟和故障降级行为。')

    add_heading(doc, '6. 最终落地建议', 1)
    add_callout(doc, '主线', '先完成“商城业务 → Elasticsearch 混合检索 → Spring AI RAG → SSE 流式回答 → 引用与评测”的闭环；MCP 在主线稳定后接入，作为实时业务数据层。', fill='EAF2F8', label_color=DARK_BLUE)
    add_body(doc, '最终验收应证明三件事：第一，MySQL、Elasticsearch、Redis 和 MinIO 的职责边界清晰；第二，RAG 能够基于商品知识提供有来源的回答，并在无证据时拒答；第三，MCP 能够在权限、超时和降级控制下补充实时价格、库存、订单和物流信息。')
    add_body(doc, '在此范围内，系统技术风险属于可控的中等风险，能够在 3–4 个月内完成原型、实验、部署和论文验证。生产级高并发、真实支付、强实时库存和复杂推荐不应写入本毕设的性能承诺。')

    doc.save(OUT)
    return OUT


if __name__ == '__main__':
    path = build_document()
    print(path)
