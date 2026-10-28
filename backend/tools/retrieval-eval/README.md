# 离线检索指标

对应主计划7.4的可复用计算入口。仅Python标准库；不读环境变量/凭据、不连接DB/ES/模型、不执行查询或SQL、不删除文件，不实现B19评测管理API。当前样例是**两个合成样本**，不是正式80条黄金集。

从仓库根目录运行：

```sh
python3 -B -m unittest discover -s backend/tools/retrieval-eval -p test_score_retrieval.py -v
python3 -B backend/tools/retrieval-eval/score_retrieval.py \
  backend/tools/retrieval-eval/inputs/synthetic-source-rankings-final-20261027.json --k 5
```

可选`--output backend/docs/day65/evidence/retrieval-metrics-<新名称>.json`，只允许新建，已有文件拒绝覆盖。输入只接受本工具`inputs/`目录下普通JSON，输入/输出及父目录符号链接拒绝；不接受跨目录路径或导入其他文件。输入最多10MiB、100轮、每轮10000样本、每样本1000命中/期望来源；完整字段白名单、重复JSON键/非有限数/错误类型/尾随JSON均拒绝。退出0表示输入及计算有效，退出2表示拒绝；都不是系统Gate判断。测试新建的临时合成文件保留，不自动清理；`-B`避免生成字节码缓存。

## 数据格式与导出边界

参照`inputs/synthetic-source-rankings-final-20261027.json`。`schemaVersion=1`，四个顶层字段：

| 字段 | 内容 |
| --- | --- |
| dataset | datasetId/version，以及cases：唯一caseId、相关来源relevantSourceIds数组 |
| frozen | dataVersion/indexVersion/chatModelProfile/embeddingModelProfile/promptVersion/parametersSha256/retriever |
| runs | 唯一runId、WARMUP或MEASURED、bindingSha256，以及完整cases |
| schemaVersion | 整数1 |

`retriever`只允许BM25/KNN/RRF之一。每次分别导出一类，不能拼接不同检索器的rank。`parametersSha256`由已冻结参数记录计算，参数应含实际topK、RRF、温度及随机配置；本工具不访问或验证该记录。每轮`bindingSha256`为`{"dataset": dataset, "frozen": frozen}`的UTF-8规范JSON的SHA-256，JSON按键排序、无空格、ensure_ascii=True、拒绝NaN；数组顺序也是绑定内容。可用库函数`canonical_sha`生成。标注或版本变化需新输入及绑定，不能跨轮混合比较。

每轮样本只有caseId/traceId/status/sourceIds/latencyMs，完整覆盖dataset，缺失/多余/重复拒绝；traceId跨全部轮次唯一，不能用同一trace反复充当实验。status只允许SUCCESS/DEPENDENCY_FAILURE，后者sourceIds必须空。latencyMs为0..86400000整数，仅作为导出结构校验，当前工具不汇总延迟分位数。

来源ID是1..18446744073709551615的规范十进制**字符串**，避免JS大整数精度损失。`relevantSourceIds`是明确二元相关性标注，重复拒绝；不接任意graded标签。与`ai_eval_case_source`对接时，导出方需明确选用required_flag=1为本次正例集合，不把required_flag=0自动算成负例真值。没有期望来源的样本使用空数组。

`sourceIds`按`ai_retrieval_hit.rank_no`排序、限定同一trace和retriever_type，顺序就是原始rank；同来源多个分块可以重复。导出方负责连续排名、实际来源ID和当前冻结版本真实性。空source_id且仅product_id的商品候选不能塞进来源评测，应另设商品命中指标；不能跳过排名槽位或混入产品ID。本工具不查询数据库，不校验trace真实性/引用语义/标注人/正式80条分层及20%复核，也不负责导出、采集或调用评测。

## 指标定义

二元相关性，首次出现来源才得分，**保留其原始命中排名**。例如相关来源11/12、命中99/11/11/12，得分来源的排名是2和4，不是去重后的2和3。

- Recall@5：原始前5命中中不同正例来源数/全部标注正例来源数，分母不是min(5,正例数)。
- mrrObserved：本样本第一个相关来源的原始排名倒数；整个输入排名窗口中都没有则0。宏平均后是观测窗口内MRR，不声称完整目录MRR，也不受NDCG的k裁剪。
- NDCG@K：DCG为各原始rank≤k首次正例的`1/log2(rank+1)`之和；IDCG把min(k,全部正例数)个正例理想排在前列。默认k=5，可设1..1000。

无正例标注时三个指标为null，不以空命中推断正确拒答或计满分。SUCCESS有标注但零命中为0。DEPENDENCY_FAILURE的逐例指标null、单列errorRate，不能冒充合法无结果。

每轮同时输出`successfulJudgedMacro`（成功且有标注样本，带judgedSuccessCount）与`serviceAdjustedJudgedMacro`（全部有标注样本，依赖失败计0，带judgedTotalCount），避免静默排除故障美化结果。noResultRateAmongSuccesses分母只含SUCCESS，errorRate分母含全部样本；无成功样本时无结果率null。缺少标注和故障不能从导出中删掉。

WARMUP在前、MEASURED在后；预热不计汇总。正式轮各指标输出中位数/min/max/contributingRuns，null轮不补0且明确贡献轮数。至少1预热+3正式轮仅将repetitionProtocol标SATISFIED，不能证明真实运行顺序、独立性或正式验收。无论数值多高，`gate`和`formalDatasetReview`始终NOT_EVALUATED。

## 目前证据

最终25项工具测试通过：已知公式、重复分块/排名、全正例分母、无证据、故障/全故障、预热/中位数范围、覆盖完整性、重复trace、版本/检索器绑定、严格输入、路径/符号链接与禁止覆盖。首23项通过后补强检索器绑定及2项测试，最终25不计48。

两样本、1预热/3正式的最终CLI样例归档`backend/docs/day65/evidence/retrieval-metrics-synthetic-final-20261027.json`；另一初版样例保留历史，不代表真实业务请求。正式指标仍需经批准导出真实80条数据、独立复核、固定参数及实际运行证据。本工具不改变待批准的Embedding接线或并行B05实现。
