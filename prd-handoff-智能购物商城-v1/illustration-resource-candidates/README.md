# 现成插画资源候选

本目录用于高保真视觉筛选，不代表已经将第三方素材纳入正式产品资产。正式使用前仍需保存许可证页面快照、下载日期、作者/供应商和使用范围。

## 已下载候选：unDraw

unDraw 的公开 CDN 可直接下载 SVG，适合先做视觉对比。官方许可页：<https://undraw.co/license>。

| 页面语义 | 候选文件 | 原始地址 | 建议 |
|---|---|---|---|
| C07 支付结果 | `undraw/online-transactions.svg` | <https://cdn.undraw.co/illustration/online-transactions_zip5.svg> | 可作为支付凭证/交易状态参考 |
| C03 搜索降级 | `undraw/online-connection.svg` | <https://cdn.undraw.co/illustration/online-connection_ls95.svg> | 仅用于服务故障，不要与无结果复用 |
| C11 AI 助手 | `undraw/ai-context.svg` | <https://cdn.undraw.co/illustration/ai-context_mc3s.svg> | 适合知识/上下文语义 |
| C12 转人工 | `undraw/live-support.svg` | <https://cdn.undraw.co/illustration/live-support_9y6n.svg> | 适合客服节点和恢复路径 |
| C12 无依据 | `undraw/looking-for-answers.svg` | <https://cdn.undraw.co/illustration/looking-for-answers_5p23.svg> | 可替换放大镜/空文档草图 |
| C09 物流 | `undraw/arriving.svg` | <https://cdn.undraw.co/illustration/arriving_3rs3.svg> | 可作为物流到达状态候选 |
| C09 已送达 | `undraw/order-delivered.svg` | <https://cdn.undraw.co/illustration/order-delivered_gy61.svg> | 适合订单完成状态 |
| C05 购物车 | `undraw/online-groceries.svg` | <https://cdn.undraw.co/illustration/online-groceries_z89o.svg> | 需裁切或重组，避免把食品语义带入商城 |

## 站点检索入口

### Storyset / Freepik

- 搜索入口：<https://storyset.com/>
- 推荐关键词：`questions`、`data extraction`、`online shopping`、`customer support`、`delivery`
- 已确认的公开候选：Questions、Data Extraction、Team Work 系列，SVG/PNG 变体较多。
- 许可注意：免费使用通常需要署名，不能直接把素材重新打包或转售。使用前查看 <https://storyset.com/terms>。

### Blush

- 空态分类：<https://blush.design/categories/empty-states>
- 推荐关键词：`empty states`、`shopping`、`support`、`delivery`
- 优点：人物和场景可组合，适合生活化营销页；不建议和 unDraw 混用到同一核心状态系统。
- 许可注意：可修改和商业使用范围取决于具体计划，查看 <https://blush.design/license>。

### DrawKit

- Online Shopping 系列：<https://www.drawkit.com/illustrations/online-shopping-illustrations>
- AI Futurism 系列：<https://www.drawkit.com/illustrations/ai-futurism-illustrations>
- 推荐用法：优先作为 C01 Hero 或 AI 场景的高完成度参考；下载 SVG/PNG 前确认免费/付费套餐和再分发限制。

### ManyPixels

- 图库入口：<https://www.manypixels.co/gallery>
- 推荐关键词：`ecommerce`、`online shopping`、`customer support`、`delivery`、`empty state`
- 推荐用法：可作为空态和服务状态候选；下载后仍需记录具体作品 URL 与当前许可证。

### Icons8 Ouch!

- 图库入口：<https://icons8.com/illustrations>
- 推荐关键词：`shopping`、`payment`、`customer support`、`empty state`
- 推荐用法：适合寻找高完成度的商业插画系列；免费版本通常涉及署名或资源限制，逐项核对许可。

## 统一选稿规则

1. 同一个核心流程尽量只选一个系列，避免人物比例和线条语言混杂。
2. C01 Hero 可选 DrawKit/Blush 的宽场景；C03/C05/C07/C11/C12 优先选同一套状态插画。
3. 插画内不保留价格、库存、订单号和按钮文字，业务事实由页面 UI 渲染。
4. 进入正式资产前，把 `asset_id`、来源 URL、作者、许可版本、下载日期和是否允许修改写入 manifest。

## 已逐张视觉筛选结果（2026-09-05）

### 可作为候选，但需要改色/裁切或去除动态信息

| 文件 | 适合页面 | 判断 |
|---|---|---|
| `storyset/no-data.svg` | C03 搜索无结果 / C05 空态 | 空文件夹语义清楚，构图完整；黄色面积较大，人物和问号略抢焦点，需要改成品牌色并缩小人物 |
| `storyset/logistics.svg` | C09 暂无物流 | 包裹和运输设备语义明确，适合订单辅助态；人物较大，建议裁切成包裹与路线节点 |
| `storyset/address.svg` | C06 地址为空 | 定位语义准确、留白足；人物叙事偏强，适合裁掉人物后作为辅助图 |
| `mixed/undraw-ai-document-analysis.svg` | C11 AI 助手 | 文档与连接节点关系清楚；紫色和抽象脑形需要改色，不能直接代表项目 AI |
| `mixed/undraw-document-review.svg` | C12 无可信依据 | 文档焦点明确；警示卡和问号混入较多，需裁切并避免表达系统故障 |
| `undraw/live-support.svg` | C12 转人工 | 客服沟通语义最清晰；人物和手机比例偏通用，可作为转人工构图参考 |

### 只能作为语义或构图参考，不建议直接进入项目

| 文件 | 原因 |
|---|---|
| `storyset/payment-info.svg` | 含邮箱、密码、卡号、金额和支付按钮等动态/敏感信息 |
| `storyset/online-shopping-rafiki.svg` | 含 `BUY` 按钮和明显人物，不能表达克制的商品发现 |
| `storyset/online-shopping-bro.svg` | 购物网站构图可参考，但仍有通用人物和强绿色背景 |
| `storyset/online-shopping-amico.svg` | 含价格和 `ADD TO BAG`，且紫色面积过大 |
| `storyset/online-shopping-pana.svg` | 含价格、商品 UI 和人物，需重绘后才能用于 Hero |
| `storyset/online-shopping-cuate.svg` | 含价格、卡号、`ADD TO CART` 和购物袋，不能直接使用 |
| `mixed/undraw-monitoring-data.svg` | 更像后台数据看板，不适合 C11 对话助手 |
| `mixed/story-add-to-cart.svg` | 含商品名、卡号、价格和 `ADD TO CART` |
| `mixed/story-add-to-cart-2.svg` | 含评分、价格和 `ADD TO CART` |
| `mixed/story-catalogue.svg` | 含 `CATALOGUE` 文字，场景偏家具目录 |
| `undraw/online-groceries.svg` | 食品购物语义太强，不适合通用商城空购物车 |
| `undraw/looking-for-answers.svg` | 问号放大镜过于夸张，更像泛化疑问插画 |
| `undraw/online-connection.svg` | 连接语义尚可，但人物和紫色系统与项目不一致 |
| `undraw/online-transactions.svg` | 支付语义明确，但卡片构图偏支付流程参考，不适合直接作为三态资产 |
| `undraw/arriving.svg` | 物流到达语义可用，但画面过于通用、人物占比过大 |
| `undraw/order-delivered.svg` | 已送达语义准确，但更适合营销插图，不适合作为订单详情小辅助图 |

### 当前推荐

如果要从现成资源中选一套继续做高保真，我建议优先组合：

1. C03：`storyset/no-data.svg`，改色并裁切人物。
2. C06：`storyset/address.svg`，裁切为定位标记和地址卡片。
3. C09：`storyset/logistics.svg`，裁切包裹与运输设备。
4. C11：`mixed/undraw-ai-document-analysis.svg`，改色后作为文档-智能节点构图参考。
5. C12：`undraw/live-support.svg`，作为转人工参考；无可信依据继续使用原创 `ill-ai-no-evidence.svg`。

这些文件仍是第三方候选，不应在未完成许可证登记前复制到 `mall-web/src/assets/illustrations/` 正式目录。
