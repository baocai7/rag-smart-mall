"""Filesystem fixtures stay in the task temp directory; no cleanup/deletion side effects."""
import hashlib
import json
from pathlib import Path
import tempfile
import unittest

from verify_evidence import save_report, verify_manifest


class EvidenceIntegrityTests(unittest.TestCase):
    def setUp(self):
        self.root = Path(tempfile.mkdtemp(prefix="p0-evidence-check-")).resolve()
        self.evidence = self.root / "backend/docs/day65/evidence"
        self.evidence.mkdir(parents=True)
        self.source = self.root / "backend/smart-mall-app/src/main/java/sample/Service.java"
        self.source.parent.mkdir(parents=True)
        self.source.write_text("class Service {}")
        self.artifact = self.evidence / "summary.json"
        self.artifact.write_text('{"tests":1}')
        self.manifest = self.evidence / "fixture-manifest.json"
        self.data = {"sources": {str(self.source.relative_to(self.root)): self.sha(self.source)},
                     "evidence": {self.artifact.name: self.sha(self.artifact)}}

    def sha(self, path):
        return hashlib.sha256(path.read_bytes()).hexdigest()

    def check(self):
        self.manifest.write_text(json.dumps(self.data))
        return verify_manifest(self.root, self.manifest)

    def test_matching_files_do_not_claim_system_gate(self):
        result = self.check()
        self.assertEqual("HASHES_MATCH", result["status"])
        self.assertNotIn("gate", result)

    def test_changed_source_is_not_current_evidence(self):
        self.source.write_text("class Service { int changed; }")
        result = self.check()
        self.assertEqual("SOURCE_CHANGED", result["status"])
        self.assertEqual("hash_mismatch", result["issues"][0]["reason"])

    def test_corrupt_artifact_takes_priority_over_changed_source(self):
        self.source.write_text("changed")
        self.artifact.write_text("changed")
        self.assertEqual("EVIDENCE_INVALID", self.check()["status"])

    def test_missing_artifact_is_not_a_success(self):
        self.data["evidence"] = {"absent.json": "0" * 64}
        result = self.check()
        self.assertEqual("EVIDENCE_INVALID", result["status"])
        self.assertEqual("missing_file", result["issues"][0]["reason"])

    def test_missing_and_malformed_sections_fail_closed(self):
        for data in ({}, {"sources": []}, {"sources": {}, "evidence": {}}):
            self.data = data
            self.assertEqual("INVALID_MANIFEST", self.check()["status"])

    def test_source_only_snapshot_is_not_test_evidence(self):
        self.data.pop("evidence")
        self.assertEqual("SOURCE_ONLY", self.check()["status"])

    def test_path_traversal_and_secret_path_are_rejected(self):
        for name in ("../summary.json", "/private/tmp/secret.json", "../../../../.env"):
            self.data["evidence"] = {name: "0" * 64}
            self.assertEqual("EVIDENCE_INVALID", self.check()["status"])
        self.data["sources"] = {"backend/.env": "0" * 64}
        self.data["evidence"] = {}
        self.assertEqual("SOURCE_CHANGED", self.check()["status"])

    def test_symlink_is_rejected_even_if_hash_matches(self):
        alias = self.evidence / "alias.json"
        alias.symlink_to(self.artifact)
        self.data["evidence"] = {alias.name: self.sha(self.artifact)}
        self.assertEqual("EVIDENCE_INVALID", self.check()["status"])

    def test_duplicate_json_keys_and_ambiguous_schemas_are_rejected(self):
        self.manifest.write_text('{"sources":{},"sources":{}}')
        self.assertEqual("INVALID_MANIFEST", verify_manifest(self.root, self.manifest)["status"])
        self.data["sourceSha256"] = self.data["sources"]
        self.assertEqual("INVALID_MANIFEST", self.check()["status"])

    def test_legacy_src_paths_resolve_within_application(self):
        self.data["sourceSha256"] = {"src/main/java/sample/Service.java": self.sha(self.source)}
        self.data.pop("sources")
        self.data["evidenceSha256"] = self.data.pop("evidence")
        self.assertEqual("HASHES_MATCH", self.check()["status"])

    def test_symlinked_parent_directory_cannot_redirect_manifest_reads(self):
        alias = self.evidence / "alias"
        alias.symlink_to(self.evidence, target_is_directory=True)
        self.manifest.write_text(json.dumps(self.data))
        result = verify_manifest(self.root, alias / self.manifest.name)
        self.assertEqual("INVALID_MANIFEST", result["status"])

    def test_report_output_never_overwrites_existing_evidence(self):
        original = self.artifact.read_text()
        with self.assertRaises(FileExistsError):
            save_report(self.root, self.artifact, "replacement")
        self.assertEqual(original, self.artifact.read_text())
        for output in (self.root / "outside.json", self.manifest):
            with self.assertRaises(ValueError):
                save_report(self.root, output, "replacement")


if __name__ == "__main__":
    unittest.main()
