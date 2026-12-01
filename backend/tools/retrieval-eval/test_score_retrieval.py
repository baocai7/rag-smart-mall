"""Synthetic in-memory rankings and retained temporary files; no cleanup or network calls."""
# 引入复制合成输入，避免一个测试场景污染其他场景。
import copy
# 引入编解码严格 JSON 数据。
import json
# 引入计算对数折损和有限数值边界。
import math
# 引入使用路径对象约束文件边界。
from pathlib import Path
# 引入在系统临时目录创建独立测试夹具。
import tempfile
# 引入组织测试、子场景和断言。
import unittest

# 引入复用检索评估的输入契约、摘要与指标函数。
from score_retrieval import (InvalidInput, canonical_sha, case_metrics, decode, read_input,
                             save_output, score)


# 构造少量确定性的合成输入，供边界和协议测试复用。
def sample():
    # 准备解析后的输入对象，保存为 data；取值为 {'schemaVersion': 1, 'dataset': {'datasetId': 'synthetic', 'version': 'v1', 'cases': [{'caseId': 'fact', 'relevantSourceIds': ['11', '12']}, {'ca…。
    data = {"schemaVersion": 1,
            "dataset": {"datasetId": "synthetic", "version": "v1", "cases": [
                {"caseId": "fact", "relevantSourceIds": ["11", "12"]},
                {"caseId": "no-evidence", "relevantSourceIds": []}]},
            "frozen": {"dataVersion": "demo-v1", "indexVersion": "index-v1",
                       "chatModelProfile": "synthetic-chat-v1", "embeddingModelProfile": "synthetic-embedding-v1",
                       "promptVersion": "prompt-v1", "parametersSha256": "a" * 64, "retriever": "RRF"}, "runs": []}
    # 准备数据集与配置的绑定摘要，保存为 binding；取值为 canonical_sha({'dataset': data['dataset'], 'frozen': data['frozen']})。
    binding = canonical_sha({"dataset": data["dataset"], "frozen": data["frozen"]})
    # 逐个处理 range(4) 中的 i，分别校验并累计结果。
    for i in range(4):
        # 将 {'runId': 'run-' + str(i), 'phase': 'WARMUP' if i == 0 else 'MEASURED', 'bindingSha256': binding, 'cases': [{'caseId': 'fact', 'traceId': 'trace-… 加入 data['runs']，保留本轮处理结果。
        data["runs"].append({"runId": "run-" + str(i), "phase": "WARMUP" if i == 0 else "MEASURED",
                             "bindingSha256": binding, "cases": [
                                 {"caseId": "fact", "traceId": "trace-" + str(i) + "-fact", "status": "SUCCESS",
                                  "sourceIds": ["99", "11", "11", "12"], "latencyMs": 10},
                                 {"caseId": "no-evidence", "traceId": "trace-" + str(i) + "-none", "status": "SUCCESS",
                                  "sourceIds": [], "latencyMs": 9}]})
    # 返回本次独立构造的少量合成输入，避免测试之间共享可变对象。
    return data


# 集中验证离线检索指标及运行协议。
class RetrievalMetricsTests(unittest.TestCase):
    # 验证固定排序的检索指标与手算结果一致。
    def test_known_ranking_has_hand_calculated_metrics(self):
        # 准备本次检查或被测调用的结果，保存为 result；取值为 case_metrics({'11', '12'}, ['99', '11', '11', '12'], 5)。
        result = case_metrics({"11", "12"}, ["99", "11", "11", "12"], 5)
        # 断言 result['recallAt5'] 与预期 1 相同。
        self.assertEqual(1, result["recallAt5"])
        # 断言 result['mrrObserved'] 与预期 0.5 相同。
        self.assertEqual(0.5, result["mrrObserved"])
        # 准备预期来源或字段集合，保存为 expected；取值为 (1 / math.log2(3) + 1 / math.log2(5)) / (1 + 1 / math.log2(3))。
        expected = (1 / math.log2(3) + 1 / math.log2(5)) / (1 + 1 / math.log2(3))
        # 按浮点容差比较 result['ndcgAtK'] 与手算期望 expected。
        self.assertAlmostEqual(expected, result["ndcgAtK"])

    # 验证重复分块保留原始排名且不会重复计分。
    def test_duplicate_chunks_preserve_original_rank_and_never_double_credit(self):
        # 准备本次检查或被测调用的结果，保存为 result；取值为 case_metrics({'11', '12'}, ['11', '11', '11', '11', '11', '12'], 5)。
        result = case_metrics({"11", "12"}, ["11", "11", "11", "11", "11", "12"], 5)
        # 断言 result['recallAt5'] 与预期 0.5 相同。
        self.assertEqual(0.5, result["recallAt5"])
        # 按浮点容差比较 result['ndcgAtK'] 与手算期望 1 / (1 + 1 / math.log2(3))。
        self.assertAlmostEqual(1 / (1 + 1 / math.log2(3)), result["ndcgAtK"])
        # 断言 result['mrrObserved'] 与预期 1 相同。
        self.assertEqual(1, result["mrrObserved"])

    # 验证空结果和完美排序分别得到零分和满分。
    def test_missing_and_perfect_rankings(self):
        # 断言 case_metrics({'11'}, [], 5) 与预期 {'recallAt5': 0.0, 'mrrObserved': 0.0, 'ndcgAtK': 0.0} 相同。
        self.assertEqual({"recallAt5": 0.0, "mrrObserved": 0.0, "ndcgAtK": 0.0},
                         case_metrics({"11"}, [], 5))
        # 断言 case_metrics({'11', '12'}, ['11', '12'], 5) 与预期 {'recallAt5': 1.0, 'mrrObserved': 1.0, 'ndcgAtK': 1.0} 相同。
        self.assertEqual({"recallAt5": 1.0, "mrrObserved": 1.0, "ndcgAtK": 1.0},
                         case_metrics({"11", "12"}, ["11", "12"], 5))

    # 验证召回率以全部相关来源为分母，不能只用截断范围。
    def test_recall_denominator_is_all_judgments_not_the_cutoff(self):
        # 准备本次检查或被测调用的结果，保存为 result；取值为 case_metrics({str(i) for i in range(1, 11)}, [str(i) for i in range(1, 7)], 3)。
        result = case_metrics({str(i) for i in range(1, 11)}, [str(i) for i in range(1, 7)], 3)
        # 断言 result['recallAt5'] 与预期 0.5 相同。
        self.assertEqual(0.5, result["recallAt5"])
        # 断言 result['ndcgAtK'] 与预期 1 相同。
        self.assertEqual(1, result["ndcgAtK"])

    # 验证MRR 使用实际观察窗口，NDCG 使用各自的 K 截断。
    def test_mrr_is_limited_to_observed_window_and_not_ndcg_cutoff(self):
        # 断言 case_metrics({'11'}, ['99'] * 5 + ['11'], 3)['mrrObserved'] 与预期 1 / 6 相同。
        self.assertEqual(1 / 6, case_metrics({"11"}, ["99"] * 5 + ["11"], 3)["mrrObserved"])
        # 断言 case_metrics({'11'}, ['99'] * 5 + ['11'], 3)['ndcgAtK'] 与预期 0 相同。
        self.assertEqual(0, case_metrics({"11"}, ["99"] * 5 + ["11"], 3)["ndcgAtK"])

    # 验证没有相关性标注时指标应为空，不能记为满分。
    def test_no_expected_evidence_is_undefined_not_a_perfect_retrieval_score(self):
        # 断言 all((value is None for value in case_metrics(set(), [], 5).values())) 满足 assertTrue 的预期。
        self.assertTrue(all(value is None for value in case_metrics(set(), [], 5).values()))
        # 调用 score 检查当前输入，将结果保存在 result 供后续断言。
        result = score(sample())
        # 断言 result['judgedCaseCount'] 与预期 1 相同。
        self.assertEqual(1, result["judgedCaseCount"])
        # 断言 result['runs'][0]['judgedSuccessCount'] 与预期 1 相同。
        self.assertEqual(1, result["runs"][0]["judgedSuccessCount"])
        # 断言 result['runs'][0]['noResultRateAmongSuccesses'] 与预期 0.5 相同。
        self.assertEqual(0.5, result["runs"][0]["noResultRateAmongSuccesses"])
        # 断言 result['formalDatasetReview'] 与预期 'NOT_EVALUATED' 相同。
        self.assertEqual("NOT_EVALUATED", result["formalDatasetReview"])

    # 验证依赖失败单列统计，并降低按服务可用性修正的指标。
    def test_dependency_failure_is_separate_and_reduces_adjusted_scores(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 更新 data['runs'][1]['cases'][0] 中的指定字段：；status='DEPENDENCY_FAILURE', sourceIds=[]。
        data["runs"][1]["cases"][0].update(status="DEPENDENCY_FAILURE", sourceIds=[])
        # 准备当前运行记录，保存为 run；取值为 score(data)['runs'][1]。
        run = score(data)["runs"][1]
        # 断言 run['dependencyFailureCount'] 与预期 1 相同。
        self.assertEqual(1, run["dependencyFailureCount"])
        # 断言 run['errorRate'] 与预期 0.5 相同。
        self.assertEqual(0.5, run["errorRate"])
        # 断言 run['successfulJudgedMacro']['recallAt5'] 满足 assertIsNone 的预期。
        self.assertIsNone(run["successfulJudgedMacro"]["recallAt5"])
        # 断言 run['serviceAdjustedJudgedMacro']['recallAt5'] 与预期 0 相同。
        self.assertEqual(0, run["serviceAdjustedJudgedMacro"]["recallAt5"])
        # 断言 run['noResultRateAmongSuccesses'] 与预期 1 相同。
        self.assertEqual(1, run["noResultRateAmongSuccesses"])
        # 断言 run['cases'][0]['recallAt5'] 满足 assertIsNone 的预期。
        self.assertIsNone(run["cases"][0]["recallAt5"])

    # 验证全部失败时不能伪装成成功空结果或输出 NaN。
    def test_all_failures_do_not_masquerade_as_empty_success_or_nan(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 逐个处理 data['runs'][1]['cases'] 中的 case，分别校验并累计结果。
        for case in data["runs"][1]["cases"]:
            # 更新 case 中的指定字段：；status='DEPENDENCY_FAILURE', sourceIds=[]。
            case.update(status="DEPENDENCY_FAILURE", sourceIds=[])
        # 准备当前运行记录，保存为 run；取值为 score(data)['runs'][1]。
        run = score(data)["runs"][1]
        # 断言 run['successfulEmptyCount'] 与预期 0 相同。
        self.assertEqual(0, run["successfulEmptyCount"])
        # 断言 run['errorRate'] 与预期 1 相同。
        self.assertEqual(1, run["errorRate"])
        # 断言 run['noResultRateAmongSuccesses'] 满足 assertIsNone 的预期。
        self.assertIsNone(run["noResultRateAmongSuccesses"])
        # 调用 json.dumps(score(data))，完成当前输入转换或测试核对。
        json.dumps(score(data), allow_nan=False)

    # 验证预热轮次不参与正式统计，三次测量汇总中位数与范围。
    def test_warmup_excluded_and_three_repetitions_report_median_range(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 准备解析后的输入对象，保存为 data['runs'][0]['cases'][0]['sourceIds']；取值为 []。
        data["runs"][0]["cases"][0]["sourceIds"] = []
        # 准备解析后的输入对象，保存为 data['runs'][1]['cases'][0]['sourceIds']；取值为 []。
        data["runs"][1]["cases"][0]["sourceIds"] = []
        # 准备解析后的输入对象，保存为 data['runs'][2]['cases'][0]['sourceIds']；取值为 ['11']。
        data["runs"][2]["cases"][0]["sourceIds"] = ["11"]
        # 调用 score 检查当前输入，将结果保存在 result 供后续断言。
        result = score(data)
        # 断言 result['repetitionProtocol'] 与预期 'SATISFIED' 相同。
        self.assertEqual("SATISFIED", result["repetitionProtocol"])
        # 断言 result['aggregateMeasured']['successfulJudgedMacro']['recallAt5'] 与预期 {'contributingRuns': 3, 'median': 0.5, 'min': 0.0, 'max': 1.0} 相同。
        self.assertEqual({"contributingRuns": 3, "median": 0.5, "min": 0.0, "max": 1.0},
                         result["aggregateMeasured"]["successfulJudgedMacro"]["recallAt5"])
        # 断言 result['gate'] 与预期 'NOT_EVALUATED' 相同。
        self.assertEqual("NOT_EVALUATED", result["gate"])

    # 验证重复测量不足时不能宣称运行协议满足。
    def test_insufficient_repetitions_never_claim_formal_protocol_completion(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 准备解析后的输入对象，保存为 data['runs']；取值为 data['runs'][:2]。
        data["runs"] = data["runs"][:2]
        # 断言 score(data)['repetitionProtocol'] 与预期 'INSUFFICIENT_RUNS' 相同。
        self.assertEqual("INSUFFICIENT_RUNS", score(data)["repetitionProtocol"])
        # 准备解析后的输入对象，保存为 data['runs']；取值为 data['runs'][:1]。
        data["runs"] = data["runs"][:1]
        # 断言 score(data)['aggregateMeasured']['errorRate']['contributingRuns'] 与预期 0 相同。
        self.assertEqual(0, score(data)["aggregateMeasured"]["errorRate"]["contributingRuns"])

    # 验证缺失、额外和重复用例都会破坏完整覆盖。
    def test_missing_extra_or_repeated_cases_rejected(self):
        # 逐个处理 (lambda rows: rows.pop(), lambda rows: rows.append(copy.deepcopy(rows[0])), lambda rows: rows[0].update(caseId='unexpected')) 中的 mutation，分别校验并累计结果。
        for mutation in (lambda rows: rows.pop(), lambda rows: rows.append(copy.deepcopy(rows[0])),
                         lambda rows: rows[0].update(caseId="unexpected")):
            # 创建独立合成输入 data，使当前测试可单独修改。
            data = sample()
            # 对合成输入施加当前异常变体，验证检查器会拒绝它。
            mutation(data["runs"][0]["cases"])
            # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaisesRegex(InvalidInput, 'CASE_COVERAGE_MISMATCH')。
            with self.assertRaisesRegex(InvalidInput, "CASE_COVERAGE_MISMATCH"):
                # 校验冻结配置、运行和用例覆盖，分开统计成功检索与依赖失败，再汇总正式测量轮次。本次参数为 data。
                score(data)

    # 验证重复运行 ID 或追踪 ID 不能膨胀重复实验次数。
    def test_reused_runs_or_traces_cannot_inflate_repetitions(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 准备解析后的输入对象，保存为 data['runs'][1]['runId']；取值为 data['runs'][0]['runId']。
        data["runs"][1]["runId"] = data["runs"][0]["runId"]
        # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaisesRegex(InvalidInput, 'DUPLICATE_RUN')。
        with self.assertRaisesRegex(InvalidInput, "DUPLICATE_RUN"):
            # 校验冻结配置、运行和用例覆盖，分开统计成功检索与依赖失败，再汇总正式测量轮次。本次参数为 data。
            score(data)
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 准备解析后的输入对象，保存为 data['runs'][1]['cases'][0]['traceId']；取值为 data['runs'][0]['cases'][0]['traceId']。
        data["runs"][1]["cases"][0]["traceId"] = data["runs"][0]["cases"][0]["traceId"]
        # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaisesRegex(InvalidInput, 'REUSED_TRACE')。
        with self.assertRaisesRegex(InvalidInput, "REUSED_TRACE"):
            # 校验冻结配置、运行和用例覆盖，分开统计成功检索与依赖失败，再汇总正式测量轮次。本次参数为 data。
            score(data)

    # 验证冻结配置、数据集和相关来源变化必须使摘要绑定失效。
    def test_frozen_parameters_dataset_or_expected_sources_cannot_silently_drift(self):
        # 逐个处理 (lambda data: data['frozen'].update(indexVersion='index-v2'), lambda data: data['dataset'].update(version='v2'), lambda data: data['dataset']['ca… 中的 mutation，分别校验并累计结果。
        for mutation in (lambda data: data["frozen"].update(indexVersion="index-v2"),
                         lambda data: data["dataset"].update(version="v2"),
                         lambda data: data["dataset"]["cases"][0].update(relevantSourceIds=["13"])):
            # 创建独立合成输入 data，使当前测试可单独修改。
            data = sample()
            # 对合成输入施加当前异常变体，验证检查器会拒绝它。
            mutation(data)
            # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaisesRegex(InvalidInput, 'BINDING_MISMATCH')。
            with self.assertRaisesRegex(InvalidInput, "BINDING_MISMATCH"):
                # 校验冻结配置、运行和用例覆盖，分开统计成功检索与依赖失败，再汇总正式测量轮次。本次参数为 data。
                score(data)

    # 验证正式测量开始后不能再插入预热轮次。
    def test_late_warmup_is_rejected(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 准备解析后的输入对象，保存为 data['runs'][2]['phase']；取值为 'WARMUP'。
        data["runs"][2]["phase"] = "WARMUP"
        # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaisesRegex(InvalidInput, 'LATE_WARMUP')。
        with self.assertRaisesRegex(InvalidInput, "LATE_WARMUP"):
            # 校验冻结配置、运行和用例覆盖，分开统计成功检索与依赖失败，再汇总正式测量轮次。本次参数为 data。
            score(data)

    # 验证单次输入只允许冻结的一个检索器，不能混合或偷偷更换。
    def test_single_retriever_is_frozen_and_mixed_or_changed_retriever_rejected(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 准备解析后的输入对象，保存为 data['frozen']['retriever']；取值为 'BM25+KNN'。
        data["frozen"]["retriever"] = "BM25+KNN"
        # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaisesRegex(InvalidInput, 'INVALID_RETRIEVER')。
        with self.assertRaisesRegex(InvalidInput, "INVALID_RETRIEVER"):
            # 校验冻结配置、运行和用例覆盖，分开统计成功检索与依赖失败，再汇总正式测量轮次。本次参数为 data。
            score(data)
        # 准备解析后的输入对象，保存为 data['frozen']['retriever']；取值为 'BM25'。
        data["frozen"]["retriever"] = "BM25"
        # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaisesRegex(InvalidInput, 'BINDING_MISMATCH')。
        with self.assertRaisesRegex(InvalidInput, "BINDING_MISMATCH"):
            # 校验冻结配置、运行和用例覆盖，分开统计成功检索与依赖失败，再汇总正式测量轮次。本次参数为 data。
            score(data)

    # 验证重复数据集用例不能扩大相关性标注分母。
    def test_duplicate_dataset_cases_cannot_inflate_judgment_denominators(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 将 copy.deepcopy(data['dataset']['cases'][0]) 加入 data['dataset']['cases']，保留本轮处理结果。
        data["dataset"]["cases"].append(copy.deepcopy(data["dataset"]["cases"][0]))
        # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaisesRegex(InvalidInput, 'DUPLICATE_CASE')。
        with self.assertRaisesRegex(InvalidInput, "DUPLICATE_CASE"):
            # 校验冻结配置、运行和用例覆盖，分开统计成功检索与依赖失败，再汇总正式测量轮次。本次参数为 data。
            score(data)

    # 验证失败记录不能携带命中结果，也不接受未知状态。
    def test_failure_with_hits_and_unknown_status_are_rejected(self):
        # 逐个处理 ('DEPENDENCY_FAILURE', 'TIMEOUT', '') 中的 status，分别校验并累计结果。
        for status in ("DEPENDENCY_FAILURE", "TIMEOUT", ""):
            # 创建独立合成输入 data，使当前测试可单独修改。
            data = sample()
            # 准备解析后的输入对象，保存为 data['runs'][0]['cases'][0]['status']；取值为 status。
            data["runs"][0]["cases"][0]["status"] = status
            # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
            with self.assertRaises(InvalidInput):
                # 校验冻结配置、运行和用例覆盖，分开统计成功检索与依赖失败，再汇总正式测量轮次。本次参数为 data。
                score(data)

    # 验证来源 ID 必须规范且相关性标注不能重复。
    def test_noncanonical_source_ids_and_duplicate_judgments_are_rejected(self):
        # 逐个处理 (11, True, '01', '0', '18446744073709551616', '11\n') 中的 value，分别校验并累计结果。
        for value in (11, True, "01", "0", "18446744073709551616", "11\n"):
            # 创建独立合成输入 data，使当前测试可单独修改。
            data = sample()
            # 准备解析后的输入对象，保存为 data['runs'][0]['cases'][0]['sourceIds']；取值为 [value]。
            data["runs"][0]["cases"][0]["sourceIds"] = [value]
            # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaisesRegex(InvalidInput, 'INVALID_SOURCE_ID')。
            with self.assertRaisesRegex(InvalidInput, "INVALID_SOURCE_ID"):
                # 校验冻结配置、运行和用例覆盖，分开统计成功检索与依赖失败，再汇总正式测量轮次。本次参数为 data。
                score(data)
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 准备解析后的输入对象，保存为 data['dataset']['cases'][0]['relevantSourceIds']；取值为 ['11', '11']。
        data["dataset"]["cases"][0]["relevantSourceIds"] = ["11", "11"]
        # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaisesRegex(InvalidInput, 'DUPLICATE_JUDGMENT')。
        with self.assertRaisesRegex(InvalidInput, "DUPLICATE_JUDGMENT"):
            # 校验冻结配置、运行和用例覆盖，分开统计成功检索与依赖失败，再汇总正式测量轮次。本次参数为 data。
            score(data)

    # 验证拒绝未知或缺失字段以及冒充整数的布尔值。
    def test_unknown_fields_missing_fields_and_boolean_integers_are_rejected(self):
        # 设置 mutations；取值为 [lambda d: d.update(schemaVersion=True), lambda d: d.update(secret='not-accepted'), lambda d: d['frozen'].pop('promptVersion'), lambda d: d['runs…。
        mutations = [lambda d: d.update(schemaVersion=True), lambda d: d.update(secret="not-accepted"),
                     lambda d: d["frozen"].pop("promptVersion"),
                     lambda d: d["runs"][0]["cases"][0].update(latencyMs=True),
                     lambda d: d["runs"][0]["cases"][0].update(latencyMs=-1)]
        # 逐个处理 mutations 中的 mutation，分别校验并累计结果。
        for mutation in mutations:
            # 创建独立合成输入 data，使当前测试可单独修改。
            data = sample()
            # 对合成输入施加当前异常变体，验证检查器会拒绝它。
            mutation(data)
            # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
            with self.assertRaises(InvalidInput):
                # 校验冻结配置、运行和用例覆盖，分开统计成功检索与依赖失败，再汇总正式测量轮次。本次参数为 data。
                score(data)
        # 逐个处理 (True, 0, 1001, 5.5) 中的 k，分别校验并累计结果。
        for k in (True, 0, 1001, 5.5):
            # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
            with self.assertRaises(InvalidInput):
                # 校验冻结配置、运行和用例覆盖，分开统计成功检索与依赖失败，再汇总正式测量轮次。本次参数为 sample(), k。
                score(sample(), k)

    # 验证拒绝重复键、非有限数、尾随内容、错误格式及超大 JSON。
    def test_duplicate_json_nonfinite_trailing_malformed_and_oversize_rejected(self):
        # 逐个处理 (b'{"schemaVersion":1,"schemaVersion":1}', b'{"a":NaN}', b'{"a":Infinity}', b'{}{}', b'\xff', b'[' * 2000, b' ' * (10 * 1024 * 1024 + 1)) 中的 raw，分别校验并累计结果。
        for raw in (b'{"schemaVersion":1,"schemaVersion":1}', b'{"a":NaN}', b'{"a":Infinity}',
                    b'{}{}', b'\xff', b'[' * 2000, b' ' * (10 * 1024 * 1024 + 1)):
            # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
            with self.assertRaises(InvalidInput):
                # 在大小限制内严格解析 JSON，统一收敛非法编码、重复键和格式错误。本次参数为 raw。
                decode(raw)

    # 验证同一批用例调换顺序不影响宏平均指标。
    def test_case_order_does_not_affect_macro_scores(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 调用 score 检查当前输入，将结果保存在 before 供后续断言。
        before = score(data)
        # 逐个处理 data['runs'] 中的 run，分别校验并累计结果。
        for run in data["runs"]:
            # 调用 run['cases'].reverse()，完成当前输入转换或测试核对。
            run["cases"].reverse()
        # 断言 score(data)['aggregateMeasured'] 与预期 before['aggregateMeasured'] 相同。
        self.assertEqual(before["aggregateMeasured"], score(data)["aggregateMeasured"])


# 集中验证检索输入与报告的文件边界。
class RetainedFileTests(unittest.TestCase):
    # 为每个测试创建独立临时目录及合成文件；夹具保留在临时目录中。
    def setUp(self):
        # 设置 self.root；取值为 Path(tempfile.mkdtemp(prefix='retrieval-metrics-test-')).resolve()。
        self.root = Path(tempfile.mkdtemp(prefix="retrieval-metrics-test-")).resolve()
        # 设置 self.inputs；取值为 self.root / 'backend/tools/retrieval-eval/inputs'。
        self.inputs = self.root / "backend/tools/retrieval-eval/inputs"
        # 设置 self.outputs；取值为 self.root / 'backend/docs/day65/evidence'。
        self.outputs = self.root / "backend/docs/day65/evidence"
        # 创建夹具目录 self.inputs，供后续文件边界检查使用。
        self.inputs.mkdir(parents=True)
        # 创建夹具目录 self.outputs，供后续文件边界检查使用。
        self.outputs.mkdir(parents=True)

    # 验证普通输入可以读取，输出只能独占新建。
    def test_ordinary_input_and_exclusive_output(self):
        # 准备经过限制的文件路径，保存为 path；取值为 self.inputs / 'sample.json'。
        path = self.inputs / "sample.json"
        # 向合成夹具 path 写入测试内容。
        path.write_text(json.dumps(sample()), encoding="utf-8")
        # 准备有大小限制的原始输入字节、解析后的输入对象，保存为 (raw, data)；取值为 read_input(self.root, path)。
        raw, data = read_input(self.root, path)
        # 断言 data 与预期 sample() 相同。
        self.assertEqual(sample(), data)
        # 断言 len(raw) 大于 0。
        self.assertGreater(len(raw), 0)
        # 设置 output；取值为 self.outputs / 'retrieval-metrics-synthetic.json'。
        output = self.outputs / "retrieval-metrics-synthetic.json"
        # 在允许的证据目录独占创建新报告，避免覆盖已有证据。本次参数为 self.root, output, score(data)。
        save_output(self.root, output, score(data))
        # 设置 original；取值为 output.read_bytes()。
        original = output.read_bytes()
        # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(FileExistsError)。
        with self.assertRaises(FileExistsError):
            # 在允许的证据目录独占创建新报告，避免覆盖已有证据。本次参数为 self.root, output, {'replacement': True}。
            save_output(self.root, output, {"replacement": True})
        # 断言 output.read_bytes() 与预期 original 相同。
        self.assertEqual(original, output.read_bytes())

    # 验证路径校验阻止认证文件读取和输入目录越界。
    def test_paths_cannot_read_auth_files_or_escape_inputs(self):
        # 逐个处理 (self.root / '.env', self.inputs / '../outside.json', self.root / 'backend/.aws/credentials.json', self.outputs / 'evidence.json') 中的 path，分别校验并累计结果。
        for path in (self.root / ".env", self.inputs / "../outside.json",
                     self.root / "backend/.aws/credentials.json", self.outputs / "evidence.json"):
            # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
            with self.assertRaises(InvalidInput):
                # 从允许的输入目录有界读取文件，再按当前工具的 JSON 契约解析。本次参数为 self.root, path。
                read_input(self.root, path)

    # 验证输入本身及父目录中的符号链接均被拒绝。
    def test_input_symlink_and_parent_symlink_rejected(self):
        # 设置 real；取值为 self.inputs / 'real.json'。
        real = self.inputs / "real.json"
        # 向合成夹具 real 写入测试内容。
        real.write_text("{}")
        # 设置 alias；取值为 self.inputs / 'alias.json'。
        alias = self.inputs / "alias.json"
        # 在临时夹具中创建符号链接，验证被测路径检查会拒绝链接。
        alias.symlink_to(real)
        # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaisesRegex(InvalidInput, 'SYMLINK_PATH')。
        with self.assertRaisesRegex(InvalidInput, "SYMLINK_PATH"):
            # 从允许的输入目录有界读取文件，再按当前工具的 JSON 契约解析。本次参数为 self.root, alias。
            read_input(self.root, alias)
        # 准备经过检查的父目录描述符，保存为 parent；取值为 self.inputs / 'parent'。
        parent = self.inputs / "parent"
        # 在临时夹具中创建符号链接，验证被测路径检查会拒绝链接。
        parent.symlink_to(self.inputs, target_is_directory=True)
        # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaisesRegex(InvalidInput, 'SYMLINK_PATH')。
        with self.assertRaisesRegex(InvalidInput, "SYMLINK_PATH"):
            # 从允许的输入目录有界读取文件，再按当前工具的 JSON 契约解析。本次参数为 self.root, parent / 'real.json'。
            read_input(self.root, parent / "real.json")

    # 验证输出目录、名称与链接边界均受检查。
    def test_output_boundary_name_and_symlink_rejected(self):
        # 设置 real；取值为 self.outputs / 'retrieval-metrics-real.json'。
        real = self.outputs / "retrieval-metrics-real.json"
        # 向合成夹具 real 写入测试内容。
        real.write_text("{}")
        # 设置 alias；取值为 self.outputs / 'retrieval-metrics-alias.json'。
        alias = self.outputs / "retrieval-metrics-alias.json"
        # 在临时夹具中创建符号链接，验证被测路径检查会拒绝链接。
        alias.symlink_to(real)
        # 逐个处理 (self.inputs / 'retrieval-metrics-out.json', self.outputs / 'old-manifest.json', alias) 中的 path，分别校验并累计结果。
        for path in (self.inputs / "retrieval-metrics-out.json", self.outputs / "old-manifest.json", alias):
            # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
            with self.assertRaises(InvalidInput):
                # 在允许的证据目录独占创建新报告，避免覆盖已有证据。本次参数为 self.root, path, {}。
                save_output(self.root, path, {})
        # 断言 real.read_text() 与预期 '{}' 相同。
        self.assertEqual("{}", real.read_text())


# 仅在命令行直接执行文件时进入主流程，作为模块导入时不启动。
if __name__ == "__main__":
    # 直接运行此文件时启动 unittest 测试入口。
    unittest.main()
