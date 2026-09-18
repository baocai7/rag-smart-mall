# 智能购物商城 Figma 执行状态

## 1. 文件与账户

- 设计系统主文件：<https://www.figma.com/design/oRSF8gHvgc6iiWFlEVpbWF>
- 设计系统 File key：`oRSF8gHvgc6iiWFlEVpbWF`
- 账户：`1449005471@qq.com`
- 计划：`1449005471's team`
- Plan key：`team::1628768407499816855`
- 存储位置：所选计划的个人草稿（Drafts），未指定 `projectId`。
- 计划限制：Drafts 文件数量与单文件 Page 数、MCP 调用额度是不同限制。当前 Starter 文件最多 3 个 Page、变量集合单模式；View 席位的受限 MCP 工具最多 20 次/月。

### 1.1 Drafts 分卷

| 分卷 | 内容归属 | File key | 链接 |
|---|---|---|---|
| `00 设计系统` | Cover、Foundations、Components | `oRSF8gHvgc6iiWFlEVpbWF` | <https://www.figma.com/design/oRSF8gHvgc6iiWFlEVpbWF> |
| `01 商品发现` | C01 首页、C03 搜索、C04 商品详情 | `MT7eRbjK04KrPSieAWYct0` | <https://www.figma.com/design/MT7eRbjK04KrPSieAWYct0> |
| `02 购物结算` | C05 购物车、C06 结算、C07 支付 | `3EztK1kGkoIuJFHQPtJADK` | <https://www.figma.com/design/3EztK1kGkoIuJFHQPtJADK> |
| `03 订单与 AI` | C09 订单、C11 AI 助手、C12 AI 降级 | `kKuHPNWB4pj70z2Z0wV2RX` | <https://www.figma.com/design/kKuHPNWB4pj70z2Z0wV2RX> |
| `04 资产与交接` | Illustrations、Prototype Flows、Handoff | `aruqOaGOCeHk1DsgHYrJtb` | <https://www.figma.com/design/aruqOaGOCeHk1DsgHYrJtb> |

`create_new_file` 已由 Figma 官方文档确认会创建到 Drafts，且不计入常规 MCP 读取额度。后续不得再把所有业务画板塞回单一文件。

注意：新增的 4 个分卷当前是空文件，尚未写入页面或画板。首次尝试通过 `use_figma` 写入 `01 商品发现` 时，Figma 服务器返回 `You've reached the Figma MCP tool call limit`，因此不能把“文件已创建”描述为“设计已完成”。

## 2. 原主文件结构

| Page | ID | Sections |
|---|---|---|
| `00_Design_System` | `0:1` | `00_Cover` `3:4`；`01_Foundations` `3:5`；`02_Components` `3:6` |
| `01_Customer_Screens` | `3:2` | C01 `3:7`；C03 `3:8`；C04 `3:9`；C05 `3:10`；C06 `3:11`；C07 `3:12`；C09 `3:13`；C11 `3:14`；C12 `3:15` |
| `02_Assets_Prototype_Handoff` | `3:3` | `12_Illustrations` `3:16`；`13_Prototype_Flows` `3:17`；`14_Handoff` `3:18` |

## 3. 已完成实体

### 3.1 变量集合

- `Color Primitives`：`VariableCollectionId:4:2`，模式 `Value`：`4:0`
- `Mall Tokens`：`VariableCollectionId:4:3`，模式 `Light`：`4:1`
- 21 个 primitive color token
- 18 个 semantic color token
- 7 个 spacing token
- 4 个 radius token

语义职责已固定：中性 brand、teal AI、coral action、green success、amber warning、red danger。

### 3.2 样式

- 文本样式 11 个：`Display/XL`、`Heading/H1-H3`、`Body/L-M`、`Label/M`、`Caption`、`Price/L-M`、`Status`
- 效果样式 2 个：`Elevation/1`、`Elevation/2`
- 中文字体：`Noto Sans SC`
- 英文和数字字体：`Inter`

### 3.3 画板

- Cover：`6:2`，已完成并通过 1440 x 900 截图检查。
- Foundations：`7:2`，内容已写入；截图调用触发 Starter MCP 限额，尚未完成视觉 QA。

## 4. 准确续作点

额度恢复后的第一步不是重新创建内容，必须按以下顺序继续：

1. 对 Foundations `7:2` 调用 `get_screenshot`，检查文本裁切、间距和色板对比度。
2. 只在发现问题时对 `7:2` 做定向修复；不要重建整个画板。
3. 在设计系统文件的 `02_Components` Section `3:6` 内依次建立 Button、SearchInput、StatusTag、ProductCard，并逐个校验。
4. 在 `04 资产与交接` 分卷中建立首批 `ILL-HERO-01`、`ILL-AI-MASCOT-01`、`ILL-AI-NO-EVIDENCE-01`。
5. 在 `01 商品发现` 分卷创建 C01、C04，在 `03 订单与 AI` 分卷创建 C11，并完成视觉方向检查点。
6. 检查点通过后再扩展 C03、C05、C06、C07、C09、C12 和移动端/平板适配。

所有 `use_figma` 调用必须继续遵守 `figma-use`，建库调用同时遵守 `figma-generate-library`，页面调用同时遵守 `figma-generate-design`。不得并行执行 Figma 写操作。

## 5. 未完成项

- Foundations 视觉 QA
- 基础组件及变体
- 12 类插图资产和许可证清单
- C01/C04/C11 视觉方向检查点
- 其余核心 C 端页面与关键异常态
- Desktop/Tablet/Mobile 响应式画板
- 原型连线、WCAG 对比度、文本溢出和最终 Handoff

当前状态：`FIGMA-BLOCKED-RATE-LIMITED`。设计系统主文件已有 Cover、Foundations、变量和样式；新增的 4 个分卷为空，必须在额度恢复或升级 Figma 计划/席位后才能通过 MCP 写入。设计门禁不得改为批准。
