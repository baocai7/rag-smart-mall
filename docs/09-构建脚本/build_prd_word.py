from __future__ import annotations

import re
from pathlib import Path

from docx import Document
from docx.enum.section import WD_SECTION
from docx.enum.table import WD_CELL_VERTICAL_ALIGNMENT, WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Inches, Pt, RGBColor


ROOT = Path('/Users/ahs/Documents/毕设')
SOURCE = ROOT / 'prd-handoff-智能购物商城-v1' / 'PRD.md'
OUTPUT = ROOT / '智能购物商城产品需求说明书-完整版.docx'

FONT = 'Arial Unicode MS'
MONO = 'Menlo'
INK = '1F2933'
BLUE = '2E74B5'
MUTED = '667085'
LIGHT_BLUE = 'EAF2F8'
LIGHT_GRAY = 'F2F4F7'
GOLD = '8A6500'
WHITE = 'FFFFFF'


def set_run_font(run, size=10.5, color=INK, bold=False, italic=False, font=FONT):
    run.font.name = font
    rpr = run._element.get_or_add_rPr()
    rpr.rFonts.set(qn('w:ascii'), font)
    rpr.rFonts.set(qn('w:hAnsi'), font)
    rpr.rFonts.set(qn('w:eastAsia'), font)
    run.font.size = Pt(size)
    run.font.color.rgb = RGBColor.from_string(color)
    run.bold = bold
    run.italic = italic


def set_cell_shading(cell, fill):
    tc_pr = cell._tc.get_or_add_tcPr()
    shd = tc_pr.find(qn('w:shd'))
    if shd is None:
        shd = OxmlElement('w:shd')
        tc_pr.append(shd)
    shd.set(qn('w:fill'), fill)
    shd.set(qn('w:val'), 'clear')


def set_cell_margins(cell, top=60, start=80, bottom=60, end=80):
    tc_pr = cell._tc.get_or_add_tcPr()
    tc_mar = tc_pr.first_child_found_in('w:tcMar')
    if tc_mar is None:
        tc_mar = OxmlElement('w:tcMar')
        tc_pr.append(tc_mar)
    for key, value in [('top', top), ('start', start), ('bottom', bottom), ('end', end)]:
        node = tc_mar.find(qn(f'w:{key}'))
        if node is None:
            node = OxmlElement(f'w:{key}')
            tc_mar.append(node)
        node.set(qn('w:w'), str(value))
        node.set(qn('w:type'), 'dxa')


def set_table_borders(table, color='C7D1DB', size='4'):
    tbl_pr = table._tbl.tblPr
    borders = tbl_pr.first_child_found_in('w:tblBorders')
    if borders is None:
        borders = OxmlElement('w:tblBorders')
        tbl_pr.append(borders)
    for edge in ('top', 'left', 'bottom', 'right', 'insideH', 'insideV'):
        node = borders.find(qn(f'w:{edge}'))
        if node is None:
            node = OxmlElement(f'w:{edge}')
            borders.append(node)
        node.set(qn('w:val'), 'single')
        node.set(qn('w:sz'), size)
        node.set(qn('w:space'), '0')
        node.set(qn('w:color'), color)


def repeat_header(row):
    tr_pr = row._tr.get_or_add_trPr()
    node = OxmlElement('w:tblHeader')
    node.set(qn('w:val'), 'true')
    tr_pr.append(node)


def prevent_row_split(row):
    tr_pr = row._tr.get_or_add_trPr()
    node = OxmlElement('w:cantSplit')
    tr_pr.append(node)


def set_page_number(paragraph):
    run = paragraph.add_run()
    begin = OxmlElement('w:fldChar')
    begin.set(qn('w:fldCharType'), 'begin')
    instr = OxmlElement('w:instrText')
    instr.set(qn('xml:space'), 'preserve')
    instr.text = ' PAGE '
    end = OxmlElement('w:fldChar')
    end.set(qn('w:fldCharType'), 'end')
    run._r.append(begin)
    run._r.append(instr)
    run._r.append(end)
    set_run_font(run, size=9, color=MUTED)


def configure_document(doc):
    section = doc.sections[0]
    section.page_width = Inches(8.5)
    section.page_height = Inches(11)
    section.top_margin = Inches(0.72)
    section.bottom_margin = Inches(0.72)
    section.left_margin = Inches(0.72)
    section.right_margin = Inches(0.72)
    section.header_distance = Inches(0.35)
    section.footer_distance = Inches(0.35)

    styles = doc.styles
    normal = styles['Normal']
    normal.font.name = FONT
    normal._element.get_or_add_rPr().rFonts.set(qn('w:eastAsia'), FONT)
    normal.font.size = Pt(10.5)
    normal.font.color.rgb = RGBColor.from_string(INK)
    normal.paragraph_format.space_after = Pt(5)
    normal.paragraph_format.line_spacing = 1.12

    for name, size, color in [('Heading 1', 16, BLUE), ('Heading 2', 13, INK), ('Heading 3', 11.5, INK)]:
        style = styles[name]
        style.font.name = FONT
        style._element.get_or_add_rPr().rFonts.set(qn('w:eastAsia'), FONT)
        style.font.size = Pt(size)
        style.font.bold = True
        style.font.color.rgb = RGBColor.from_string(color)
        style.paragraph_format.space_before = Pt(12 if name == 'Heading 1' else 8)
        style.paragraph_format.space_after = Pt(5)
        style.paragraph_format.keep_with_next = True

    header = section.header.paragraphs[0]
    header.alignment = WD_ALIGN_PARAGRAPH.LEFT
    run = header.add_run('《智能购物商城设计与实现》  |  产品需求说明书')
    set_run_font(run, size=8.5, color=MUTED, bold=True)

    footer = section.footer.paragraphs[0]
    footer.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    run = footer.add_run('毕业设计 PRD  |  第 ')
    set_run_font(run, size=8.5, color=MUTED)
    set_page_number(footer)
    run = footer.add_run(' 页')
    set_run_font(run, size=8.5, color=MUTED)


def add_title_page(doc, headings):
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(70)
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    r = p.add_run('毕业设计产品需求说明书')
    set_run_font(r, size=15, color=GOLD, bold=True)

    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_before = Pt(18)
    r = p.add_run('智能购物商城设计与实现')
    set_run_font(r, size=27, color=INK, bold=True)

    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_before = Pt(10)
    r = p.add_run('基于 Spring AI 与 Elasticsearch 的 RAG 智能购物商城')
    set_run_font(r, size=14, color=MUTED)

    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_before = Pt(50)
    r = p.add_run('产品需求说明书（PRD）')
    set_run_font(r, size=13, color=BLUE, bold=True)

    meta = [
        ('文档版本', 'v1.1 评审修订稿'),
        ('适用阶段', '毕业设计开发、导师评审、答辩验收'),
        ('模型边界', '外部 Chat API + 外部 Embedding API，不使用 Ollama'),
        ('生成日期', '2026-09-02'),
    ]
    table = doc.add_table(rows=0, cols=2)
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = True
    for key, value in meta:
        cells = table.add_row().cells
        cells[0].text = key
        cells[1].text = value
        set_cell_shading(cells[0], LIGHT_BLUE)
        for idx, cell in enumerate(cells):
            set_cell_margins(cell)
            for para in cell.paragraphs:
                for run in para.runs:
                    set_run_font(run, size=10, color=INK, bold=idx == 0)
    set_table_borders(table)

    doc.add_page_break()
    doc.add_heading('章节导航', level=1)
    for heading in headings:
        if heading.startswith('## '):
            p = doc.add_paragraph(style='Normal')
            p.paragraph_format.left_indent = Inches(0.18)
            r = p.add_run(heading[3:])
            set_run_font(r, size=10.5, color=INK)
    doc.add_page_break()


def split_table_row(line):
    raw = line.strip().strip('|')
    return [cell.strip() for cell in raw.split('|')]


def is_separator_row(line):
    cells = split_table_row(line)
    return bool(cells) and all(re.fullmatch(r':?-{3,}:?', c.replace(' ', '')) for c in cells)


def add_markdown_paragraph(doc, text):
    if not text.strip():
        return
    p = doc.add_paragraph(style='Normal')
    p.paragraph_format.first_line_indent = Inches(0.22)
    # Keep inline code visibly distinct without attempting full Markdown rendering.
    parts = re.split(r'(`[^`]+`|\*\*[^*]+\*\*)', text)
    for part in parts:
        if not part:
            continue
        if part.startswith('`') and part.endswith('`'):
            r = p.add_run(part[1:-1])
            set_run_font(r, size=9.5, color=BLUE, font=MONO)
        elif part.startswith('**') and part.endswith('**'):
            r = p.add_run(part[2:-2])
            set_run_font(r, size=10.5, color=INK, bold=True)
        else:
            r = p.add_run(part)
            set_run_font(r)


def add_code_block(doc, lines):
    table = doc.add_table(rows=1, cols=1)
    table.alignment = WD_TABLE_ALIGNMENT.LEFT
    cell = table.cell(0, 0)
    set_cell_shading(cell, 'F7F9FB')
    set_cell_margins(cell, top=100, start=130, bottom=100, end=130)
    p = cell.paragraphs[0]
    p.paragraph_format.space_after = Pt(0)
    for idx, line in enumerate(lines):
        if idx:
            p.add_run().add_break()
        r = p.add_run(line)
        set_run_font(r, size=8.2, color=INK, font=MONO)
    set_table_borders(table, color='D7DEE7')


def add_list_item(doc, text, ordered=False, number=None):
    style = 'List Number' if ordered else 'List Bullet'
    p = doc.add_paragraph(style=style)
    p.paragraph_format.space_after = Pt(2)
    r = p.add_run(text)
    set_run_font(r)


def add_table_from_lines(doc, lines):
    rows = [split_table_row(line) for line in lines if not is_separator_row(line)]
    if not rows:
        return
    col_count = max(len(row) for row in rows)
    rows = [row + [''] * (col_count - len(row)) for row in rows]
    table = doc.add_table(rows=len(rows), cols=col_count)
    table.alignment = WD_TABLE_ALIGNMENT.LEFT
    table.autofit = True
    set_table_borders(table)
    repeat_header(table.rows[0])
    for ridx, row in enumerate(rows):
        prevent_row_split(table.rows[ridx])
        for cidx, value in enumerate(row):
            cell = table.cell(ridx, cidx)
            cell.text = ''
            set_cell_margins(cell, top=55, start=65, bottom=55, end=65)
            cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER
            if ridx == 0:
                set_cell_shading(cell, LIGHT_BLUE)
            elif ridx % 2 == 0:
                set_cell_shading(cell, 'FBFCFD')
            p = cell.paragraphs[0]
            p.paragraph_format.space_after = Pt(0)
            p.paragraph_format.line_spacing = 1.0
            for part in re.split(r'(`[^`]+`)', value):
                if not part:
                    continue
                if part.startswith('`') and part.endswith('`'):
                    r = p.add_run(part[1:-1])
                    set_run_font(r, size=8.0, color=BLUE, font=MONO)
                else:
                    r = p.add_run(part)
                    set_run_font(r, size=8.0, color=INK, bold=ridx == 0)


def render_markdown(doc, text):
    lines = text.splitlines()
    i = 0
    paragraph_buffer = []
    while i < len(lines):
        line = lines[i]
        if line.startswith('```'):
            if paragraph_buffer:
                add_markdown_paragraph(doc, ' '.join(paragraph_buffer))
                paragraph_buffer = []
            code_lines = []
            i += 1
            while i < len(lines) and not lines[i].startswith('```'):
                code_lines.append(lines[i])
                i += 1
            add_code_block(doc, code_lines)
            i += 1
            continue
        if re.match(r'^#{1,6} ', line):
            if paragraph_buffer:
                add_markdown_paragraph(doc, ' '.join(paragraph_buffer))
                paragraph_buffer = []
            level = len(line) - len(line.lstrip('#'))
            level = min(max(level, 1), 3)
            p = doc.add_heading(line[level + 1:].strip(), level=level)
            for run in p.runs:
                set_run_font(run, size={1: 16, 2: 13, 3: 11.5}[level], color=BLUE if level == 1 else INK, bold=True)
            i += 1
            continue
        if line.strip() == '---':
            if paragraph_buffer:
                add_markdown_paragraph(doc, ' '.join(paragraph_buffer))
                paragraph_buffer = []
            p = doc.add_paragraph()
            p.paragraph_format.space_after = Pt(4)
            pPr = p._p.get_or_add_pPr()
            pBdr = OxmlElement('w:pBdr')
            bottom = OxmlElement('w:bottom')
            bottom.set(qn('w:val'), 'single')
            bottom.set(qn('w:sz'), '8')
            bottom.set(qn('w:color'), BLUE)
            pBdr.append(bottom)
            pPr.append(pBdr)
            i += 1
            continue
        if line.startswith('|') and i + 1 < len(lines) and lines[i + 1].startswith('|'):
            if paragraph_buffer:
                add_markdown_paragraph(doc, ' '.join(paragraph_buffer))
                paragraph_buffer = []
            table_lines = [line]
            i += 1
            if i < len(lines) and is_separator_row(lines[i]):
                table_lines.append(lines[i])
                i += 1
            while i < len(lines) and lines[i].startswith('|'):
                table_lines.append(lines[i])
                i += 1
            add_table_from_lines(doc, table_lines)
            continue
        bullet = re.match(r'^\s*[-*] (.+)$', line)
        ordered = re.match(r'^\s*\d+\. (.+)$', line)
        if bullet or ordered:
            if paragraph_buffer:
                add_markdown_paragraph(doc, ' '.join(paragraph_buffer))
                paragraph_buffer = []
            add_list_item(doc, (bullet or ordered).group(1), ordered=bool(ordered))
            i += 1
            continue
        if not line.strip():
            if paragraph_buffer:
                add_markdown_paragraph(doc, ' '.join(paragraph_buffer))
                paragraph_buffer = []
            i += 1
            continue
        paragraph_buffer.append(line.strip())
        i += 1
    if paragraph_buffer:
        add_markdown_paragraph(doc, ' '.join(paragraph_buffer))


def build():
    source_text = SOURCE.read_text(encoding='utf-8')
    headings = [line for line in source_text.splitlines() if line.startswith('## ')]
    doc = Document()
    configure_document(doc)
    doc.core_properties.title = '智能购物商城设计与实现产品需求说明书（完整版）'
    doc.core_properties.subject = 'Spring AI + Elasticsearch + RAG 智能购物商城 PRD'
    doc.core_properties.author = '毕业设计项目组'
    add_title_page(doc, headings)
    render_markdown(doc, source_text)
    doc.save(OUTPUT)
    print(f'Wrote {OUTPUT}')


if __name__ == '__main__':
    build()
