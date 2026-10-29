"""Offline metadata checks only; retained temporary files, no cleanup or network calls."""
import json
from pathlib import Path
import tempfile
import unittest

from check_golden_materials import (InvalidInput, case_manifest_sha, decode, inspect_materials,
                                    protocol_complete, read_input, save_output)
from score_retrieval import canonical_sha


TARGET_COUNTS = {"PRODUCT_FACT": 20, "POLICY": 15, "REFUSAL_INJECTION": 15,
                 "MCP_REALTIME": 10, "GUIDE": 20}
TARGET_REVIEWS = {"PRODUCT_FACT": 4, "POLICY": 3, "REFUSAL_INJECTION": 3,
                  "MCP_REALTIME": 2, "GUIDE": 4}


def bind(data):
    data["dataset"]["recordsManifestSha256"] = canonical_sha([
        {name: case[name] for name in ("caseId", "stratum", "recordSha256")}
        for case in data["cases"]])
    return data


def sample():
    """Exactly two synthetic metadata records; no question, answer, or actual annotations."""
    data = {"schemaVersion": 1, "origin": "SYNTHETIC_METADATA",
            "dataset": {"datasetId": "synthetic-materials", "version": "v1",
                        "primaryAnnotatorId": "synthetic-primary", "recordsManifestSha256": "0" * 64},
            "freeze": {"dataVersion": "synthetic-data-v1", "indexVersion": "synthetic-index-v1",
                       "chatModelProfile": "synthetic-chat-v1", "embeddingModelProfile": "synthetic-embedding-v1",
                       "promptVersion": "synthetic-prompt-v1", "parametersSha256": "a" * 64},
            "cases": []}
    for identifier, stratum, digest in (("synthetic-case-1", "PRODUCT_FACT", "b" * 64),
                                        ("synthetic-case-2", "POLICY", "c" * 64)):
        data["cases"].append({"caseId": identifier, "stratum": stratum, "recordSha256": digest,
                              "annotation": {"annotatorId": "synthetic-primary", "annotatedOn": "2026-10-27"},
                              "review": {"reviewerId": "synthetic-reviewer", "reviewedOn": "2026-10-28",
                                         "recordSha256": digest, "outcome": "AGREED",
                                         "decisionSha256": "d" * 64, "resolution": None}})
    return bind(data)


class GoldenMaterialSchemaTests(unittest.TestCase):
    def test_case_manifest_binds_only_ordered_record_identity_stratum_and_hash(self):
        data = sample()
        expected = canonical_sha([
            {"caseId": "synthetic-case-1", "stratum": "PRODUCT_FACT", "recordSha256": "b" * 64},
            {"caseId": "synthetic-case-2", "stratum": "POLICY", "recordSha256": "c" * 64}])
        self.assertEqual(expected, case_manifest_sha(data["cases"]))
        data["cases"][0]["review"] = None
        data["cases"][0]["annotation"] = None
        self.assertEqual(expected, case_manifest_sha(data["cases"]))
        data["cases"].reverse()
        self.assertNotEqual(expected, case_manifest_sha(data["cases"]))

    def test_small_synthetic_metadata_never_claims_gate_identity_or_authenticity(self):
        report = inspect_materials(sample())
        self.assertEqual("INCOMPLETE", report["declarationStatus"])
        self.assertEqual("NOT_EVALUATED", report["gate"])
        self.assertEqual("NOT_EVALUATED", report["formalDatasetReview"])
        self.assertEqual("NOT_VERIFIED", report["dataAuthenticity"])
        self.assertEqual("NOT_VERIFIED", report["reviewerIdentity"])
        self.assertEqual({"caseCount": 2, "annotatedCount": 2, "validReviewCount": 2,
                          "requiredCaseCount": 80, "requiredReviewCount": 16}, report["counts"])
        for stratum, required in TARGET_COUNTS.items():
            expected = 1 if stratum in ("PRODUCT_FACT", "POLICY") else 0
            self.assertEqual({"caseCount": expected, "requiredCases": required,
                              "validReviews": expected, "requiredReviews": TARGET_REVIEWS[stratum]},
                             report["coverageByStratum"][stratum])
        self.assertGreater(report["issueCounts"]["SYNTHETIC_DECLARATION"], 0)
        json.dumps(report, allow_nan=False)

    def test_empty_materials_are_structurally_valid_but_incomplete(self):
        data = sample()
        data["cases"] = []
        data["origin"] = "DECLARED_HUMAN"
        report = inspect_materials(bind(data))
        self.assertEqual("INCOMPLETE", report["declarationStatus"])
        self.assertEqual(0, report["counts"]["caseCount"])
        self.assertEqual(0, report["counts"]["annotatedCount"])
        self.assertEqual(0, report["counts"]["validReviewCount"])
        self.assertGreater(report["issueCounts"]["CASE_COUNT_MISMATCH"], 0)

    def test_partial_human_declaration_does_not_claim_complete_materials(self):
        data = sample()
        data["origin"] = "DECLARED_HUMAN"
        report = inspect_materials(data)
        self.assertEqual("INCOMPLETE", report["declarationStatus"])
        self.assertEqual("NOT_VERIFIED", report["dataAuthenticity"])
        self.assertEqual("NOT_VERIFIED", report["reviewerIdentity"])
        self.assertNotIn("SYNTHETIC_DECLARATION", report["issueCounts"])

    def test_missing_annotation_and_review_are_counted_as_material_gaps(self):
        data = sample()
        data["cases"][0].update(annotation=None, review=None)
        report = inspect_materials(data)
        self.assertEqual(1, report["counts"]["annotatedCount"])
        self.assertEqual(1, report["counts"]["validReviewCount"])
        self.assertGreater(report["issueCounts"]["ANNOTATION_MISSING"], 0)
        self.assertNotIn("REVIEW_MISSING", report["issueCounts"])
        self.assertGreater(report["issueCounts"]["STRATUM_REVIEW_SHORTFALL"], 0)

    def test_annotation_without_a_review_is_valid_for_non_sampled_cases(self):
        data = sample()
        data["cases"][0]["review"] = None
        report = inspect_materials(data)
        self.assertEqual(2, report["counts"]["annotatedCount"])
        self.assertEqual(1, report["counts"]["validReviewCount"])
        self.assertNotIn("REVIEW_MISSING", report["issueCounts"])
        self.assertNotIn("ORPHAN_REVIEW", report["issueCounts"])

    def test_invalid_review_metadata_does_not_inflate_valid_review_coverage(self):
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
        for issue, mutation in scenarios:
            with self.subTest(issue=issue):
                data = sample()
                mutation(data["cases"][0])
                report = inspect_materials(data)
                self.assertEqual("INCOMPLETE", report["declarationStatus"])
                self.assertEqual(1, report["counts"]["validReviewCount"])
                self.assertEqual(0, report["coverageByStratum"]["PRODUCT_FACT"]["validReviews"])
                self.assertGreater(report["issueCounts"][issue], 0)

    def test_resolved_review_requires_matching_final_record_and_resolution_date(self):
        for issue, change in (("RESOLUTION_HASH_MISMATCH", {"finalRecordSha256": "e" * 64}),
                              ("RESOLUTION_DATE_MISMATCH", {"resolvedOn": "2026-10-26"})):
            with self.subTest(issue=issue):
                data = sample()
                review = data["cases"][0]["review"]
                review.update(outcome="RESOLVED", reviewedOn="2026-10-29",
                              resolution={"resolvedOn": "2026-10-29", "finalRecordSha256": "b" * 64,
                                          "conclusionSha256": "f" * 64})
                review["resolution"].update(change)
                report = inspect_materials(data)
                self.assertEqual(1, report["counts"]["validReviewCount"])
                self.assertGreater(report["issueCounts"][issue], 0)

    def test_matching_resolved_review_counts_as_valid_without_claiming_complete_dataset(self):
        data = sample()
        data["cases"][0]["review"].update(
            outcome="RESOLVED", reviewedOn="2026-10-29",
            resolution={"resolvedOn": "2026-10-29", "finalRecordSha256": "b" * 64,
                        "conclusionSha256": "e" * 64})
        report = inspect_materials(data)
        self.assertEqual(2, report["counts"]["validReviewCount"])
        self.assertEqual("INCOMPLETE", report["declarationStatus"])
        for issue in ("UNRESOLVED_DISAGREEMENT", "RESOLUTION_MISSING", "RESOLUTION_HASH_MISMATCH",
                      "RESOLUTION_DATE_MISMATCH"):
            self.assertNotIn(issue, report["issueCounts"])

    def test_resolution_may_precede_review_but_cannot_follow_review(self):
        data = sample()
        review = data["cases"][0]["review"]
        review.update(outcome="RESOLVED", reviewedOn="2026-10-29",
                      resolution={"resolvedOn": "2026-10-28", "finalRecordSha256": "b" * 64,
                                  "conclusionSha256": "e" * 64})
        self.assertEqual(2, inspect_materials(data)["counts"]["validReviewCount"])
        review["resolution"]["resolvedOn"] = "2026-10-30"
        report = inspect_materials(data)
        self.assertEqual(1, report["counts"]["validReviewCount"])
        self.assertGreater(report["issueCounts"]["RESOLUTION_DATE_MISMATCH"], 0)

    def test_real_leap_date_is_accepted_and_equal_annotation_review_dates_are_allowed(self):
        data = sample()
        data["cases"][0]["annotation"]["annotatedOn"] = "2028-02-29"
        data["cases"][0]["review"]["reviewedOn"] = "2028-02-29"
        self.assertEqual(2, inspect_materials(data)["counts"]["validReviewCount"])

    def test_unknown_and_missing_fields_rejected_at_every_object_level(self):
        paths = ((), ("dataset",), ("freeze",), ("cases", 0), ("cases", 0, "annotation"),
                 ("cases", 0, "review"), ("cases", 0, "review", "resolution"))
        for path in paths:
            for operation in ("unknown", "missing"):
                with self.subTest(path=path, operation=operation):
                    data = sample()
                    data["cases"][0]["review"].update(
                        outcome="RESOLVED", resolution={"resolvedOn": "2026-10-29",
                                                       "finalRecordSha256": "b" * 64,
                                                       "conclusionSha256": "e" * 64})
                    value = data
                    for key in path:
                        value = value[key]
                    if operation == "unknown":
                        value["untrustedQuestionText"] = "synthetic field must be rejected"
                    else:
                        value.pop(next(iter(value)))
                    with self.assertRaises(InvalidInput):
                        inspect_materials(data)

    def test_wrong_container_types_and_boolean_schema_are_rejected(self):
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
        for index, mutation in enumerate(mutations):
            with self.subTest(mutation=index):
                data = sample()
                mutation(data)
                with self.assertRaises(InvalidInput):
                    inspect_materials(data)
        for value in (None, [], "metadata", True):
            with self.subTest(root_type=type(value)):
                with self.assertRaises(InvalidInput):
                    inspect_materials(value)

    def test_identifiers_follow_existing_strict_token_contract(self):
        paths = (("dataset", "datasetId"), ("dataset", "version"), ("dataset", "primaryAnnotatorId"),
                 ("freeze", "dataVersion"), ("freeze", "indexVersion"), ("freeze", "chatModelProfile"),
                 ("freeze", "embeddingModelProfile"), ("freeze", "promptVersion"),
                 ("cases", 0, "caseId"), ("cases", 0, "annotation", "annotatorId"),
                 ("cases", 0, "review", "reviewerId"))
        for path in paths:
            for invalid in ("", " space ", "user\n", "x" * 129, 1, True):
                with self.subTest(path=path, invalid_type=type(invalid)):
                    data = sample()
                    value = data
                    for key in path[:-1]:
                        value = value[key]
                    value[path[-1]] = invalid
                    with self.assertRaises(InvalidInput):
                        inspect_materials(data)

    def test_all_hash_fields_require_lowercase_64_hex_characters(self):
        paths = (("dataset", "recordsManifestSha256"), ("freeze", "parametersSha256"),
                 ("cases", 0, "recordSha256"), ("cases", 0, "review", "recordSha256"),
                 ("cases", 0, "review", "decisionSha256"),
                 ("cases", 0, "review", "resolution", "finalRecordSha256"),
                 ("cases", 0, "review", "resolution", "conclusionSha256"))
        for path in paths:
            for invalid in ("A" * 64, "g" * 64, "a" * 63, "a" * 65, 1, None):
                with self.subTest(path=path, invalid_type=type(invalid)):
                    data = sample()
                    data["cases"][0]["review"].update(
                        outcome="RESOLVED", resolution={"resolvedOn": "2026-10-29",
                                                       "finalRecordSha256": "b" * 64,
                                                       "conclusionSha256": "e" * 64})
                    value = data
                    for key in path[:-1]:
                        value = value[key]
                    value[path[-1]] = invalid
                    with self.assertRaises(InvalidInput):
                        inspect_materials(data)

    def test_dates_are_real_exact_iso_calendar_dates(self):
        paths = (("cases", 0, "annotation", "annotatedOn"), ("cases", 0, "review", "reviewedOn"),
                 ("cases", 0, "review", "resolution", "resolvedOn"))
        for path in paths:
            for invalid in ("2026-02-29", "2026-13-01", "2026-10-32", "2026-1-01", "20261029",
                            "2026-10-29T00:00:00", "2026-10-29\n", 1, None):
                with self.subTest(path=path, invalid_type=type(invalid)):
                    data = sample()
                    data["cases"][0]["review"].update(
                        outcome="RESOLVED", resolution={"resolvedOn": "2026-10-29",
                                                       "finalRecordSha256": "b" * 64,
                                                       "conclusionSha256": "e" * 64})
                    value = data
                    for key in path[:-1]:
                        value = value[key]
                    value[path[-1]] = invalid
                    with self.assertRaises(InvalidInput):
                        inspect_materials(data)

    def test_duplicate_case_ids_or_record_hashes_cannot_inflate_coverage(self):
        for field in ("caseId", "recordSha256"):
            with self.subTest(field=field):
                data = sample()
                data["cases"][1][field] = data["cases"][0][field]
                bind(data)
                with self.assertRaises(InvalidInput):
                    inspect_materials(data)

    def test_binding_rejects_identity_stratum_hash_or_order_drift(self):
        mutations = (lambda d: d["cases"][0].update(caseId="changed-case"),
                     lambda d: d["cases"][0].update(stratum="GUIDE"),
                     lambda d: d["cases"][0].update(recordSha256="e" * 64),
                     lambda d: d["cases"].reverse())
        for index, mutation in enumerate(mutations):
            with self.subTest(mutation=index):
                data = sample()
                mutation(data)
                with self.assertRaises(InvalidInput):
                    inspect_materials(data)

    def test_excessive_array_is_rejected_without_constructing_eighty_metadata_records(self):
        data = sample()
        data["cases"] = [None] * 81
        with self.assertRaises(InvalidInput):
            inspect_materials(data)

    def test_strict_json_decoder_rejects_duplicate_nonfinite_and_malformed_data(self):
        for raw in (b'{"schemaVersion":1,"schemaVersion":1}', b'{"a":NaN}', b'{"a":Infinity}',
                    b'{}{}', b'\xff', b'[' * 2000):
            with self.subTest(raw_prefix=raw[:8]):
                with self.assertRaises(InvalidInput):
                    decode(raw)

    def test_overlong_integer_is_rejected_before_runtime_integer_conversion(self):
        for digits in (33, 5000):
            with self.subTest(digits=digits):
                with self.assertRaisesRegex(InvalidInput, "^INVALID_JSON$"):
                    decode(b'{"schemaVersion":' + b'9' * digits + b'}')


class GoldenMaterialProtocolTests(unittest.TestCase):
    def test_complete_count_protocol_is_only_a_declaration_not_a_dataset_fixture(self):
        self.assertTrue(protocol_complete(TARGET_COUNTS, 80, TARGET_REVIEWS, {}, "DECLARED_HUMAN"))

    def test_synthetic_origin_never_completes_even_with_complete_counts(self):
        self.assertFalse(protocol_complete(TARGET_COUNTS, 80, TARGET_REVIEWS, {}, "SYNTHETIC_METADATA"))

    def test_each_stratum_and_its_review_target_are_required(self):
        for stratum in TARGET_COUNTS:
            with self.subTest(stratum=stratum, check="cases"):
                counts = dict(TARGET_COUNTS)
                counts[stratum] -= 1
                self.assertFalse(protocol_complete(counts, 80, TARGET_REVIEWS, {}, "DECLARED_HUMAN"))
            with self.subTest(stratum=stratum, check="reviews"):
                reviews = dict(TARGET_REVIEWS)
                reviews[stratum] -= 1
                self.assertFalse(protocol_complete(TARGET_COUNTS, 80, reviews, {}, "DECLARED_HUMAN"))

    def test_incomplete_annotation_or_record_issues_prevent_protocol_completion(self):
        self.assertFalse(protocol_complete(TARGET_COUNTS, 79, TARGET_REVIEWS, {}, "DECLARED_HUMAN"))
        self.assertFalse(protocol_complete(TARGET_COUNTS, 80, TARGET_REVIEWS,
                                           {"MISSING_ANNOTATION": 1}, "DECLARED_HUMAN"))


class RetainedGoldenMaterialFileTests(unittest.TestCase):
    def setUp(self):
        self.root = Path(tempfile.mkdtemp(prefix="golden-materials-test-")).resolve()
        self.inputs = self.root / "backend/tools/retrieval-eval/inputs"
        self.outputs = self.root / "backend/docs/day65/evidence"
        self.inputs.mkdir(parents=True)
        self.outputs.mkdir(parents=True)

    def test_ordinary_input_and_new_output_are_allowed_but_existing_output_is_preserved(self):
        path = self.inputs / "synthetic-materials.json"
        path.write_text(json.dumps(sample()), encoding="utf-8")
        raw, data = read_input(self.root, path)
        self.assertEqual(sample(), data)
        self.assertEqual(json.loads(raw), data)
        output = self.outputs / "golden-materials-synthetic-test.json"
        save_output(self.root, output, inspect_materials(data))
        original = output.read_bytes()
        with self.assertRaises(FileExistsError):
            save_output(self.root, output, {"replacement": True})
        self.assertEqual(original, output.read_bytes())

    def test_input_is_bounded_to_one_mebibyte(self):
        path = self.inputs / "oversized.json"
        path.write_bytes(b" " * (1024 * 1024 + 1))
        with self.assertRaises(InvalidInput):
            read_input(self.root, path)

    def test_input_cannot_escape_or_use_authentication_paths(self):
        for path in (self.root / ".env", self.inputs / "../outside.json", self.outputs / "evidence.json",
                     self.inputs / ".aws/credentials.json", self.inputs / ".codex/auth.json",
                     self.inputs / "nested/.env.json", self.root / "backend/.aws/credentials.json"):
            with self.subTest(path=path.name):
                # Retained synthetic placeholders prove rejection is not merely a missing-file check.
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text("{}", encoding="utf-8")
                with self.assertRaises(InvalidInput):
                    read_input(self.root, path)

    def test_json_named_directory_is_not_an_ordinary_input_file(self):
        path = self.inputs / "directory.json"
        path.mkdir()
        with self.assertRaises(InvalidInput):
            read_input(self.root, path)

    def test_input_file_and_parent_symlinks_are_rejected(self):
        real = self.inputs / "real.json"
        real.write_text("{}", encoding="utf-8")
        alias = self.inputs / "alias.json"
        alias.symlink_to(real)
        parent = self.inputs / "parent"
        parent.symlink_to(self.inputs, target_is_directory=True)
        for path in (alias, parent / "real.json"):
            with self.subTest(path=path.name):
                with self.assertRaises(InvalidInput):
                    read_input(self.root, path)

    def test_output_directory_name_and_symlink_boundaries_are_enforced(self):
        real = self.outputs / "golden-materials-real.json"
        real.write_text("{}", encoding="utf-8")
        alias = self.outputs / "golden-materials-alias.json"
        alias.symlink_to(real)
        parent = self.outputs / "linked"
        parent.symlink_to(self.outputs, target_is_directory=True)
        for path in (self.inputs / "golden-materials-out.json", self.outputs / "retrieval-metrics-wrong.json",
                     self.outputs / "old-manifest.json", self.outputs / "../golden-materials-escape.json",
                     parent / "golden-materials-new.json"):
            with self.subTest(path=path.name):
                with self.assertRaises(InvalidInput):
                    save_output(self.root, path, {})
        with self.assertRaises((InvalidInput, FileExistsError)):
            save_output(self.root, alias, {})
        self.assertEqual("{}", real.read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
