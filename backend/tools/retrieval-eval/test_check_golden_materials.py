"""Offline metadata checks only; retained temporary files, no cleanup or network calls."""
# 引入编解码严格 JSON 数据。
import json
# 引入使用路径对象约束文件边界。
from pathlib import Path
# 引入在系统临时目录创建独立测试夹具。
import tempfile
# 引入组织测试、子场景和断言。
import unittest

# 引入引入材料检查器及其数量协议。
from check_golden_materials import (InvalidInput, case_manifest_sha, decode, inspect_materials,
                                    protocol_complete, read_input, save_output)
# 引入复用检索评估的输入契约、摘要与指标函数。
from score_retrieval import canonical_sha


# 设置 TARGET_COUNTS；取值为 {'PRODUCT_FACT': 20, 'POLICY': 15, 'REFUSAL_INJECTION': 15, 'MCP_REALTIME': 10, 'GUIDE': 20}。
TARGET_COUNTS = {"PRODUCT_FACT": 20, "POLICY": 15, "REFUSAL_INJECTION": 15,
                 "MCP_REALTIME": 10, "GUIDE": 20}
# 设置 TARGET_REVIEWS；取值为 {'PRODUCT_FACT': 4, 'POLICY': 3, 'REFUSAL_INJECTION': 3, 'MCP_REALTIME': 2, 'GUIDE': 4}。
TARGET_REVIEWS = {"PRODUCT_FACT": 4, "POLICY": 3, "REFUSAL_INJECTION": 3,
                  "MCP_REALTIME": 2, "GUIDE": 4}


# 按当前合成用例的身份、分层和摘要重新绑定记录清单。
def bind(data):
    # 准备解析后的输入对象，保存为 data['dataset']['recordsManifestSha256']；取值为 canonical_sha([{name: case[name] for name in ('caseId', 'stratum', 'recordSha256')} for case in data['cases']])。
    data["dataset"]["recordsManifestSha256"] = canonical_sha([
        {name: case[name] for name in ("caseId", "stratum", "recordSha256")}
        for case in data["cases"]])
    # 返回 data，交给上层汇总、输出或继续校验。
    return data


# 构造少量确定性的合成输入，供边界和协议测试复用。
def sample():
    """Exactly two synthetic metadata records; no question, answer, or actual annotations."""
    # 准备解析后的输入对象，保存为 data；取值为 {'schemaVersion': 1, 'origin': 'SYNTHETIC_METADATA', 'dataset': {'datasetId': 'synthetic-materials', 'version': 'v1', 'primaryAnnotatorId': 'synt…。
    data = {"schemaVersion": 1, "origin": "SYNTHETIC_METADATA",
            "dataset": {"datasetId": "synthetic-materials", "version": "v1",
                        "primaryAnnotatorId": "synthetic-primary", "recordsManifestSha256": "0" * 64},
            "freeze": {"dataVersion": "synthetic-data-v1", "indexVersion": "synthetic-index-v1",
                       "chatModelProfile": "synthetic-chat-v1", "embeddingModelProfile": "synthetic-embedding-v1",
                       "promptVersion": "synthetic-prompt-v1", "parametersSha256": "a" * 64},
            "cases": []}
    # 逐个处理 (('synthetic-case-1', 'PRODUCT_FACT', 'b' * 64), ('synthetic-case-2', 'POLICY', 'c' * 64)) 中的 (identifier, stratum, digest)，分别校验并累计结果。
    for identifier, stratum, digest in (("synthetic-case-1", "PRODUCT_FACT", "b" * 64),
                                        ("synthetic-case-2", "POLICY", "c" * 64)):
        # 将 {'caseId': identifier, 'stratum': stratum, 'recordSha256': digest, 'annotation': {'annotatorId': 'synthetic-primary', 'annotatedOn': '2026-10-27'… 加入 data['cases']，保留本轮处理结果。
        data["cases"].append({"caseId": identifier, "stratum": stratum, "recordSha256": digest,
                              "annotation": {"annotatorId": "synthetic-primary", "annotatedOn": "2026-10-27"},
                              "review": {"reviewerId": "synthetic-reviewer", "reviewedOn": "2026-10-28",
                                         "recordSha256": digest, "outcome": "AGREED",
                                         "decisionSha256": "d" * 64, "resolution": None}})
    # 返回本次独立构造的少量合成输入，避免测试之间共享可变对象。
    return bind(data)


# 集中验证标注与复核材料的严格结构契约。
class GoldenMaterialSchemaTests(unittest.TestCase):
    # 验证记录清单只绑定有序的身份、分层与摘要。
    def test_case_manifest_binds_only_ordered_record_identity_stratum_and_hash(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 准备预期来源或字段集合，保存为 expected；取值为 canonical_sha([{'caseId': 'synthetic-case-1', 'stratum': 'PRODUCT_FACT', 'recordSha256': 'b' * 64}, {'caseId': 'synthetic-case-2', 'stratum': 'PO…。
        expected = canonical_sha([
            {"caseId": "synthetic-case-1", "stratum": "PRODUCT_FACT", "recordSha256": "b" * 64},
            {"caseId": "synthetic-case-2", "stratum": "POLICY", "recordSha256": "c" * 64}])
        # 断言 case_manifest_sha(data['cases']) 与预期 expected 相同。
        self.assertEqual(expected, case_manifest_sha(data["cases"]))
        # 准备解析后的输入对象，保存为 data['cases'][0]['review']；取值为 None。
        data["cases"][0]["review"] = None
        # 准备解析后的输入对象，保存为 data['cases'][0]['annotation']；取值为 None。
        data["cases"][0]["annotation"] = None
        # 断言 case_manifest_sha(data['cases']) 与预期 expected 相同。
        self.assertEqual(expected, case_manifest_sha(data["cases"]))
        # 调用 data['cases'].reverse()，完成当前输入转换或测试核对。
        data["cases"].reverse()
        # 断言 expected, case_manifest_sha(data['cases']) 满足 assertNotEqual 的预期。
        self.assertNotEqual(expected, case_manifest_sha(data["cases"]))

    # 验证少量合成元数据不能宣称门禁、身份或真实性已验证。
    def test_small_synthetic_metadata_never_claims_gate_identity_or_authenticity(self):
        # 调用 inspect_materials 检查当前输入，将结果保存在 report 供后续断言。
        report = inspect_materials(sample())
        # 断言 report['declarationStatus'] 与预期 'INCOMPLETE' 相同。
        self.assertEqual("INCOMPLETE", report["declarationStatus"])
        # 断言 report['gate'] 与预期 'NOT_EVALUATED' 相同。
        self.assertEqual("NOT_EVALUATED", report["gate"])
        # 断言 report['formalDatasetReview'] 与预期 'NOT_EVALUATED' 相同。
        self.assertEqual("NOT_EVALUATED", report["formalDatasetReview"])
        # 断言 report['dataAuthenticity'] 与预期 'NOT_VERIFIED' 相同。
        self.assertEqual("NOT_VERIFIED", report["dataAuthenticity"])
        # 断言 report['reviewerIdentity'] 与预期 'NOT_VERIFIED' 相同。
        self.assertEqual("NOT_VERIFIED", report["reviewerIdentity"])
        # 断言 report['counts'] 与预期 {'caseCount': 2, 'annotatedCount': 2, 'validReviewCount': 2, 'requiredCaseCount': 80, 'requiredReviewCount': 16} 相同。
        self.assertEqual({"caseCount": 2, "annotatedCount": 2, "validReviewCount": 2,
                          "requiredCaseCount": 80, "requiredReviewCount": 16}, report["counts"])
        # 逐个处理 TARGET_COUNTS.items() 中的 (stratum, required)，分别校验并累计结果。
        for stratum, required in TARGET_COUNTS.items():
            # 准备预期来源或字段集合，保存为 expected；取值为 1 if stratum in ('PRODUCT_FACT', 'POLICY') else 0。
            expected = 1 if stratum in ("PRODUCT_FACT", "POLICY") else 0
            # 断言 report['coverageByStratum'][stratum] 与预期 {'caseCount': expected, 'requiredCases': required, 'validReviews': expected, 'requiredReviews': TARGET_REVIEWS[stratum]} 相同。
            self.assertEqual({"caseCount": expected, "requiredCases": required,
                              "validReviews": expected, "requiredReviews": TARGET_REVIEWS[stratum]},
                             report["coverageByStratum"][stratum])
        # 断言 report['issueCounts']['SYNTHETIC_DECLARATION'] 大于 0。
        self.assertGreater(report["issueCounts"]["SYNTHETIC_DECLARATION"], 0)
        # 调用 json.dumps(report)，完成当前输入转换或测试核对。
        json.dumps(report, allow_nan=False)

    # 验证空材料结构可合法，但数量协议不完整。
    def test_empty_materials_are_structurally_valid_but_incomplete(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 准备解析后的输入对象，保存为 data['cases']；取值为 []。
        data["cases"] = []
        # 准备解析后的输入对象，保存为 data['origin']；取值为 'DECLARED_HUMAN'。
        data["origin"] = "DECLARED_HUMAN"
        # 调用 inspect_materials 检查当前输入，将结果保存在 report 供后续断言。
        report = inspect_materials(bind(data))
        # 断言 report['declarationStatus'] 与预期 'INCOMPLETE' 相同。
        self.assertEqual("INCOMPLETE", report["declarationStatus"])
        # 断言 report['counts']['caseCount'] 与预期 0 相同。
        self.assertEqual(0, report["counts"]["caseCount"])
        # 断言 report['counts']['annotatedCount'] 与预期 0 相同。
        self.assertEqual(0, report["counts"]["annotatedCount"])
        # 断言 report['counts']['validReviewCount'] 与预期 0 相同。
        self.assertEqual(0, report["counts"]["validReviewCount"])
        # 断言 report['issueCounts']['CASE_COUNT_MISMATCH'] 大于 0。
        self.assertGreater(report["issueCounts"]["CASE_COUNT_MISMATCH"], 0)

    # 验证部分人工声明不能被当作完整材料。
    def test_partial_human_declaration_does_not_claim_complete_materials(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 准备解析后的输入对象，保存为 data['origin']；取值为 'DECLARED_HUMAN'。
        data["origin"] = "DECLARED_HUMAN"
        # 调用 inspect_materials 检查当前输入，将结果保存在 report 供后续断言。
        report = inspect_materials(data)
        # 断言 report['declarationStatus'] 与预期 'INCOMPLETE' 相同。
        self.assertEqual("INCOMPLETE", report["declarationStatus"])
        # 断言 report['dataAuthenticity'] 与预期 'NOT_VERIFIED' 相同。
        self.assertEqual("NOT_VERIFIED", report["dataAuthenticity"])
        # 断言 report['reviewerIdentity'] 与预期 'NOT_VERIFIED' 相同。
        self.assertEqual("NOT_VERIFIED", report["reviewerIdentity"])
        # 断言 'SYNTHETIC_DECLARATION' 不出现在 report['issueCounts'] 中。
        self.assertNotIn("SYNTHETIC_DECLARATION", report["issueCounts"])

    # 验证缺失标注与不足的分层复核应计入材料缺口。
    def test_missing_annotation_and_review_are_counted_as_material_gaps(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 更新 data['cases'][0] 中的指定字段：；annotation=None, review=None。
        data["cases"][0].update(annotation=None, review=None)
        # 调用 inspect_materials 检查当前输入，将结果保存在 report 供后续断言。
        report = inspect_materials(data)
        # 断言 report['counts']['annotatedCount'] 与预期 1 相同。
        self.assertEqual(1, report["counts"]["annotatedCount"])
        # 断言 report['counts']['validReviewCount'] 与预期 1 相同。
        self.assertEqual(1, report["counts"]["validReviewCount"])
        # 断言 report['issueCounts']['ANNOTATION_MISSING'] 大于 0。
        self.assertGreater(report["issueCounts"]["ANNOTATION_MISSING"], 0)
        # 断言 'REVIEW_MISSING' 不出现在 report['issueCounts'] 中。
        self.assertNotIn("REVIEW_MISSING", report["issueCounts"])
        # 断言 report['issueCounts']['STRATUM_REVIEW_SHORTFALL'] 大于 0。
        self.assertGreater(report["issueCounts"]["STRATUM_REVIEW_SHORTFALL"], 0)

    # 验证非复核抽样用例可以只有标注而没有复核声明。
    def test_annotation_without_a_review_is_valid_for_non_sampled_cases(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 准备解析后的输入对象，保存为 data['cases'][0]['review']；取值为 None。
        data["cases"][0]["review"] = None
        # 调用 inspect_materials 检查当前输入，将结果保存在 report 供后续断言。
        report = inspect_materials(data)
        # 断言 report['counts']['annotatedCount'] 与预期 2 相同。
        self.assertEqual(2, report["counts"]["annotatedCount"])
        # 断言 report['counts']['validReviewCount'] 与预期 1 相同。
        self.assertEqual(1, report["counts"]["validReviewCount"])
        # 断言 'REVIEW_MISSING' 不出现在 report['issueCounts'] 中。
        self.assertNotIn("REVIEW_MISSING", report["issueCounts"])
        # 断言 'ORPHAN_REVIEW' 不出现在 report['issueCounts'] 中。
        self.assertNotIn("ORPHAN_REVIEW", report["issueCounts"])

    # 验证无效复核元数据不能增加有效覆盖数。
    def test_invalid_review_metadata_does_not_inflate_valid_review_coverage(self):
        # 设置 scenarios；取值为 (('ORPHAN_REVIEW', lambda row: row.update(annotation=None)), ('ANNOTATOR_NOT_PRIMARY', lambda row: row['annotation'].update(annotatorId='syntheti…。
        scenarios = (
            ("ORPHAN_REVIEW", lambda row: row.update(annotation=None)),
            ("ANNOTATOR_NOT_PRIMARY", lambda row: row["annotation"].update(annotatorId="synthetic-other")),
            ("REVIEWER_NOT_DISTINCT", lambda row: row["review"].update(reviewerId="synthetic-primary")),
            ("REVIEW_PRECEDES_ANNOTATION", lambda row: row["review"].update(reviewedOn="2026-10-26")),
            ("STALE_REVIEW", lambda row: row["review"].update(recordSha256="e" * 64)),
            ("UNRESOLVED_DISAGREEMENT", lambda row: row["review"].update(outcome="DISAGREED")),
            ("RESOLUTION_MISSING", lambda row: row["review"].update(outcome="RESOLVED")),
            ("UNEXPECTED_RESOLUTION", lambda row: row["review"].update(
                resolution={"resolvedOn": "2026-10-28", "finalRecordSha256": "b" * 64,
                            "conclusionSha256": "e" * 64})))
        # 逐个处理 scenarios 中的 (issue, mutation)，分别校验并累计结果。
        for issue, mutation in scenarios:
            # 为当前输入变体记录独立子测试信息，便于定位失败场景。
            with self.subTest(issue=issue):
                # 创建独立合成输入 data，使当前测试可单独修改。
                data = sample()
                # 对合成输入施加当前异常变体，验证检查器会拒绝它。
                mutation(data["cases"][0])
                # 调用 inspect_materials 检查当前输入，将结果保存在 report 供后续断言。
                report = inspect_materials(data)
                # 断言 report['declarationStatus'] 与预期 'INCOMPLETE' 相同。
                self.assertEqual("INCOMPLETE", report["declarationStatus"])
                # 断言 report['counts']['validReviewCount'] 与预期 1 相同。
                self.assertEqual(1, report["counts"]["validReviewCount"])
                # 断言 report['coverageByStratum']['PRODUCT_FACT']['validReviews'] 与预期 0 相同。
                self.assertEqual(0, report["coverageByStratum"]["PRODUCT_FACT"]["validReviews"])
                # 断言 report['issueCounts'][issue] 大于 0。
                self.assertGreater(report["issueCounts"][issue], 0)

    # 验证已解决争议必须有匹配的最终记录摘要与合理日期。
    def test_resolved_review_requires_matching_final_record_and_resolution_date(self):
        # 逐个处理 (('RESOLUTION_HASH_MISMATCH', {'finalRecordSha256': 'e' * 64}), ('RESOLUTION_DATE_MISMATCH', {'resolvedOn': '2026-10-26'})) 中的 (issue, change)，分别校验并累计结果。
        for issue, change in (("RESOLUTION_HASH_MISMATCH", {"finalRecordSha256": "e" * 64}),
                              ("RESOLUTION_DATE_MISMATCH", {"resolvedOn": "2026-10-26"})):
            # 为当前输入变体记录独立子测试信息，便于定位失败场景。
            with self.subTest(issue=issue):
                # 创建独立合成输入 data，使当前测试可单独修改。
                data = sample()
                # 准备当前复核声明，保存为 review；取值为 data['cases'][0]['review']。
                review = data["cases"][0]["review"]
                # 更新 review 中的指定字段：；outcome='RESOLVED', reviewedOn='2026-10-29', resolution={'resolvedOn': '2026-10-29', 'finalRecordSha256': 'b' * 64, 'conclusionSha256': 'f' * 64}。
                review.update(outcome="RESOLVED", reviewedOn="2026-10-29",
                              resolution={"resolvedOn": "2026-10-29", "finalRecordSha256": "b" * 64,
                                          "conclusionSha256": "f" * 64})
                # 更新 review['resolution'] 中的指定字段：change。
                review["resolution"].update(change)
                # 调用 inspect_materials 检查当前输入，将结果保存在 report 供后续断言。
                report = inspect_materials(data)
                # 断言 report['counts']['validReviewCount'] 与预期 1 相同。
                self.assertEqual(1, report["counts"]["validReviewCount"])
                # 断言 report['issueCounts'][issue] 大于 0。
                self.assertGreater(report["issueCounts"][issue], 0)

    # 验证匹配的争议解决可计入有效复核，但不能单独证明数据集完整。
    def test_matching_resolved_review_counts_as_valid_without_claiming_complete_dataset(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 更新 data['cases'][0]['review'] 中的指定字段：；outcome='RESOLVED', reviewedOn='2026-10-29', resolution={'resolvedOn': '2026-10-29', 'finalRecordSha256': 'b' * 64, 'conclusionSha256': 'e' * 64}。
        data["cases"][0]["review"].update(
            outcome="RESOLVED", reviewedOn="2026-10-29",
            resolution={"resolvedOn": "2026-10-29", "finalRecordSha256": "b" * 64,
                        "conclusionSha256": "e" * 64})
        # 调用 inspect_materials 检查当前输入，将结果保存在 report 供后续断言。
        report = inspect_materials(data)
        # 断言 report['counts']['validReviewCount'] 与预期 2 相同。
        self.assertEqual(2, report["counts"]["validReviewCount"])
        # 断言 report['declarationStatus'] 与预期 'INCOMPLETE' 相同。
        self.assertEqual("INCOMPLETE", report["declarationStatus"])
        # 逐个处理 ('UNRESOLVED_DISAGREEMENT', 'RESOLUTION_MISSING', 'RESOLUTION_HASH_MISMATCH', 'RESOLUTION_DATE_MISMATCH') 中的 issue，分别校验并累计结果。
        for issue in ("UNRESOLVED_DISAGREEMENT", "RESOLUTION_MISSING", "RESOLUTION_HASH_MISMATCH",
                      "RESOLUTION_DATE_MISMATCH"):
            # 断言 issue 不出现在 report['issueCounts'] 中。
            self.assertNotIn(issue, report["issueCounts"])

    # 验证争议解决允许早于复核，但不能晚于复核。
    def test_resolution_may_precede_review_but_cannot_follow_review(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 准备当前复核声明，保存为 review；取值为 data['cases'][0]['review']。
        review = data["cases"][0]["review"]
        # 更新 review 中的指定字段：；outcome='RESOLVED', reviewedOn='2026-10-29', resolution={'resolvedOn': '2026-10-28', 'finalRecordSha256': 'b' * 64, 'conclusionSha256': 'e' * 64}。
        review.update(outcome="RESOLVED", reviewedOn="2026-10-29",
                      resolution={"resolvedOn": "2026-10-28", "finalRecordSha256": "b" * 64,
                                  "conclusionSha256": "e" * 64})
        # 断言 inspect_materials(data)['counts']['validReviewCount'] 与预期 2 相同。
        self.assertEqual(2, inspect_materials(data)["counts"]["validReviewCount"])
        # 准备当前复核声明，保存为 review['resolution']['resolvedOn']；取值为 '2026-10-30'。
        review["resolution"]["resolvedOn"] = "2026-10-30"
        # 调用 inspect_materials 检查当前输入，将结果保存在 report 供后续断言。
        report = inspect_materials(data)
        # 断言 report['counts']['validReviewCount'] 与预期 1 相同。
        self.assertEqual(1, report["counts"]["validReviewCount"])
        # 断言 report['issueCounts']['RESOLUTION_DATE_MISMATCH'] 大于 0。
        self.assertGreater(report["issueCounts"]["RESOLUTION_DATE_MISMATCH"], 0)

    # 验证真实闰日合法，标注与复核可发生在同一天。
    def test_real_leap_date_is_accepted_and_equal_annotation_review_dates_are_allowed(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 准备解析后的输入对象，保存为 data['cases'][0]['annotation']['annotatedOn']；取值为 '2028-02-29'。
        data["cases"][0]["annotation"]["annotatedOn"] = "2028-02-29"
        # 准备解析后的输入对象，保存为 data['cases'][0]['review']['reviewedOn']；取值为 '2028-02-29'。
        data["cases"][0]["review"]["reviewedOn"] = "2028-02-29"
        # 断言 inspect_materials(data)['counts']['validReviewCount'] 与预期 2 相同。
        self.assertEqual(2, inspect_materials(data)["counts"]["validReviewCount"])

    # 验证每层嵌套对象都拒绝未知或缺失字段。
    def test_unknown_and_missing_fields_rejected_at_every_object_level(self):
        # 准备待检查的清单路径集合，保存为 paths；取值为 ((), ('dataset',), ('freeze',), ('cases', 0), ('cases', 0, 'annotation'), ('cases', 0, 'review'), ('cases', 0, 'review', 'resolution'))。
        paths = ((), ("dataset",), ("freeze",), ("cases", 0), ("cases", 0, "annotation"),
                 ("cases", 0, "review"), ("cases", 0, "review", "resolution"))
        # 逐个处理 paths 中的 path，分别校验并累计结果。
        for path in paths:
            # 逐个处理 ('unknown', 'missing') 中的 operation，分别校验并累计结果。
            for operation in ("unknown", "missing"):
                # 为当前输入变体记录独立子测试信息，便于定位失败场景。
                with self.subTest(path=path, operation=operation):
                    # 创建独立合成输入 data，使当前测试可单独修改。
                    data = sample()
                    # 更新 data['cases'][0]['review'] 中的指定字段：；outcome='RESOLVED', resolution={'resolvedOn': '2026-10-29', 'finalRecordSha256': 'b' * 64, 'conclusionSha256': 'e' * 64}。
                    data["cases"][0]["review"].update(
                        outcome="RESOLVED", resolution={"resolvedOn": "2026-10-29",
                                                       "finalRecordSha256": "b" * 64,
                                                       "conclusionSha256": "e" * 64})
                    # 设置 value；取值为 data。
                    value = data
                    # 逐个处理 path 中的 key，分别校验并累计结果。
                    for key in path:
                        # 设置 value；取值为 value[key]。
                        value = value[key]
                    # 当 operation == 'unknown' 时处理此分支，具体结果由下面的语句确定。
                    if operation == "unknown":
                        # 设置 value['untrustedQuestionText']；取值为 'synthetic field must be rejected'。
                        value["untrustedQuestionText"] = "synthetic field must be rejected"
                    else:
                        # 调用 value.pop(next(iter(value)))，完成当前输入转换或测试核对。
                        value.pop(next(iter(value)))
                    # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
                    with self.assertRaises(InvalidInput):
                        # 核对分层样本、主标注人、独立复核、争议解决和摘要绑定，汇总材料缺口。本次参数为 data。
                        inspect_materials(data)

    # 验证拒绝错误容器类型和布尔类型的版本号。
    def test_wrong_container_types_and_boolean_schema_are_rejected(self):
        # 设置 mutations；取值为 (lambda d: d.update(schemaVersion=True), lambda d: d.update(schemaVersion=2), lambda d: d.update(origin='HUMAN_VERIFIED'), lambda d: d.update(ori…。
        mutations = (
            lambda d: d.update(schemaVersion=True), lambda d: d.update(schemaVersion=2),
            lambda d: d.update(origin="HUMAN_VERIFIED"), lambda d: d.update(origin=[]),
            lambda d: d.update(dataset=[]), lambda d: d.update(freeze=[]),
            lambda d: d.update(cases={}), lambda d: d["cases"].__setitem__(0, None),
            lambda d: d["cases"][0].update(stratum="UNKNOWN"),
            lambda d: d["cases"][0].update(annotation=[]),
            lambda d: d["cases"][0].update(review=[]),
            lambda d: d["cases"][0]["review"].update(outcome="ACCEPTED"),
            lambda d: d["cases"][0]["review"].update(resolution=[]))
        # 逐个处理 enumerate(mutations) 中的 (index, mutation)，分别校验并累计结果。
        for index, mutation in enumerate(mutations):
            # 为当前输入变体记录独立子测试信息，便于定位失败场景。
            with self.subTest(mutation=index):
                # 创建独立合成输入 data，使当前测试可单独修改。
                data = sample()
                # 对合成输入施加当前异常变体，验证检查器会拒绝它。
                mutation(data)
                # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
                with self.assertRaises(InvalidInput):
                    # 核对分层样本、主标注人、独立复核、争议解决和摘要绑定，汇总材料缺口。本次参数为 data。
                    inspect_materials(data)
        # 逐个处理 (None, [], 'metadata', True) 中的 value，分别校验并累计结果。
        for value in (None, [], "metadata", True):
            # 为当前输入变体记录独立子测试信息，便于定位失败场景。
            with self.subTest(root_type=type(value)):
                # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
                with self.assertRaises(InvalidInput):
                    # 核对分层样本、主标注人、独立复核、争议解决和摘要绑定，汇总材料缺口。本次参数为 value。
                    inspect_materials(value)

    # 验证所有身份字段都遵守同一严格标识符契约。
    def test_identifiers_follow_existing_strict_token_contract(self):
        # 准备待检查的清单路径集合，保存为 paths；取值为 (('dataset', 'datasetId'), ('dataset', 'version'), ('dataset', 'primaryAnnotatorId'), ('freeze', 'dataVersion'), ('freeze', 'indexVersion'), ('fr…。
        paths = (("dataset", "datasetId"), ("dataset", "version"), ("dataset", "primaryAnnotatorId"),
                 ("freeze", "dataVersion"), ("freeze", "indexVersion"), ("freeze", "chatModelProfile"),
                 ("freeze", "embeddingModelProfile"), ("freeze", "promptVersion"),
                 ("cases", 0, "caseId"), ("cases", 0, "annotation", "annotatorId"),
                 ("cases", 0, "review", "reviewerId"))
        # 逐个处理 paths 中的 path，分别校验并累计结果。
        for path in paths:
            # 逐个处理 ('', ' space ', 'user\n', 'x' * 129, 1, True) 中的 invalid，分别校验并累计结果。
            for invalid in ("", " space ", "user\n", "x" * 129, 1, True):
                # 为当前输入变体记录独立子测试信息，便于定位失败场景。
                with self.subTest(path=path, invalid_type=type(invalid)):
                    # 创建独立合成输入 data，使当前测试可单独修改。
                    data = sample()
                    # 设置 value；取值为 data。
                    value = data
                    # 逐个处理 path[:-1] 中的 key，分别校验并累计结果。
                    for key in path[:-1]:
                        # 设置 value；取值为 value[key]。
                        value = value[key]
                    # 准备经过限制的文件路径，保存为 value[path[-1]]；取值为 invalid。
                    value[path[-1]] = invalid
                    # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
                    with self.assertRaises(InvalidInput):
                        # 核对分层样本、主标注人、独立复核、争议解决和摘要绑定，汇总材料缺口。本次参数为 data。
                        inspect_materials(data)

    # 验证所有摘要字段都必须是 64 位小写十六进制。
    def test_all_hash_fields_require_lowercase_64_hex_characters(self):
        # 准备待检查的清单路径集合，保存为 paths；取值为 (('dataset', 'recordsManifestSha256'), ('freeze', 'parametersSha256'), ('cases', 0, 'recordSha256'), ('cases', 0, 'review', 'recordSha256'), ('ca…。
        paths = (("dataset", "recordsManifestSha256"), ("freeze", "parametersSha256"),
                 ("cases", 0, "recordSha256"), ("cases", 0, "review", "recordSha256"),
                 ("cases", 0, "review", "decisionSha256"),
                 ("cases", 0, "review", "resolution", "finalRecordSha256"),
                 ("cases", 0, "review", "resolution", "conclusionSha256"))
        # 逐个处理 paths 中的 path，分别校验并累计结果。
        for path in paths:
            # 逐个处理 ('A' * 64, 'g' * 64, 'a' * 63, 'a' * 65, 1, None) 中的 invalid，分别校验并累计结果。
            for invalid in ("A" * 64, "g" * 64, "a" * 63, "a" * 65, 1, None):
                # 为当前输入变体记录独立子测试信息，便于定位失败场景。
                with self.subTest(path=path, invalid_type=type(invalid)):
                    # 创建独立合成输入 data，使当前测试可单独修改。
                    data = sample()
                    # 更新 data['cases'][0]['review'] 中的指定字段：；outcome='RESOLVED', resolution={'resolvedOn': '2026-10-29', 'finalRecordSha256': 'b' * 64, 'conclusionSha256': 'e' * 64}。
                    data["cases"][0]["review"].update(
                        outcome="RESOLVED", resolution={"resolvedOn": "2026-10-29",
                                                       "finalRecordSha256": "b" * 64,
                                                       "conclusionSha256": "e" * 64})
                    # 设置 value；取值为 data。
                    value = data
                    # 逐个处理 path[:-1] 中的 key，分别校验并累计结果。
                    for key in path[:-1]:
                        # 设置 value；取值为 value[key]。
                        value = value[key]
                    # 准备经过限制的文件路径，保存为 value[path[-1]]；取值为 invalid。
                    value[path[-1]] = invalid
                    # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
                    with self.assertRaises(InvalidInput):
                        # 核对分层样本、主标注人、独立复核、争议解决和摘要绑定，汇总材料缺口。本次参数为 data。
                        inspect_materials(data)

    # 验证日期既要精确匹配 ISO 格式，也要是真实日历日期。
    def test_dates_are_real_exact_iso_calendar_dates(self):
        # 准备待检查的清单路径集合，保存为 paths；取值为 (('cases', 0, 'annotation', 'annotatedOn'), ('cases', 0, 'review', 'reviewedOn'), ('cases', 0, 'review', 'resolution', 'resolvedOn'))。
        paths = (("cases", 0, "annotation", "annotatedOn"), ("cases", 0, "review", "reviewedOn"),
                 ("cases", 0, "review", "resolution", "resolvedOn"))
        # 逐个处理 paths 中的 path，分别校验并累计结果。
        for path in paths:
            # 逐个处理 ('2026-02-29', '2026-13-01', '2026-10-32', '2026-1-01', '20261029', '2026-10-29T00:00:00', '2026-10-29\n', 1, None) 中的 invalid，分别校验并累计结果。
            for invalid in ("2026-02-29", "2026-13-01", "2026-10-32", "2026-1-01", "20261029",
                            "2026-10-29T00:00:00", "2026-10-29\n", 1, None):
                # 为当前输入变体记录独立子测试信息，便于定位失败场景。
                with self.subTest(path=path, invalid_type=type(invalid)):
                    # 创建独立合成输入 data，使当前测试可单独修改。
                    data = sample()
                    # 更新 data['cases'][0]['review'] 中的指定字段：；outcome='RESOLVED', resolution={'resolvedOn': '2026-10-29', 'finalRecordSha256': 'b' * 64, 'conclusionSha256': 'e' * 64}。
                    data["cases"][0]["review"].update(
                        outcome="RESOLVED", resolution={"resolvedOn": "2026-10-29",
                                                       "finalRecordSha256": "b" * 64,
                                                       "conclusionSha256": "e" * 64})
                    # 设置 value；取值为 data。
                    value = data
                    # 逐个处理 path[:-1] 中的 key，分别校验并累计结果。
                    for key in path[:-1]:
                        # 设置 value；取值为 value[key]。
                        value = value[key]
                    # 准备经过限制的文件路径，保存为 value[path[-1]]；取值为 invalid。
                    value[path[-1]] = invalid
                    # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
                    with self.assertRaises(InvalidInput):
                        # 核对分层样本、主标注人、独立复核、争议解决和摘要绑定，汇总材料缺口。本次参数为 data。
                        inspect_materials(data)

    # 验证重复用例 ID 或记录摘要不能增加覆盖率。
    def test_duplicate_case_ids_or_record_hashes_cannot_inflate_coverage(self):
        # 逐个处理 ('caseId', 'recordSha256') 中的 field，分别校验并累计结果。
        for field in ("caseId", "recordSha256"):
            # 为当前输入变体记录独立子测试信息，便于定位失败场景。
            with self.subTest(field=field):
                # 创建独立合成输入 data，使当前测试可单独修改。
                data = sample()
                # 准备解析后的输入对象，保存为 data['cases'][1][field]；取值为 data['cases'][0][field]。
                data["cases"][1][field] = data["cases"][0][field]
                # 按当前合成用例的身份、分层和摘要重新绑定记录清单。本次参数为 data。
                bind(data)
                # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
                with self.assertRaises(InvalidInput):
                    # 核对分层样本、主标注人、独立复核、争议解决和摘要绑定，汇总材料缺口。本次参数为 data。
                    inspect_materials(data)

    # 验证身份、分层、摘要或顺序漂移都会使绑定失效。
    def test_binding_rejects_identity_stratum_hash_or_order_drift(self):
        # 设置 mutations；取值为 (lambda d: d['cases'][0].update(caseId='changed-case'), lambda d: d['cases'][0].update(stratum='GUIDE'), lambda d: d['cases'][0].update(recordSha…。
        mutations = (lambda d: d["cases"][0].update(caseId="changed-case"),
                     lambda d: d["cases"][0].update(stratum="GUIDE"),
                     lambda d: d["cases"][0].update(recordSha256="e" * 64),
                     lambda d: d["cases"].reverse())
        # 逐个处理 enumerate(mutations) 中的 (index, mutation)，分别校验并累计结果。
        for index, mutation in enumerate(mutations):
            # 为当前输入变体记录独立子测试信息，便于定位失败场景。
            with self.subTest(mutation=index):
                # 创建独立合成输入 data，使当前测试可单独修改。
                data = sample()
                # 对合成输入施加当前异常变体，验证检查器会拒绝它。
                mutation(data)
                # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
                with self.assertRaises(InvalidInput):
                    # 核对分层样本、主标注人、独立复核、争议解决和摘要绑定，汇总材料缺口。本次参数为 data。
                    inspect_materials(data)

    # 验证超过 80 条的数组直接被拒绝。
    def test_excessive_array_is_rejected_without_constructing_eighty_metadata_records(self):
        # 创建独立合成输入 data，使当前测试可单独修改。
        data = sample()
        # 准备解析后的输入对象，保存为 data['cases']；取值为 [None] * 81。
        data["cases"] = [None] * 81
        # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
        with self.assertRaises(InvalidInput):
            # 核对分层样本、主标注人、独立复核、争议解决和摘要绑定，汇总材料缺口。本次参数为 data。
            inspect_materials(data)

    # 验证严格解析器拒绝重复键、非有限数和非法 JSON。
    def test_strict_json_decoder_rejects_duplicate_nonfinite_and_malformed_data(self):
        # 逐个处理 (b'{"schemaVersion":1,"schemaVersion":1}', b'{"a":NaN}', b'{"a":Infinity}', b'{}{}', b'\xff', b'[' * 2000) 中的 raw，分别校验并累计结果。
        for raw in (b'{"schemaVersion":1,"schemaVersion":1}', b'{"a":NaN}', b'{"a":Infinity}',
                    b'{}{}', b'\xff', b'[' * 2000):
            # 为当前输入变体记录独立子测试信息，便于定位失败场景。
            with self.subTest(raw_prefix=raw[:8]):
                # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
                with self.assertRaises(InvalidInput):
                    # 在大小限制内严格解析 JSON，统一收敛非法编码、重复键和格式错误。本次参数为 raw。
                    decode(raw)

    # 验证超长整数在进入运行时整数转换前被拒绝。
    def test_overlong_integer_is_rejected_before_runtime_integer_conversion(self):
        # 逐个处理 (33, 5000) 中的 digits，分别校验并累计结果。
        for digits in (33, 5000):
            # 为当前输入变体记录独立子测试信息，便于定位失败场景。
            with self.subTest(digits=digits):
                # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaisesRegex(InvalidInput, '^INVALID_JSON$')。
                with self.assertRaisesRegex(InvalidInput, "^INVALID_JSON$"):
                    # 在大小限制内严格解析 JSON，统一收敛非法编码、重复键和格式错误。本次参数为 b'{"schemaVersion":' + b'9' * digits + b'}'。
                    decode(b'{"schemaVersion":' + b'9' * digits + b'}')


# 集中验证样本及分层复核数量协议。
class GoldenMaterialProtocolTests(unittest.TestCase):
    # 验证数量协议满足仍然只是声明，不等于真实数据集已验证。
    def test_complete_count_protocol_is_only_a_declaration_not_a_dataset_fixture(self):
        # 断言 protocol_complete(TARGET_COUNTS, 80, TARGET_REVIEWS, {}, 'DECLARED_HUMAN') 满足 assertTrue 的预期。
        self.assertTrue(protocol_complete(TARGET_COUNTS, 80, TARGET_REVIEWS, {}, "DECLARED_HUMAN"))

    # 验证即使数量齐全，合成来源仍不能宣称人工材料完整。
    def test_synthetic_origin_never_completes_even_with_complete_counts(self):
        # 断言 protocol_complete(TARGET_COUNTS, 80, TARGET_REVIEWS, {}, 'SYNTHETIC_METADATA') 满足 assertFalse 的预期。
        self.assertFalse(protocol_complete(TARGET_COUNTS, 80, TARGET_REVIEWS, {}, "SYNTHETIC_METADATA"))

    # 验证每个分层的样本数与复核数都必须达标。
    def test_each_stratum_and_its_review_target_are_required(self):
        # 逐个处理 TARGET_COUNTS 中的 stratum，分别校验并累计结果。
        for stratum in TARGET_COUNTS:
            # 为当前输入变体记录独立子测试信息，便于定位失败场景。
            with self.subTest(stratum=stratum, check="cases"):
                # 准备按状态或分层统计的数量，保存为 counts；取值为 dict(TARGET_COUNTS)。
                counts = dict(TARGET_COUNTS)
                # 累计 counts[stratum]，把当前样本的数量或状态纳入统计。
                counts[stratum] -= 1
                # 断言 protocol_complete(counts, 80, TARGET_REVIEWS, {}, 'DECLARED_HUMAN') 满足 assertFalse 的预期。
                self.assertFalse(protocol_complete(counts, 80, TARGET_REVIEWS, {}, "DECLARED_HUMAN"))
            # 为当前输入变体记录独立子测试信息，便于定位失败场景。
            with self.subTest(stratum=stratum, check="reviews"):
                # 准备各分层的有效复核计数，保存为 reviews；取值为 dict(TARGET_REVIEWS)。
                reviews = dict(TARGET_REVIEWS)
                # 累计 reviews[stratum]，把当前样本的数量或状态纳入统计。
                reviews[stratum] -= 1
                # 断言 protocol_complete(TARGET_COUNTS, 80, reviews, {}, 'DECLARED_HUMAN') 满足 assertFalse 的预期。
                self.assertFalse(protocol_complete(TARGET_COUNTS, 80, reviews, {}, "DECLARED_HUMAN"))

    # 验证标注不足或存在记录问题时协议不能判完整。
    def test_incomplete_annotation_or_record_issues_prevent_protocol_completion(self):
        # 断言 protocol_complete(TARGET_COUNTS, 79, TARGET_REVIEWS, {}, 'DECLARED_HUMAN') 满足 assertFalse 的预期。
        self.assertFalse(protocol_complete(TARGET_COUNTS, 79, TARGET_REVIEWS, {}, "DECLARED_HUMAN"))
        # 断言 protocol_complete(TARGET_COUNTS, 80, TARGET_REVIEWS, {'MISSING_ANNOTATION': 1}, 'DECLARED_HUMAN') 满足 assertFalse 的预期。
        self.assertFalse(protocol_complete(TARGET_COUNTS, 80, TARGET_REVIEWS,
                                           {"MISSING_ANNOTATION": 1}, "DECLARED_HUMAN"))


# 集中验证材料检查的普通文件与独占输出边界。
class RetainedGoldenMaterialFileTests(unittest.TestCase):
    # 为每个测试创建独立临时目录及合成文件；夹具保留在临时目录中。
    def setUp(self):
        # 设置 self.root；取值为 Path(tempfile.mkdtemp(prefix='golden-materials-test-')).resolve()。
        self.root = Path(tempfile.mkdtemp(prefix="golden-materials-test-")).resolve()
        # 设置 self.inputs；取值为 self.root / 'backend/tools/retrieval-eval/inputs'。
        self.inputs = self.root / "backend/tools/retrieval-eval/inputs"
        # 设置 self.outputs；取值为 self.root / 'backend/docs/day65/evidence'。
        self.outputs = self.root / "backend/docs/day65/evidence"
        # 创建夹具目录 self.inputs，供后续文件边界检查使用。
        self.inputs.mkdir(parents=True)
        # 创建夹具目录 self.outputs，供后续文件边界检查使用。
        self.outputs.mkdir(parents=True)

    # 验证正常输入和新报告允许访问，已有输出保持不变。
    def test_ordinary_input_and_new_output_are_allowed_but_existing_output_is_preserved(self):
        # 准备经过限制的文件路径，保存为 path；取值为 self.inputs / 'synthetic-materials.json'。
        path = self.inputs / "synthetic-materials.json"
        # 向合成夹具 path 写入测试内容。
        path.write_text(json.dumps(sample()), encoding="utf-8")
        # 准备有大小限制的原始输入字节、解析后的输入对象，保存为 (raw, data)；取值为 read_input(self.root, path)。
        raw, data = read_input(self.root, path)
        # 断言 data 与预期 sample() 相同。
        self.assertEqual(sample(), data)
        # 断言 data 与预期 json.loads(raw) 相同。
        self.assertEqual(json.loads(raw), data)
        # 设置 output；取值为 self.outputs / 'golden-materials-synthetic-test.json'。
        output = self.outputs / "golden-materials-synthetic-test.json"
        # 在允许的证据目录独占创建新报告，避免覆盖已有证据。本次参数为 self.root, output, inspect_materials(data)。
        save_output(self.root, output, inspect_materials(data))
        # 设置 original；取值为 output.read_bytes()。
        original = output.read_bytes()
        # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(FileExistsError)。
        with self.assertRaises(FileExistsError):
            # 在允许的证据目录独占创建新报告，避免覆盖已有证据。本次参数为 self.root, output, {'replacement': True}。
            save_output(self.root, output, {"replacement": True})
        # 断言 output.read_bytes() 与预期 original 相同。
        self.assertEqual(original, output.read_bytes())

    # 验证材料输入大小限制为一 MiB。
    def test_input_is_bounded_to_one_mebibyte(self):
        # 准备经过限制的文件路径，保存为 path；取值为 self.inputs / 'oversized.json'。
        path = self.inputs / "oversized.json"
        # 向合成夹具 path 写入测试内容。
        path.write_bytes(b" " * (1024 * 1024 + 1))
        # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
        with self.assertRaises(InvalidInput):
            # 从允许的输入目录有界读取文件，再按当前工具的 JSON 契约解析。本次参数为 self.root, path。
            read_input(self.root, path)

    # 验证材料输入不能越界或落入认证路径。
    def test_input_cannot_escape_or_use_authentication_paths(self):
        # 逐个处理 (self.root / '.env', self.inputs / '../outside.json', self.outputs / 'evidence.json', self.inputs / '.aws/credentials.json', self.inputs / '.code… 中的 path，分别校验并累计结果。
        for path in (self.root / ".env", self.inputs / "../outside.json", self.outputs / "evidence.json",
                     self.inputs / ".aws/credentials.json", self.inputs / ".codex/auth.json",
                     self.inputs / "nested/.env.json", self.root / "backend/.aws/credentials.json"):
            # 为当前输入变体记录独立子测试信息，便于定位失败场景。
            with self.subTest(path=path.name):
                # Retained synthetic placeholders prove rejection is not merely a missing-file check.
                # 创建夹具目录 path.parent，供后续文件边界检查使用。
                path.parent.mkdir(parents=True, exist_ok=True)
                # 向合成夹具 path 写入测试内容。
                path.write_text("{}", encoding="utf-8")
                # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
                with self.assertRaises(InvalidInput):
                    # 从允许的输入目录有界读取文件，再按当前工具的 JSON 契约解析。本次参数为 self.root, path。
                    read_input(self.root, path)

    # 验证名称以 JSON 结尾的目录也不能当普通文件读取。
    def test_json_named_directory_is_not_an_ordinary_input_file(self):
        # 准备经过限制的文件路径，保存为 path；取值为 self.inputs / 'directory.json'。
        path = self.inputs / "directory.json"
        # 创建夹具目录 path，供后续文件边界检查使用。
        path.mkdir()
        # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
        with self.assertRaises(InvalidInput):
            # 从允许的输入目录有界读取文件，再按当前工具的 JSON 契约解析。本次参数为 self.root, path。
            read_input(self.root, path)

    # 验证输入文件和任一级父目录的链接都被拒绝。
    def test_input_file_and_parent_symlinks_are_rejected(self):
        # 设置 real；取值为 self.inputs / 'real.json'。
        real = self.inputs / "real.json"
        # 向合成夹具 real 写入测试内容。
        real.write_text("{}", encoding="utf-8")
        # 设置 alias；取值为 self.inputs / 'alias.json'。
        alias = self.inputs / "alias.json"
        # 在临时夹具中创建符号链接，验证被测路径检查会拒绝链接。
        alias.symlink_to(real)
        # 准备经过检查的父目录描述符，保存为 parent；取值为 self.inputs / 'parent'。
        parent = self.inputs / "parent"
        # 在临时夹具中创建符号链接，验证被测路径检查会拒绝链接。
        parent.symlink_to(self.inputs, target_is_directory=True)
        # 逐个处理 (alias, parent / 'real.json') 中的 path，分别校验并累计结果。
        for path in (alias, parent / "real.json"):
            # 为当前输入变体记录独立子测试信息，便于定位失败场景。
            with self.subTest(path=path.name):
                # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
                with self.assertRaises(InvalidInput):
                    # 从允许的输入目录有界读取文件，再按当前工具的 JSON 契约解析。本次参数为 self.root, path。
                    read_input(self.root, path)

    # 验证输出报告遵守目录、文件名和符号链接边界。
    def test_output_directory_name_and_symlink_boundaries_are_enforced(self):
        # 设置 real；取值为 self.outputs / 'golden-materials-real.json'。
        real = self.outputs / "golden-materials-real.json"
        # 向合成夹具 real 写入测试内容。
        real.write_text("{}", encoding="utf-8")
        # 设置 alias；取值为 self.outputs / 'golden-materials-alias.json'。
        alias = self.outputs / "golden-materials-alias.json"
        # 在临时夹具中创建符号链接，验证被测路径检查会拒绝链接。
        alias.symlink_to(real)
        # 准备经过检查的父目录描述符，保存为 parent；取值为 self.outputs / 'linked'。
        parent = self.outputs / "linked"
        # 在临时夹具中创建符号链接，验证被测路径检查会拒绝链接。
        parent.symlink_to(self.outputs, target_is_directory=True)
        # 逐个处理 (self.inputs / 'golden-materials-out.json', self.outputs / 'retrieval-metrics-wrong.json', self.outputs / 'old-manifest.json', self.outputs / '..… 中的 path，分别校验并累计结果。
        for path in (self.inputs / "golden-materials-out.json", self.outputs / "retrieval-metrics-wrong.json",
                     self.outputs / "old-manifest.json", self.outputs / "../golden-materials-escape.json",
                     parent / "golden-materials-new.json"):
            # 为当前输入变体记录独立子测试信息，便于定位失败场景。
            with self.subTest(path=path.name):
                # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(InvalidInput)。
                with self.assertRaises(InvalidInput):
                    # 在允许的证据目录独占创建新报告，避免覆盖已有证据。本次参数为 self.root, path, {}。
                    save_output(self.root, path, {})
        # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises((InvalidInput, FileExistsError))。
        with self.assertRaises((InvalidInput, FileExistsError)):
            # 在允许的证据目录独占创建新报告，避免覆盖已有证据。本次参数为 self.root, alias, {}。
            save_output(self.root, alias, {})
        # 断言 real.read_text(encoding='utf-8') 与预期 '{}' 相同。
        self.assertEqual("{}", real.read_text(encoding="utf-8"))


# 仅在命令行直接执行文件时进入主流程，作为模块导入时不启动。
if __name__ == "__main__":
    # 直接运行此文件时启动 unittest 测试入口。
    unittest.main()
