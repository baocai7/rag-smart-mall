# 7.4 黄金集材料的离线元数据检查

`check_golden_materials.py` 检查声明的材料元数据是否满足约定结构和完整度。它不读取问题、答案、qrels 或标注原文，不判断标注内容正确性，也不验证实际资料、真人身份或复核人的现实独立性。

`declarationStatus=COMPLETE` 只表示输入声明满足机械条件。`gate` 和 `formalDatasetReview` 始终是 `NOT_EVALUATED`；`dataAuthenticity` 和 `reviewerIdentity` 始终是 `NOT_VERIFIED`。SHA-256 一致和两个不同 ID 都不能证明真实采集、正确标签、真实第二人或独立复核。

当前演示只使用两条合成元数据和缺项，不生成八十条样本，不把合成材料包装成正式人工黄金集。`origin=SYNTHETIC_METADATA` 永远不能得到 COMPLETE；`DECLARED_HUMAN` 也只是一项待人类核实的声明。

## 使用方式

从仓库根目录运行，路径中的示例名称应替换为实际的新输入和新输出文件名：

```sh
python3 -B backend/tools/retrieval-eval/check_golden_materials.py \
  backend/tools/retrieval-eval/inputs/<材料元数据>.json \
  --output backend/docs/day65/evidence/golden-materials-<新名称>.json
```

退出码 0 表示输入结构可检查并生成报告，允许报告为 INCOMPLETE；退出码 2 表示输入或输出请求被拒绝。退出码不是黄金集、实验或系统 Gate 判断。`-B` 避免生成 Python 字节码缓存。

输入限本工具 `inputs/` 下不超过 1 MiB 的普通 JSON，拒绝文件和父目录符号链接，也拒绝包含 `..` 的路径。输出限 `backend/docs/day65/evidence/` 下新的 `golden-materials-*.json`；父目录须已存在，不覆盖已有文件，不删除输入、输出或测试临时材料。`--output` 可省略，此时只向标准输出打印报告。不读取凭据、环境秘密、任意外部材料，也不连接数据库、模型 provider 或网络。

## 材料结构

顶层字段为 `schemaVersion`、`origin`、`dataset`、`freeze`、`cases`。schemaVersion 为整数 1。材料只包含元数据，声明来源为 `DECLARED_HUMAN` 或 `SYNTHETIC_METADATA`。

| 区域 | 字段与含义 |
| --- | --- |
| dataset | `datasetId`、`version`、`primaryAnnotatorId`、`recordsManifestSha256`。标识与版本属于声明；主标注人 ID 不能当作已核实身份。 |
| freeze | `dataVersion`、`indexVersion`、`chatModelProfile`、`embeddingModelProfile`、`promptVersion`、`parametersSha256`。参数摘要不能替代参数原始记录及真实运行证据。 |
| cases | 最多 80 项；每项有 `caseId`、`stratum`、`recordSha256`、`annotation`、`review`。不放问题、答案、原文或相关性标签。 |

`annotation` 为 null 或包含 `annotatorId`、`annotatedOn` 的对象。`review` 为 null 或包含 `reviewerId`、`reviewedOn`、`recordSha256`、`outcome`、`decisionSha256`、`resolution` 的对象。`outcome` 只允许 `AGREED`、`DISAGREED`、`RESOLVED`。

`resolution` 为 null 或包含 `resolvedOn`、`finalRecordSha256`、`conclusionSha256` 的对象。存在分歧时，人类需实际讨论并记录结论；修改字段、补一个摘要或把 outcome 改名并不构成分歧已经解决的事实。

日期使用真实日历日期的严格 `YYYY-MM-DD` 格式，摘要使用 64 位小写十六进制。ID 与版本等标识字段为 1–128 字符，匹配 `[A-Za-z0-9][A-Za-z0-9_.:-]{0,127}`，不填写姓名或自由文本。caseId 和 recordSha256 均不可重复，不能用同一记录摘要重复充当覆盖。对象字段必须恰好符合白名单；缺字段、未知字段、错误类型、重复 JSON 键、非有限数、尾随 JSON、非法日期或摘要、manifest 不匹配均属于拒绝，不产生正常 INCOMPLETE 报告。

## 八十条分层与复核声明

完整声明需要恰好 80 个唯一 case，分层数量如下。各层复核须覆盖至少该层的 20%，不能只用整体复核总数替代分层覆盖。

| stratum | 目标 case 数 | 至少复核数 |
| --- | ---: | ---: |
| PRODUCT_FACT | 20 | 4 |
| POLICY | 15 | 3 |
| REFUSAL_INJECTION | 15 | 3 |
| MCP_REALTIME | 10 | 2 |
| GUIDE | 20 | 4 |
| 合计 | 80 | 16 |

机械检查要求全部 80 项都声明主标注人完成标注；复核人 ID 需同时不同于 dataset 主标注人和本条 annotatorId。reviewedOn 不得早于 annotatedOn，复核需绑定当前 case 的 `recordSha256`。AGREED 时 resolution 必须为 null；DISAGREED 属于未解决分歧；RESOLVED 必须有 resolution、最终记录摘要等于当前记录摘要，且 `annotatedOn ≤ resolvedOn ≤ reviewedOn`。这意味着最终复核声明应在解决日期当日或之后形成。

缺标注、非主标注人、无标注却有复核、复核 ID 不同条件失败、日期逆序、旧记录复核、未解决分歧、缺少解决记录、解决摘要或日期不匹配，以及不应有的 resolution，都会成为 issue 并使报告 INCOMPLETE。任何已填复核的这些问题都需处理，即使其他样本已经达到该层的最低复核数。没有 review 的项不单独报错，但分层复核不足会报告缺口。

每条 `recordSha256` 指向由材料持有人保留的记录版本；工具不打开该记录。`recordsManifestSha256` 通过库函数 `case_manifest_sha` 绑定按输入顺序排列的 `caseId`、`stratum`、`recordSha256` 对象数组，内部使用 `canonical_sha`：JSON 按键排序、无多余空格、ensure_ascii=True、拒绝 NaN，以 UTF-8 编码计算 SHA-256。数组顺序也是绑定内容；更换记录摘要、分层、case ID 或顺序后必须重新计算 manifest。annotation / review 元数据不在此 manifest 的绑定投影内。摘要只能检查声明彼此一致，不能验证摘要背后的记录确实存在或内容正确。

正常报告另有整个输入对象的 canonical `manifestSha256`、投影的 `caseManifestSha256`、计数、各层覆盖和 `issueCounts`；CLI 还加入输入原始字节的 `inputSha256`。三种摘要绑定对象不同，不能互相替代。

## 人类仍需完成的工作

学生需实际整理和标注分层材料、保存原记录与冻结版本，并由导师或同学实际完成至少相应分层数量的复核。复核人应看到真实材料和标注，独立判断后记录同意、分歧与最终结论。导出元数据时只填写真实完成的事实；不得用虚构 ID、日期或摘要补齐缺项。

没有第二人参与时，保持未复核和 INCOMPLETE，在论文中诚实说明缺少独立复核及其限制。工具不能替代这一步，也不能通过把同一人写成两个不同 ID 消除限制。

此入口不改变 `score_retrieval.py`、原指标定义或其历史输入输出，不计算检索质量，不采集真实资料，不导出数据库，不执行正式模型评测，不启用 P1 MCP 能力。需要后续真实资料或正式实验时，另行确认具体资料、访问、导出与调用范围。
