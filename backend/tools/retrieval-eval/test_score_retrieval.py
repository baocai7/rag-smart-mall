"""Synthetic in-memory rankings and retained temporary files; no cleanup or network calls."""
import copy
import json
import math
from pathlib import Path
import tempfile
import unittest

from score_retrieval import (InvalidInput, canonical_sha, case_metrics, decode, read_input,
                             save_output, score)


def sample():
    data = {"schemaVersion": 1,
            "dataset": {"datasetId": "synthetic", "version": "v1", "cases": [
                {"caseId": "fact", "relevantSourceIds": ["11", "12"]},
                {"caseId": "no-evidence", "relevantSourceIds": []}]},
            "frozen": {"dataVersion": "demo-v1", "indexVersion": "index-v1",
                       "chatModelProfile": "synthetic-chat-v1", "embeddingModelProfile": "synthetic-embedding-v1",
                       "promptVersion": "prompt-v1", "parametersSha256": "a" * 64, "retriever": "RRF"}, "runs": []}
    binding = canonical_sha({"dataset": data["dataset"], "frozen": data["frozen"]})
    for i in range(4):
        data["runs"].append({"runId": "run-" + str(i), "phase": "WARMUP" if i == 0 else "MEASURED",
                             "bindingSha256": binding, "cases": [
                                 {"caseId": "fact", "traceId": "trace-" + str(i) + "-fact", "status": "SUCCESS",
                                  "sourceIds": ["99", "11", "11", "12"], "latencyMs": 10},
                                 {"caseId": "no-evidence", "traceId": "trace-" + str(i) + "-none", "status": "SUCCESS",
                                  "sourceIds": [], "latencyMs": 9}]})
    return data


class RetrievalMetricsTests(unittest.TestCase):
    def test_known_ranking_has_hand_calculated_metrics(self):
        result = case_metrics({"11", "12"}, ["99", "11", "11", "12"], 5)
        self.assertEqual(1, result["recallAt5"])
        self.assertEqual(0.5, result["mrrObserved"])
        expected = (1 / math.log2(3) + 1 / math.log2(5)) / (1 + 1 / math.log2(3))
        self.assertAlmostEqual(expected, result["ndcgAtK"])

    def test_duplicate_chunks_preserve_original_rank_and_never_double_credit(self):
        result = case_metrics({"11", "12"}, ["11", "11", "11", "11", "11", "12"], 5)
        self.assertEqual(0.5, result["recallAt5"])
        self.assertAlmostEqual(1 / (1 + 1 / math.log2(3)), result["ndcgAtK"])
        self.assertEqual(1, result["mrrObserved"])

    def test_missing_and_perfect_rankings(self):
        self.assertEqual({"recallAt5": 0.0, "mrrObserved": 0.0, "ndcgAtK": 0.0},
                         case_metrics({"11"}, [], 5))
        self.assertEqual({"recallAt5": 1.0, "mrrObserved": 1.0, "ndcgAtK": 1.0},
                         case_metrics({"11", "12"}, ["11", "12"], 5))

    def test_recall_denominator_is_all_judgments_not_the_cutoff(self):
        result = case_metrics({str(i) for i in range(1, 11)}, [str(i) for i in range(1, 7)], 3)
        self.assertEqual(0.5, result["recallAt5"])
        self.assertEqual(1, result["ndcgAtK"])

    def test_mrr_is_limited_to_observed_window_and_not_ndcg_cutoff(self):
        self.assertEqual(1 / 6, case_metrics({"11"}, ["99"] * 5 + ["11"], 3)["mrrObserved"])
        self.assertEqual(0, case_metrics({"11"}, ["99"] * 5 + ["11"], 3)["ndcgAtK"])

    def test_no_expected_evidence_is_undefined_not_a_perfect_retrieval_score(self):
        self.assertTrue(all(value is None for value in case_metrics(set(), [], 5).values()))
        result = score(sample())
        self.assertEqual(1, result["judgedCaseCount"])
        self.assertEqual(1, result["runs"][0]["judgedSuccessCount"])
        self.assertEqual(0.5, result["runs"][0]["noResultRateAmongSuccesses"])
        self.assertEqual("NOT_EVALUATED", result["formalDatasetReview"])

    def test_dependency_failure_is_separate_and_reduces_adjusted_scores(self):
        data = sample()
        data["runs"][1]["cases"][0].update(status="DEPENDENCY_FAILURE", sourceIds=[])
        run = score(data)["runs"][1]
        self.assertEqual(1, run["dependencyFailureCount"])
        self.assertEqual(0.5, run["errorRate"])
        self.assertIsNone(run["successfulJudgedMacro"]["recallAt5"])
        self.assertEqual(0, run["serviceAdjustedJudgedMacro"]["recallAt5"])
        self.assertEqual(1, run["noResultRateAmongSuccesses"])
        self.assertIsNone(run["cases"][0]["recallAt5"])

    def test_all_failures_do_not_masquerade_as_empty_success_or_nan(self):
        data = sample()
        for case in data["runs"][1]["cases"]:
            case.update(status="DEPENDENCY_FAILURE", sourceIds=[])
        run = score(data)["runs"][1]
        self.assertEqual(0, run["successfulEmptyCount"])
        self.assertEqual(1, run["errorRate"])
        self.assertIsNone(run["noResultRateAmongSuccesses"])
        json.dumps(score(data), allow_nan=False)

    def test_warmup_excluded_and_three_repetitions_report_median_range(self):
        data = sample()
        data["runs"][0]["cases"][0]["sourceIds"] = []
        data["runs"][1]["cases"][0]["sourceIds"] = []
        data["runs"][2]["cases"][0]["sourceIds"] = ["11"]
        result = score(data)
        self.assertEqual("SATISFIED", result["repetitionProtocol"])
        self.assertEqual({"contributingRuns": 3, "median": 0.5, "min": 0.0, "max": 1.0},
                         result["aggregateMeasured"]["successfulJudgedMacro"]["recallAt5"])
        self.assertEqual("NOT_EVALUATED", result["gate"])

    def test_insufficient_repetitions_never_claim_formal_protocol_completion(self):
        data = sample()
        data["runs"] = data["runs"][:2]
        self.assertEqual("INSUFFICIENT_RUNS", score(data)["repetitionProtocol"])
        data["runs"] = data["runs"][:1]
        self.assertEqual(0, score(data)["aggregateMeasured"]["errorRate"]["contributingRuns"])

    def test_missing_extra_or_repeated_cases_rejected(self):
        for mutation in (lambda rows: rows.pop(), lambda rows: rows.append(copy.deepcopy(rows[0])),
                         lambda rows: rows[0].update(caseId="unexpected")):
            data = sample()
            mutation(data["runs"][0]["cases"])
            with self.assertRaisesRegex(InvalidInput, "CASE_COVERAGE_MISMATCH"):
                score(data)

    def test_reused_runs_or_traces_cannot_inflate_repetitions(self):
        data = sample()
        data["runs"][1]["runId"] = data["runs"][0]["runId"]
        with self.assertRaisesRegex(InvalidInput, "DUPLICATE_RUN"):
            score(data)
        data = sample()
        data["runs"][1]["cases"][0]["traceId"] = data["runs"][0]["cases"][0]["traceId"]
        with self.assertRaisesRegex(InvalidInput, "REUSED_TRACE"):
            score(data)

    def test_frozen_parameters_dataset_or_expected_sources_cannot_silently_drift(self):
        for mutation in (lambda data: data["frozen"].update(indexVersion="index-v2"),
                         lambda data: data["dataset"].update(version="v2"),
                         lambda data: data["dataset"]["cases"][0].update(relevantSourceIds=["13"])):
            data = sample()
            mutation(data)
            with self.assertRaisesRegex(InvalidInput, "BINDING_MISMATCH"):
                score(data)

    def test_late_warmup_is_rejected(self):
        data = sample()
        data["runs"][2]["phase"] = "WARMUP"
        with self.assertRaisesRegex(InvalidInput, "LATE_WARMUP"):
            score(data)

    def test_single_retriever_is_frozen_and_mixed_or_changed_retriever_rejected(self):
        data = sample()
        data["frozen"]["retriever"] = "BM25+KNN"
        with self.assertRaisesRegex(InvalidInput, "INVALID_RETRIEVER"):
            score(data)
        data["frozen"]["retriever"] = "BM25"
        with self.assertRaisesRegex(InvalidInput, "BINDING_MISMATCH"):
            score(data)

    def test_duplicate_dataset_cases_cannot_inflate_judgment_denominators(self):
        data = sample()
        data["dataset"]["cases"].append(copy.deepcopy(data["dataset"]["cases"][0]))
        with self.assertRaisesRegex(InvalidInput, "DUPLICATE_CASE"):
            score(data)

    def test_failure_with_hits_and_unknown_status_are_rejected(self):
        for status in ("DEPENDENCY_FAILURE", "TIMEOUT", ""):
            data = sample()
            data["runs"][0]["cases"][0]["status"] = status
            with self.assertRaises(InvalidInput):
                score(data)

    def test_noncanonical_source_ids_and_duplicate_judgments_are_rejected(self):
        for value in (11, True, "01", "0", "18446744073709551616", "11\n"):
            data = sample()
            data["runs"][0]["cases"][0]["sourceIds"] = [value]
            with self.assertRaisesRegex(InvalidInput, "INVALID_SOURCE_ID"):
                score(data)
        data = sample()
        data["dataset"]["cases"][0]["relevantSourceIds"] = ["11", "11"]
        with self.assertRaisesRegex(InvalidInput, "DUPLICATE_JUDGMENT"):
            score(data)

    def test_unknown_fields_missing_fields_and_boolean_integers_are_rejected(self):
        mutations = [lambda d: d.update(schemaVersion=True), lambda d: d.update(secret="not-accepted"),
                     lambda d: d["frozen"].pop("promptVersion"),
                     lambda d: d["runs"][0]["cases"][0].update(latencyMs=True),
                     lambda d: d["runs"][0]["cases"][0].update(latencyMs=-1)]
        for mutation in mutations:
            data = sample()
            mutation(data)
            with self.assertRaises(InvalidInput):
                score(data)
        for k in (True, 0, 1001, 5.5):
            with self.assertRaises(InvalidInput):
                score(sample(), k)

    def test_duplicate_json_nonfinite_trailing_malformed_and_oversize_rejected(self):
        for raw in (b'{"schemaVersion":1,"schemaVersion":1}', b'{"a":NaN}', b'{"a":Infinity}',
                    b'{}{}', b'\xff', b'[' * 2000, b' ' * (10 * 1024 * 1024 + 1)):
            with self.assertRaises(InvalidInput):
                decode(raw)

    def test_case_order_does_not_affect_macro_scores(self):
        data = sample()
        before = score(data)
        for run in data["runs"]:
            run["cases"].reverse()
        self.assertEqual(before["aggregateMeasured"], score(data)["aggregateMeasured"])


class RetainedFileTests(unittest.TestCase):
    def setUp(self):
        self.root = Path(tempfile.mkdtemp(prefix="retrieval-metrics-test-")).resolve()
        self.inputs = self.root / "backend/tools/retrieval-eval/inputs"
        self.outputs = self.root / "backend/docs/day65/evidence"
        self.inputs.mkdir(parents=True)
        self.outputs.mkdir(parents=True)

    def test_ordinary_input_and_exclusive_output(self):
        path = self.inputs / "sample.json"
        path.write_text(json.dumps(sample()), encoding="utf-8")
        raw, data = read_input(self.root, path)
        self.assertEqual(sample(), data)
        self.assertGreater(len(raw), 0)
        output = self.outputs / "retrieval-metrics-synthetic.json"
        save_output(self.root, output, score(data))
        original = output.read_bytes()
        with self.assertRaises(FileExistsError):
            save_output(self.root, output, {"replacement": True})
        self.assertEqual(original, output.read_bytes())

    def test_paths_cannot_read_auth_files_or_escape_inputs(self):
        for path in (self.root / ".env", self.inputs / "../outside.json",
                     self.root / "backend/.aws/credentials.json", self.outputs / "evidence.json"):
            with self.assertRaises(InvalidInput):
                read_input(self.root, path)

    def test_input_symlink_and_parent_symlink_rejected(self):
        real = self.inputs / "real.json"
        real.write_text("{}")
        alias = self.inputs / "alias.json"
        alias.symlink_to(real)
        with self.assertRaisesRegex(InvalidInput, "SYMLINK_PATH"):
            read_input(self.root, alias)
        parent = self.inputs / "parent"
        parent.symlink_to(self.inputs, target_is_directory=True)
        with self.assertRaisesRegex(InvalidInput, "SYMLINK_PATH"):
            read_input(self.root, parent / "real.json")

    def test_output_boundary_name_and_symlink_rejected(self):
        real = self.outputs / "retrieval-metrics-real.json"
        real.write_text("{}")
        alias = self.outputs / "retrieval-metrics-alias.json"
        alias.symlink_to(real)
        for path in (self.inputs / "retrieval-metrics-out.json", self.outputs / "old-manifest.json", alias):
            with self.assertRaises(InvalidInput):
                save_output(self.root, path, {})
        self.assertEqual("{}", real.read_text())


if __name__ == "__main__":
    unittest.main()
