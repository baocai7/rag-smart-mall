#!/usr/bin/env python3
"""Offline source-level retrieval metrics; never executes a query or decides a system gate."""
# 引入解析命令行参数。
import argparse
# 引入计算 SHA-256 摘要。
import hashlib
# 引入编解码严格 JSON 数据。
import json
# 引入计算对数折损和有限数值边界。
import math
# 引入使用路径对象约束文件边界。
from pathlib import Path
# 引入执行字段和文件名的格式校验。
import re
# 引入计算宏平均与中位数。
import statistics


# 设置 MAX_BYTES；取值为 10 * 1024 * 1024。
MAX_BYTES = 10 * 1024 * 1024
# 设置 FREEZE_FIELDS；取值为 {'dataVersion', 'indexVersion', 'chatModelProfile', 'embeddingModelProfile', 'promptVersion', 'parametersSha256', 'retriever'}。
FREEZE_FIELDS = {"dataVersion", "indexVersion", "chatModelProfile", "embeddingModelProfile",
                 "promptVersion", "parametersSha256", "retriever"}
# 设置 METRICS；取值为 ('recallAt5', 'mrrObserved', 'ndcgAtK')。
METRICS = ("recallAt5", "mrrObserved", "ndcgAtK")


# 以受控错误码表示无效输入，避免异常携带原始材料内容。
class InvalidInput(ValueError):
    """Fixed diagnostic codes only: never echo untrusted input or file content."""


# 统一检查输入约束；不满足时只抛固定错误码，不回显输入内容。
def require(condition, code):
    # 当 not condition 时处理此分支，具体结果由下面的语句确定。
    if not condition:
        # 抛出 InvalidInput(code)，拒绝当前非法输入或结束命令行入口。
        raise InvalidInput(code)


# 要求对象字段集合与契约完全一致，拒绝未知字段和缺失字段。
def fields(value, expected):
    # 校验对象的字段集合必须与当前契约完全一致；不满足时报告 'INVALID_FIELDS'。
    require(type(value) is dict and set(value) == expected, "INVALID_FIELDS")


# 只接受长度受限、符合字符白名单的标识符。
def token(value):
    # 校验标识符必须满足字符白名单和长度限制；不满足时报告 'INVALID_IDENTIFIER'。
    require(type(value) is str and re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9_.:-]{0,127}", value),
            "INVALID_IDENTIFIER")
    # 返回已通过白名单校验的标识符，供后续对象关联使用。
    return value


# 校验规范的正十进制来源 ID，最大允许无符号 64 位整数。
def source_id(value):
    # 校验来源 ID 必须是规范正十进制且不超过无符号 64 位范围；不满足时报告 'INVALID_SOURCE_ID'。
    require(type(value) is str and re.fullmatch(r"[1-9][0-9]{0,19}", value)
            and int(value) <= 18446744073709551615, "INVALID_SOURCE_ID")
    # 返回已通过规范校验的来源 ID，保持其十进制字符串形式。
    return value


# 校验数组类型、最大长度及可选的非空要求。
def sequence(value, maximum, nonempty=False):
    # 校验输入必须为长度受限的数组，并满足当前非空要求；不满足时报告 'INVALID_ARRAY'。
    require(type(value) is list and len(value) <= maximum and (value or not nonempty),
            "INVALID_ARRAY")
    # 返回已校验的数组，供调用方逐项检查元素。
    return value


# 要求真正的整数且在闭区间内，避免把布尔值当成整数。
def integer(value, low, high):
    # 校验数值必须是真正的整数且在指定闭区间内；不满足时报告 'INVALID_INTEGER'。
    require(type(value) is int and low <= value <= high, "INVALID_INTEGER")


# 构造 JSON 对象时拒绝重复键，避免后值悄悄覆盖前值。
def unique_object(pairs):
    # 准备本次检查或被测调用的结果，保存为 result；取值为 {}。
    result = {}
    # 逐个处理 pairs 中的 (key, value)，分别校验并累计结果。
    for key, value in pairs:
        # 校验同一 JSON 对象不能重复声明键；不满足时报告 'DUPLICATE_JSON_KEY'。
        require(key not in result, "DUPLICATE_JSON_KEY")
        # 准备本次检查或被测调用的结果，保存为 result[key]；取值为 value。
        result[key] = value
    # 返回不含重复键的 JSON 对象。
    return result


# 拒绝 JSON 中非标准的 NaN、Infinity 等数值常量。
def reject_constant(_):
    # 抛出 InvalidInput('NONFINITE_JSON_NUMBER')，拒绝当前非法输入或结束命令行入口。
    raise InvalidInput("NONFINITE_JSON_NUMBER")


# 在大小限制内严格解析 JSON，统一收敛非法编码、重复键和格式错误。
def decode(raw):
    # 校验输入字节数不能超过当前工具上限；不满足时报告 'INPUT_TOO_LARGE'。
    require(len(raw) <= MAX_BYTES, "INPUT_TOO_LARGE")
    # 捕获本段可能出现的解析或文件异常，在下方转成受控诊断或释放资源。
    try:
        # 返回通过当前严格解析规则检查的 JSON 数据。
        return json.loads(raw, object_pairs_hook=unique_object, parse_constant=reject_constant)
    except (UnicodeError, json.JSONDecodeError, RecursionError):
        # 抛出 InvalidInput('INVALID_JSON')，拒绝当前非法输入或结束命令行入口。
        raise InvalidInput("INVALID_JSON") from None


# 将数据按固定键顺序和紧凑格式编码，再计算 SHA-256 绑定摘要。
def canonical_sha(value):
    # 返回规范编码内容的十六进制 SHA-256 摘要。
    return hashlib.sha256(json.dumps(value, sort_keys=True, separators=(",", ":"),
                                     ensure_ascii=True, allow_nan=False).encode()).hexdigest()


# 按来源首次出现的原始名次计算 Recall@5、观测窗口内 MRR 和 NDCG@K；重复分块不重复得分。
def case_metrics(relevant, hits, k):
    """First occurrence earns credit at its ORIGINAL rank, even across duplicate chunks."""
    # 当 not relevant 时处理此分支，具体结果由下面的语句确定。
    if not relevant:
        # 相关来源为空时返回三个空指标；否则返回 Recall@5、首次命中倒数排名和 K 范围内的 NDCG。
        return {name: None for name in METRICS}
    # 准备已经出现的标识集合，保存为 seen；取值为 set()。
    seen = set()
    # 准备首次命中的相关来源原始名次，保存为 relevant_ranks；取值为 []。
    relevant_ranks = []
    # 逐个处理 enumerate(hits, 1) 中的 (rank, identifier)，分别校验并累计结果。
    for rank, identifier in enumerate(hits, 1):
        # 当 identifier in relevant and identifier not in seen 时处理此分支，具体结果由下面的语句确定。
        if identifier in relevant and identifier not in seen:
            # 将 rank 加入 relevant_ranks，保留本轮处理结果。
            relevant_ranks.append(rank)
        # 把 identifier 加入 seen，用于后续去重检查。
        seen.add(identifier)
    # 准备理想排序的折损增益，保存为 ideal；取值为 sum((1 / math.log2(rank + 1) for rank in range(1, min(k, len(relevant)) + 1)))。
    ideal = sum(1 / math.log2(rank + 1) for rank in range(1, min(k, len(relevant)) + 1))
    # 相关来源为空时返回三个空指标；否则返回 Recall@5、首次命中倒数排名和 K 范围内的 NDCG。
    return {"recallAt5": sum(rank <= 5 for rank in relevant_ranks) / len(relevant),
            "mrrObserved": 1 / relevant_ranks[0] if relevant_ranks else 0.0,
            "ndcgAtK": sum(1 / math.log2(rank + 1) for rank in relevant_ranks if rank <= k) / ideal}


# 按指标计算有标注样本的宏平均；没有样本时返回空值。
def mean_metrics(rows):
    # 逐个指标计算样本均值；样本集合为空时对应指标为 None。
    return {name: statistics.mean(row[name] for row in rows) if rows else None for name in METRICS}


# 忽略空值后汇总有效运行次数、中位数以及最小和最大值。
def spread(values):
    # 排除未定义指标，只把有实际数值的轮次纳入中位数和范围统计。
    present = [value for value in values if value is not None]
    # 返回有效轮次数、中位数、最小值和最大值；没有有效观测时统计值为空。
    return {"contributingRuns": len(present), "median": statistics.median(present) if present else None,
            "min": min(present) if present else None, "max": max(present) if present else None}


# 校验冻结配置、运行和用例覆盖，分开统计成功检索与依赖失败，再汇总正式测量轮次。
def score(data, k=5):
    # 检查整数类型和允许范围：k, 1, 1000。
    integer(k, 1, 1000)
    # 核对对象的完整字段集合：data, {'schemaVersion', 'dataset', 'frozen', 'runs'}。
    fields(data, {"schemaVersion", "dataset", "frozen", "runs"})
    # 校验只接受整数类型且值为 1 的结构版本；不满足时报告 'UNSUPPORTED_SCHEMA'。
    require(type(data["schemaVersion"]) is int and data["schemaVersion"] == 1, "UNSUPPORTED_SCHEMA")
    # 准备数据集定义，保存为 dataset；取值为 data['dataset']。
    dataset = data["dataset"]
    # 核对对象的完整字段集合：dataset, {'datasetId', 'version', 'cases'}。
    fields(dataset, {"datasetId", "version", "cases"})
    # 检查标识符字符与长度：dataset['datasetId']。
    token(dataset["datasetId"])
    # 检查标识符字符与长度：dataset['version']。
    token(dataset["version"])
    # 准备预期来源或字段集合，保存为 expected；取值为 {}。
    expected = {}
    # 逐个处理 sequence(dataset['cases'], 10000, True) 中的 case，分别校验并累计结果。
    for case in sequence(dataset["cases"], 10000, True):
        # 核对对象的完整字段集合：case, {'caseId', 'relevantSourceIds'}。
        fields(case, {"caseId", "relevantSourceIds"})
        # 准备通过格式检查的标识符，保存为 identifier；取值为 token(case['caseId'])。
        identifier = token(case["caseId"])
        # 校验数据集中的用例 ID 不能重复；不满足时报告 'DUPLICATE_CASE'。
        require(identifier not in expected, "DUPLICATE_CASE")
        # 准备当前用例的相关来源，保存为 relevant；取值为 [source_id(item) for item in sequence(case['relevantSourceIds'], 1000)]。
        relevant = [source_id(item) for item in sequence(case["relevantSourceIds"], 1000)]
        # 校验同一用例的相关来源标注不能重复；不满足时报告 'DUPLICATE_JUDGMENT'。
        require(len(relevant) == len(set(relevant)), "DUPLICATE_JUDGMENT")
        # 准备预期来源或字段集合、通过格式检查的标识符，保存为 expected[identifier]；取值为 set(relevant)。
        expected[identifier] = set(relevant)
    # 准备冻结的实验配置，保存为 frozen；取值为 data['frozen']。
    frozen = data["frozen"]
    # 核对对象的完整字段集合：frozen, FREEZE_FIELDS。
    fields(frozen, FREEZE_FIELDS)
    # 逐个处理 FREEZE_FIELDS - {'parametersSha256', 'retriever'} 中的 name，分别校验并累计结果。
    for name in FREEZE_FIELDS - {"parametersSha256", "retriever"}:
        # 检查标识符字符与长度：frozen[name]。
        token(frozen[name])
    # 校验检索器只能从 BM25、KNN、RRF 中选择一个；不满足时报告 'INVALID_RETRIEVER'。
    require(frozen["retriever"] in ("BM25", "KNN", "RRF"), "INVALID_RETRIEVER")
    # 校验摘要必须是 64 位小写十六进制字符串；不满足时报告 'INVALID_HASH'。
    require(type(frozen["parametersSha256"]) is str
            and re.fullmatch(r"[0-9a-f]{64}", frozen["parametersSha256"]), "INVALID_HASH")
    # 准备数据集与配置的绑定摘要，保存为 binding；取值为 canonical_sha({'dataset': dataset, 'frozen': frozen})。
    binding = canonical_sha({"dataset": dataset, "frozen": frozen})
    # 准备已使用的运行 ID 集合、跨轮次已使用的追踪 ID 集合、各运行的统计报告，保存为 (run_ids, trace_ids, reports)；取值为 (set(), set(), [])。
    run_ids, trace_ids, reports = set(), set(), []
    # 准备是否已开始正式测量，保存为 measured_started；取值为 False。
    measured_started = False
    # 逐个处理 sequence(data['runs'], 100, True) 中的 run，分别校验并累计结果。
    for run in sequence(data["runs"], 100, True):
        # 核对对象的完整字段集合：run, {'runId', 'phase', 'bindingSha256', 'cases'}。
        fields(run, {"runId", "phase", "bindingSha256", "cases"})
        # 准备通过格式检查的标识符，保存为 identifier；取值为 token(run['runId'])。
        identifier = token(run["runId"])
        # 校验运行 ID 不能重复；不满足时报告 'DUPLICATE_RUN'。
        require(identifier not in run_ids, "DUPLICATE_RUN")
        # 把 identifier 加入 run_ids，用于后续去重检查。
        run_ids.add(identifier)
        # 校验当前运行必须绑定此数据集与冻结配置的实际摘要；不满足时报告 'BINDING_MISMATCH'。
        require(run["bindingSha256"] == binding, "BINDING_MISMATCH")
        # 校验运行阶段只允许预热或正式测量；不满足时报告 'INVALID_PHASE'。
        require(run["phase"] in ("WARMUP", "MEASURED"), "INVALID_PHASE")
        # 校验正式测量开始后不能再出现预热轮次；不满足时报告 'LATE_WARMUP'。
        require(not (measured_started and run["phase"] == "WARMUP"), "LATE_WARMUP")
        # 准备是否已开始正式测量，保存为 measured_started；取值为 measured_started or run['phase'] == 'MEASURED'。
        measured_started = measured_started or run["phase"] == "MEASURED"
        # 准备当前用例列表、成功且有标注的指标、按依赖失败记零修正后的指标，保存为 (cases, successful, adjusted)；取值为 ([], [], [])。
        cases, successful, adjusted = [], [], []
        # 准备本轮已经覆盖的用例 ID、成功请求计数、依赖失败计数、成功但无结果的计数，保存为 (observed, success_count, failures, empty_count)；取值为 (set(), 0, 0, 0)。
        observed, success_count, failures, empty_count = set(), 0, 0, 0
        # 逐个处理 sequence(run['cases'], 10000, True) 中的 case，分别校验并累计结果。
        for case in sequence(run["cases"], 10000, True):
            # 核对对象的完整字段集合：case, {'caseId', 'traceId', 'status', 'sourceIds', 'latencyMs'}。
            fields(case, {"caseId", "traceId", "status", "sourceIds", "latencyMs"})
            # 准备当前用例 ID，保存为 case_id；取值为 token(case['caseId'])。
            case_id = token(case["caseId"])
            # 校验每轮必须且只能覆盖数据集中的每个用例一次；不满足时报告 'CASE_COVERAGE_MISMATCH'。
            require(case_id in expected and case_id not in observed, "CASE_COVERAGE_MISMATCH")
            # 把 case_id 加入 observed，用于后续去重检查。
            observed.add(case_id)
            # 准备当前追踪 ID，保存为 trace；取值为 token(case['traceId'])。
            trace = token(case["traceId"])
            # 校验追踪 ID 在全部运行中必须唯一；不满足时报告 'REUSED_TRACE'。
            require(trace not in trace_ids, "REUSED_TRACE")
            # 把 trace 加入 trace_ids，用于后续去重检查。
            trace_ids.add(trace)
            # 校验记录状态只能是成功或依赖失败；不满足时报告 'INVALID_STATUS'。
            require(case["status"] in ("SUCCESS", "DEPENDENCY_FAILURE"), "INVALID_STATUS")
            # 检查整数类型和允许范围：case['latencyMs'], 0, 86400000。
            integer(case["latencyMs"], 0, 86400000)
            # 准备按实际顺序记录的来源 ID，保存为 hits；取值为 [source_id(item) for item in sequence(case['sourceIds'], 1000)]。
            hits = [source_id(item) for item in sequence(case["sourceIds"], 1000)]
            # 准备当前请求是否依赖失败，保存为 failed；取值为 case['status'] == 'DEPENDENCY_FAILURE'。
            failed = case["status"] == "DEPENDENCY_FAILURE"
            # 校验依赖失败记录不能同时携带来源命中；不满足时报告 'FAILURE_HAS_HITS'。
            require(not (failed and hits), "FAILURE_HAS_HITS")
            # 准备当前用例的检索指标，保存为 metrics；取值为 case_metrics(expected[case_id], hits, k)。
            metrics = case_metrics(expected[case_id], hits, k)
            # 准备当前用例是否具有相关性标注，保存为 judged；取值为 bool(expected[case_id])。
            judged = bool(expected[case_id])
            # 当 failed 时处理此分支，具体结果由下面的语句确定。
            if failed:
                # 累计 failures，把当前样本的数量或状态纳入统计。
                failures += 1
                # 当 judged 时处理此分支，具体结果由下面的语句确定。
                if judged:
                    # 将 {name: 0.0 for name in METRICS} 加入 adjusted，保留本轮处理结果。
                    adjusted.append({name: 0.0 for name in METRICS})
                # 准备当前用例的检索指标，保存为 metrics；取值为 {name: None for name in METRICS}。
                metrics = {name: None for name in METRICS}
            else:
                # 累计 success_count，把当前样本的数量或状态纳入统计。
                success_count += 1
                # 累计 empty_count，把当前样本的数量或状态纳入统计。
                empty_count += not hits
                # 当 judged 时处理此分支，具体结果由下面的语句确定。
                if judged:
                    # 将 metrics 加入 successful，保留本轮处理结果。
                    successful.append(metrics)
                    # 将 metrics 加入 adjusted，保留本轮处理结果。
                    adjusted.append(metrics)
            # 将 {'caseId': case_id, 'traceId': trace, 'status': case['status'], 'rankedHitCount': len(hits), 'uniqueSourceCount': len(set(hits)), 'judgmentCount'… 加入 cases，保留本轮处理结果。
            cases.append({"caseId": case_id, "traceId": trace, "status": case["status"],
                          "rankedHitCount": len(hits), "uniqueSourceCount": len(set(hits)),
                          "judgmentCount": len(expected[case_id]), **metrics})
        # 校验每轮必须且只能覆盖数据集中的每个用例一次；不满足时报告 'CASE_COVERAGE_MISMATCH'。
        require(observed == set(expected), "CASE_COVERAGE_MISMATCH")
        # 将 {'runId': identifier, 'phase': run['phase'], 'caseCount': len(cases), 'successCount': success_count, 'dependencyFailureCount': failures, 'success… 加入 reports，保留本轮处理结果。
        reports.append({"runId": identifier, "phase": run["phase"], "caseCount": len(cases),
                        "successCount": success_count, "dependencyFailureCount": failures,
                        "successfulEmptyCount": empty_count, "errorRate": failures / len(cases),
                        "noResultRateAmongSuccesses": empty_count / success_count if success_count else None,
                        "judgedSuccessCount": len(successful), "judgedTotalCount": len(adjusted),
                        "successfulJudgedMacro": mean_metrics(successful),
                        "serviceAdjustedJudgedMacro": mean_metrics(adjusted), "cases": cases})
    # 准备排除预热后的正式测量轮次，保存为 measured；取值为 [run for run in reports if run['phase'] == 'MEASURED']。
    measured = [run for run in reports if run["phase"] == "MEASURED"]
    # 准备预热轮次数，保存为 warmup_count；取值为 len(reports) - len(measured)。
    warmup_count = len(reports) - len(measured)
    # 准备正式测量的聚合统计，保存为 aggregate；取值为 {section: {name: spread([run[section][name] for run in measured]) for name in METRICS} for section in ('successfulJudgedMacro', 'serviceAdjustedJ…。
    aggregate = {section: {name: spread([run[section][name] for run in measured]) for name in METRICS}
                 for section in ("successfulJudgedMacro", "serviceAdjustedJudgedMacro")}
    # 准备正式测量的聚合统计，保存为 aggregate['errorRate']；取值为 spread([run['errorRate'] for run in measured])。
    aggregate["errorRate"] = spread([run["errorRate"] for run in measured])
    # 准备正式测量的聚合统计，保存为 aggregate['noResultRateAmongSuccesses']；取值为 spread([run['noResultRateAmongSuccesses'] for run in measured])。
    aggregate["noResultRateAmongSuccesses"] = spread([run["noResultRateAmongSuccesses"] for run in measured])
    # 返回每轮和正式测量聚合报告；只声明重复运行协议是否满足，保留系统门禁与正式数据集评审为未评估。
    return {"schemaVersion": 1, "gate": "NOT_EVALUATED", "bindingSha256": binding,
            "k": k, "retriever": frozen["retriever"],
            "scope": "Offline source-level binary judgments; supplied rankings only; no generation/refusal/quality acceptance",
            "datasetCaseCount": len(expected), "judgedCaseCount": sum(bool(items) for items in expected.values()),
            "warmupRuns": warmup_count, "measuredRuns": len(measured),
            "repetitionProtocol": "SATISFIED" if warmup_count >= 1 and len(measured) >= 3 else "INSUFFICIENT_RUNS",
            "formalDatasetReview": "NOT_EVALUATED", "aggregateMeasured": aggregate, "runs": reports}


# 只接受指定目录内的普通 JSON 路径，并逐级拒绝符号链接。
def ordinary_path(root, path, directory):
    # 准备仓库或夹具根目录，保存为 root；取值为 root.absolute()。
    root = root.absolute()
    # 准备经过限制的文件路径，保存为 path；取值为 Path(path).absolute()。
    path = Path(path).absolute()
    # 校验文件必须是指定允许目录中的普通 JSON 路径；不满足时报告 'UNSAFE_PATH'。
    require(".." not in path.parts and path.suffix == ".json", "UNSAFE_PATH")
    # 捕获本段可能出现的解析或文件异常，在下方转成受控诊断或释放资源。
    try:
        # 调用 path.relative_to(root / directory)，完成当前输入转换或测试核对。
        path.relative_to(root / directory)
    except ValueError:
        # 抛出 InvalidInput('UNSAFE_PATH')，拒绝当前非法输入或结束命令行入口。
        raise InvalidInput("UNSAFE_PATH") from None
    # 准备逐级检查的当前路径，保存为 current；取值为 path。
    current = path
    # 在 current != root 仍成立时逐级处理路径，直到到达允许根目录。
    while current != root:
        # 校验输入、输出及其父目录不能通过符号链接重定向；不满足时报告 'SYMLINK_PATH'。
        require(not current.is_symlink(), "SYMLINK_PATH")
        # 准备逐级检查的当前路径，保存为 current；取值为 current.parent。
        current = current.parent
    # 返回通过目录边界和符号链接检查的绝对路径。
    return path


# 从允许的输入目录有界读取文件，再按当前工具的 JSON 契约解析。
def read_input(root, path):
    # 准备经过限制的文件路径，保存为 path；取值为 ordinary_path(root, path, 'backend/tools/retrieval-eval/inputs')。
    path = ordinary_path(root, path, "backend/tools/retrieval-eval/inputs")
    # 校验指定输入文件必须存在且是文件；不满足时报告 'MISSING_INPUT'。
    require(path.is_file(), "MISSING_INPUT")
    # Bounded read, including when the file changes after stat. No imports/includes/URLs are followed.
    # 在上下文中使用 path.open('rb')，退出时关闭对应句柄。
    with path.open("rb") as stream:
        # 准备有大小限制的原始输入字节，保存为 raw；取值为 stream.read(MAX_BYTES + 1)。
        raw = stream.read(MAX_BYTES + 1)
    # 同时返回受限读取的原始字节与解析对象，便于上层绑定输入摘要。
    return raw, decode(raw)


# 在允许的证据目录独占创建新报告，避免覆盖已有证据。
def save_output(root, path, report):
    # 准备经过限制的文件路径，保存为 path；取值为 ordinary_path(root, path, 'backend/docs/day65/evidence')。
    path = ordinary_path(root, path, "backend/docs/day65/evidence")
    # 校验输出名称必须使用当前报告类型规定的前缀与 JSON 后缀；不满足时报告 'UNSAFE_OUTPUT_NAME'。
    require(re.fullmatch(r"retrieval-metrics-[A-Za-z0-9_.-]+\.json", path.name), "UNSAFE_OUTPUT_NAME")
    # 在上下文中使用 path.open('x', encoding='utf-8')，退出时关闭对应句柄。
    with path.open("x", encoding="utf-8") as stream:
        # 把编码后的报告写入当前独占打开的新文件。
        stream.write(json.dumps(report, indent=2, ensure_ascii=False, allow_nan=False) + "\n")


# 解析命令行参数，组织离线检查并输出报告或固定失败诊断。
def main():
    # 准备命令行参数解析器，保存为 parser；取值为 argparse.ArgumentParser(description=__doc__)。
    parser = argparse.ArgumentParser(description=__doc__)
    # 声明命令行参数 'input' 及其类型、默认值或用途。
    parser.add_argument("input", type=Path)
    # 声明命令行参数 '--k' 及其类型、默认值或用途。
    parser.add_argument("--k", type=int, default=5)
    # 声明命令行参数 '--output' 及其类型、默认值或用途。
    parser.add_argument("--output", type=Path)
    # 准备解析后的命令行参数，保存为 args；取值为 parser.parse_args()。
    args = parser.parse_args()
    # 准备仓库或夹具根目录，保存为 root；取值为 Path(__file__).resolve().parents[3]。
    root = Path(__file__).resolve().parents[3]
    # 捕获本段可能出现的解析或文件异常，在下方转成受控诊断或释放资源。
    try:
        # 准备有大小限制的原始输入字节、解析后的输入对象，保存为 (raw, data)；取值为 read_input(root, args.input)。
        raw, data = read_input(root, args.input)
        # 调用 score 检查当前输入，将结果保存在 report 供后续断言。
        report = score(data, args.k)
        # 计算并保存 待输出的检查报告，用于校验内容绑定。
        report["inputSha256"] = hashlib.sha256(raw).hexdigest()
        # 当 args.output 时处理此分支，具体结果由下面的语句确定。
        if args.output:
            # 在允许的证据目录独占创建新报告，避免覆盖已有证据。本次参数为 root, args.output, report。
            save_output(root, args.output, report)
        # 输出结构化检查结果；失败路径只携带受控诊断。
        print(json.dumps(report, ensure_ascii=False, allow_nan=False))
        # 以 0 表示本轮处理满足当前工具的成功条件，以非零值向调用方报告输入拒绝或检查未通过。
        return 0
    except (InvalidInput, OSError, RecursionError) as error:
        # 准备不会回显原始内容的固定诊断，保存为 code；取值为 str(error) if isinstance(error, InvalidInput) else type(error).__name__。
        code = str(error) if isinstance(error, InvalidInput) else type(error).__name__
        # 输出结构化检查结果；失败路径只携带受控诊断。
        print(json.dumps({"status": "REJECTED", "reason": code, "gate": "NOT_EVALUATED"}))
        # 以 0 表示本轮处理满足当前工具的成功条件，以非零值向调用方报告输入拒绝或检查未通过。
        return 2


# 仅在命令行直接执行文件时进入主流程，作为模块导入时不启动。
if __name__ == "__main__":
    # 抛出 SystemExit(main())，拒绝当前非法输入或结束命令行入口。
    raise SystemExit(main())
