"""Filesystem fixtures stay in the task temp directory; no cleanup/deletion side effects."""
# 引入计算 SHA-256 摘要。
import hashlib
# 引入编解码严格 JSON 数据。
import json
# 引入使用路径对象约束文件边界。
from pathlib import Path
# 引入在系统临时目录创建独立测试夹具。
import tempfile
# 引入组织测试、子场景和断言。
import unittest

# 引入被测证据完整性检查和独占报告写入入口。
from verify_evidence import save_report, verify_manifest


# 集中验证声明文件摘要与证据路径边界。
class EvidenceIntegrityTests(unittest.TestCase):
    # 为每个测试创建独立临时目录及合成文件；夹具保留在临时目录中。
    def setUp(self):
        # 设置 self.root；取值为 Path(tempfile.mkdtemp(prefix='p0-evidence-check-')).resolve()。
        self.root = Path(tempfile.mkdtemp(prefix="p0-evidence-check-")).resolve()
        # 设置 self.evidence；取值为 self.root / 'backend/docs/day65/evidence'。
        self.evidence = self.root / "backend/docs/day65/evidence"
        # 创建夹具目录 self.evidence，供后续文件边界检查使用。
        self.evidence.mkdir(parents=True)
        # 设置 self.source；取值为 self.root / 'backend/smart-mall-app/src/main/java/sample/Service.java'。
        self.source = self.root / "backend/smart-mall-app/src/main/java/sample/Service.java"
        # 创建夹具目录 self.source.parent，供后续文件边界检查使用。
        self.source.parent.mkdir(parents=True)
        # 向合成夹具 self.source 写入测试内容。
        self.source.write_text("class Service {}")
        # 设置 self.artifact；取值为 self.evidence / 'summary.json'。
        self.artifact = self.evidence / "summary.json"
        # 向合成夹具 self.artifact 写入测试内容。
        self.artifact.write_text('{"tests":1}')
        # 设置 self.manifest；取值为 self.evidence / 'fixture-manifest.json'。
        self.manifest = self.evidence / "fixture-manifest.json"
        # 设置 self.data；取值为 {'sources': {str(self.source.relative_to(self.root)): self.sha(self.source)}, 'evidence': {self.artifact.name: self.sha(self.artifact)}}。
        self.data = {"sources": {str(self.source.relative_to(self.root)): self.sha(self.source)},
                     "evidence": {self.artifact.name: self.sha(self.artifact)}}

    # 计算合成测试文件摘要，构造或核对声明值。
    def sha(self, path):
        # 返回合成夹具文件的字节摘要。
        return hashlib.sha256(path.read_bytes()).hexdigest()

    # 把当前合成清单写入夹具文件，再调用被测完整性检查。
    def check(self):
        # 向合成夹具 self.manifest 写入测试内容。
        self.manifest.write_text(json.dumps(self.data))
        # 返回针对当前合成清单的完整性检查结果。
        return verify_manifest(self.root, self.manifest)

    # 验证摘要匹配只说明声明文件一致，不能宣称系统门禁通过。
    def test_matching_files_do_not_claim_system_gate(self):
        # 准备本次检查或被测调用的结果，保存为 result；取值为 self.check()。
        result = self.check()
        # 断言 result['status'] 与预期 'HASHES_MATCH' 相同。
        self.assertEqual("HASHES_MATCH", result["status"])
        # 断言 'gate' 不出现在 result 中。
        self.assertNotIn("gate", result)

    # 验证源码变化后历史证据应标记为源码已变化。
    def test_changed_source_is_not_current_evidence(self):
        # 向合成夹具 self.source 写入测试内容。
        self.source.write_text("class Service { int changed; }")
        # 准备本次检查或被测调用的结果，保存为 result；取值为 self.check()。
        result = self.check()
        # 断言 result['status'] 与预期 'SOURCE_CHANGED' 相同。
        self.assertEqual("SOURCE_CHANGED", result["status"])
        # 断言 result['issues'][0]['reason'] 与预期 'hash_mismatch' 相同。
        self.assertEqual("hash_mismatch", result["issues"][0]["reason"])

    # 验证证据损坏状态优先于源码变化状态。
    def test_corrupt_artifact_takes_priority_over_changed_source(self):
        # 向合成夹具 self.source 写入测试内容。
        self.source.write_text("changed")
        # 向合成夹具 self.artifact 写入测试内容。
        self.artifact.write_text("changed")
        # 断言 self.check()['status'] 与预期 'EVIDENCE_INVALID' 相同。
        self.assertEqual("EVIDENCE_INVALID", self.check()["status"])

    # 验证缺失证据文件必须报告失败。
    def test_missing_artifact_is_not_a_success(self):
        # 设置 self.data['evidence']；取值为 {'absent.json': '0' * 64}。
        self.data["evidence"] = {"absent.json": "0" * 64}
        # 准备本次检查或被测调用的结果，保存为 result；取值为 self.check()。
        result = self.check()
        # 断言 result['status'] 与预期 'EVIDENCE_INVALID' 相同。
        self.assertEqual("EVIDENCE_INVALID", result["status"])
        # 断言 result['issues'][0]['reason'] 与预期 'missing_file' 相同。
        self.assertEqual("missing_file", result["issues"][0]["reason"])

    # 验证缺失或格式错误的摘要分区必须拒绝。
    def test_missing_and_malformed_sections_fail_closed(self):
        # 逐个处理 ({}, {'sources': []}, {'sources': {}, 'evidence': {}}) 中的 data，分别校验并累计结果。
        for data in ({}, {"sources": []}, {"sources": {}, "evidence": {}}):
            # 设置 self.data；取值为 data。
            self.data = data
            # 断言 self.check()['status'] 与预期 'INVALID_MANIFEST' 相同。
            self.assertEqual("INVALID_MANIFEST", self.check()["status"])

    # 验证仅源码快照不能当作测试证据。
    def test_source_only_snapshot_is_not_test_evidence(self):
        # 调用 self.data.pop('evidence')，完成当前输入转换或测试核对。
        self.data.pop("evidence")
        # 断言 self.check()['status'] 与预期 'SOURCE_ONLY' 相同。
        self.assertEqual("SOURCE_ONLY", self.check()["status"])

    # 验证路径穿越和认证路径不能进入允许的读取范围。
    def test_path_traversal_and_secret_path_are_rejected(self):
        # 逐个处理 ('../summary.json', '/private/tmp/secret.json', '../../../../.env') 中的 name，分别校验并累计结果。
        for name in ("../summary.json", "/private/tmp/secret.json", "../../../../.env"):
            # 设置 self.data['evidence']；取值为 {name: '0' * 64}。
            self.data["evidence"] = {name: "0" * 64}
            # 断言 self.check()['status'] 与预期 'EVIDENCE_INVALID' 相同。
            self.assertEqual("EVIDENCE_INVALID", self.check()["status"])
        # 设置 self.data['sources']；取值为 {'backend/.env': '0' * 64}。
        self.data["sources"] = {"backend/.env": "0" * 64}
        # 设置 self.data['evidence']；取值为 {}。
        self.data["evidence"] = {}
        # 断言 self.check()['status'] 与预期 'SOURCE_CHANGED' 相同。
        self.assertEqual("SOURCE_CHANGED", self.check()["status"])

    # 验证即使摘要相同也拒绝符号链接。
    def test_symlink_is_rejected_even_if_hash_matches(self):
        # 设置 alias；取值为 self.evidence / 'alias.json'。
        alias = self.evidence / "alias.json"
        # 在临时夹具中创建符号链接，验证被测路径检查会拒绝链接。
        alias.symlink_to(self.artifact)
        # 设置 self.data['evidence']；取值为 {alias.name: self.sha(self.artifact)}。
        self.data["evidence"] = {alias.name: self.sha(self.artifact)}
        # 断言 self.check()['status'] 与预期 'EVIDENCE_INVALID' 相同。
        self.assertEqual("EVIDENCE_INVALID", self.check()["status"])

    # 验证重复 JSON 键和同时出现的兼容分区不能产生歧义。
    def test_duplicate_json_keys_and_ambiguous_schemas_are_rejected(self):
        # 向合成夹具 self.manifest 写入测试内容。
        self.manifest.write_text('{"sources":{},"sources":{}}')
        # 断言 verify_manifest(self.root, self.manifest)['status'] 与预期 'INVALID_MANIFEST' 相同。
        self.assertEqual("INVALID_MANIFEST", verify_manifest(self.root, self.manifest)["status"])
        # 设置 self.data['sourceSha256']；取值为 self.data['sources']。
        self.data["sourceSha256"] = self.data["sources"]
        # 断言 self.check()['status'] 与预期 'INVALID_MANIFEST' 相同。
        self.assertEqual("INVALID_MANIFEST", self.check()["status"])

    # 验证旧版 src 相对路径仍定位到应用目录内。
    def test_legacy_src_paths_resolve_within_application(self):
        # 设置 self.data['sourceSha256']；取值为 {'src/main/java/sample/Service.java': self.sha(self.source)}。
        self.data["sourceSha256"] = {"src/main/java/sample/Service.java": self.sha(self.source)}
        # 调用 self.data.pop('sources')，完成当前输入转换或测试核对。
        self.data.pop("sources")
        # 设置 self.data['evidenceSha256']；取值为 self.data.pop('evidence')。
        self.data["evidenceSha256"] = self.data.pop("evidence")
        # 断言 self.check()['status'] 与预期 'HASHES_MATCH' 相同。
        self.assertEqual("HASHES_MATCH", self.check()["status"])

    # 验证父目录链接不能重定向清单读取。
    def test_symlinked_parent_directory_cannot_redirect_manifest_reads(self):
        # 设置 alias；取值为 self.evidence / 'alias'。
        alias = self.evidence / "alias"
        # 在临时夹具中创建符号链接，验证被测路径检查会拒绝链接。
        alias.symlink_to(self.evidence, target_is_directory=True)
        # 向合成夹具 self.manifest 写入测试内容。
        self.manifest.write_text(json.dumps(self.data))
        # 调用 verify_manifest 检查当前输入，将结果保存在 result 供后续断言。
        result = verify_manifest(self.root, alias / self.manifest.name)
        # 断言 result['status'] 与预期 'INVALID_MANIFEST' 相同。
        self.assertEqual("INVALID_MANIFEST", result["status"])

    # 验证输出报告不能覆盖现有证据或冒充清单。
    def test_report_output_never_overwrites_existing_evidence(self):
        # 设置 original；取值为 self.artifact.read_text()。
        original = self.artifact.read_text()
        # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(FileExistsError)。
        with self.assertRaises(FileExistsError):
            # 仅在证据目录独占创建 JSON 报告，拒绝清单名称和符号链接。本次参数为 self.root, self.artifact, 'replacement'。
            save_report(self.root, self.artifact, "replacement")
        # 断言 self.artifact.read_text() 与预期 original 相同。
        self.assertEqual(original, self.artifact.read_text())
        # 逐个处理 (self.root / 'outside.json', self.manifest) 中的 output，分别校验并累计结果。
        for output in (self.root / "outside.json", self.manifest):
            # 要求下面的操作抛出指定异常，并在给出正则时核对错误码：self.assertRaises(ValueError)。
            with self.assertRaises(ValueError):
                # 仅在证据目录独占创建 JSON 报告，拒绝清单名称和符号链接。本次参数为 self.root, output, 'replacement'。
                save_report(self.root, output, "replacement")


# 仅在命令行直接执行文件时进入主流程，作为模块导入时不启动。
if __name__ == "__main__":
    # 直接运行此文件时启动 unittest 测试入口。
    unittest.main()
