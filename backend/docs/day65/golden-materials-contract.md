# 7.4 黄金集材料元数据检查契约

本切片提供离线 `backend/tools/retrieval-eval/check_golden_materials.py`，检查材料声明的结构、分层数量、主标注完成度、复核覆盖及摘要绑定。它是正式八十条黄金集准备中的材料检查入口，不是标注器、真实性鉴定、独立复核或实验 Gate。

工具文档为 `backend/tools/retrieval-eval/GOLDEN_MATERIALS.md`。本切片不修改 `score_retrieval.py`、其历史测试结果、指标定义、旧样例及旧输出；材料完整度与来源级 Recall/MRR/NDCG 仍是不同问题。

## 可检查的声明

顶层字段为 schemaVersion、origin、dataset、freeze 和 cases。schemaVersion=1，origin 为 `DECLARED_HUMAN` 或 `SYNTHETIC_METADATA`。dataset 声明 datasetId、version、primaryAnnotatorId 和 recordsManifestSha256；freeze 声明包括 dataVersion、indexVersion、chatModelProfile、embeddingModelProfile、promptVersion 和 parametersSha256。

cases 最多 80 项，每项只携带 caseId、stratum、recordSha256、annotation 及 review。annotation 可空，非空时声明 annotatorId / annotatedOn。review 可空，非空时声明 reviewerId / reviewedOn / recordSha256 / outcome / decisionSha256 / resolution；outcome 只允许 AGREED、DISAGREED、RESOLVED。resolution 可空，非空时声明 resolvedOn / finalRecordSha256 / conclusionSha256。

完整声明要求全部八十条由声明的主标注人完成标注，并按 PRODUCT_FACT / POLICY / REFUSAL_INJECTION / MCP_REALTIME / GUIDE 分别达到 20 / 15 / 15 / 10 / 20 条。各层至少复核 4 / 3 / 3 / 2 / 4 条，共至少 16 条。复核人声明 ID 需同时不同于主标注人和该条 annotatorId，reviewedOn 不早于 annotatedOn，并绑定当前记录摘要。RESOLVED 需有解决记录且 `annotatedOn ≤ resolvedOn ≤ reviewedOn`；AGREED 不应有 resolution。未解决分歧和所有其他已填记录问题均形成 issue，不能用其他样本达到数量下限来掩盖。

`case_manifest_sha` 使用 `canonical_sha` 绑定按原数组顺序投影的 caseId / stratum / recordSha256 对象数组；规范 JSON 按键排序、无多余空格、ensure_ascii=True，以 UTF-8 计算摘要。记录、分层、ID 或顺序变化需重算 manifest；annotation / review 不属于此投影。review 的 recordSha256 也必须与当前 case 一致，已解决分歧的 finalRecordSha256 需绑定当前最终记录。报告还分别提供全输入对象 canonical 摘要和 CLI 输入原始字节摘要。字段相符只能证明元数据内部满足机械条件，不证明真实记录内容、真实人类活动或正确标注。

## 状态不代替人工判断

报告的 declarationStatus 只允许 COMPLETE / INCOMPLETE。COMPLETE 限于输入声明满足所有机械完整度条件，不能解释为人工黄金集已验收。SYNTHETIC_METADATA 永远不能得到 COMPLETE；DECLARED_HUMAN 也不是工具已验证的人类事实。

所有报告固定输出 `gate=NOT_EVALUATED`、`formalDatasetReview=NOT_EVALUATED`、`dataAuthenticity=NOT_VERIFIED` 和 `reviewerIdentity=NOT_VERIFIED`。不同 ID 不等于独立真人，日期不等于实际完成，摘要不等于资料真实存在或内容正确，已填结论不等于真实分歧已由人类解决。

导师或同学仍需实际看到材料、独立复核相应分层样本并处理分歧。学生需保留可追溯的原记录、版本、标注与结论。没有第二人参与时，不虚构身份或补写已复核，应保持未完成并在论文中诚实说明缺少独立复核这一限制。

## 文件与执行范围

CLI 从仓库根目录使用 `python3 -B backend/tools/retrieval-eval/check_golden_materials.py backend/tools/retrieval-eval/inputs/<材料>.json --output backend/docs/day65/evidence/golden-materials-<新名称>.json`。输入仅限工具 inputs 下不超过 1 MiB 的普通 JSON，拒绝文件及父目录符号链接和 `..` 路径；输出只允许 day65/evidence 下新的 `golden-materials-*.json`，父目录须已存在，不覆盖、不删除。省略 --output 时只打印报告。新测试临时材料保留。

退出码 0 表示结构可检查，包括合法但 INCOMPLETE 的材料；退出码 2 表示输入或输出请求被拒绝。结构错误、重复 ID / 记录摘要、不合法日期或摘要、manifest 不匹配属于拒绝，数量或复核声明不足形成 INCOMPLETE。两者均不是正式数据集或系统 Gate 结果。

本次 CLI 演示范围只有两条合成元数据和缺项，不生成八十条样本。本文已按当前工具源码核对字段、日期顺序、摘要及状态语义，不预报测试通过数或 CLI 执行结果；实际运行证据由主任务完成后记录。

工具不接受 qrels、问题或答案原文，不读取真实资料，不验证真人身份或现实独立性，不连接 DB / ES / provider / 网络，不执行采集、导出、检索或模型评测，不启用 P1。正式材料与人类最终复核仍待真实完成，当前工具和合成演示不能补足这些事实。
