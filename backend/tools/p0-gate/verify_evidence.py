#!/usr/bin/env python3
"""Check declared source/evidence hashes. This does not decide the P0 system gate."""
# 引入解析命令行参数。
import argparse
# 引入按状态或分层累计数量。
from collections import Counter
# 引入检查真实日期或输出 UTC 检查时间。
from datetime import datetime, timezone
# 引入计算 SHA-256 摘要。
import hashlib
# 引入编解码严格 JSON 数据。
import json
# 引入使用路径对象约束文件边界。
from pathlib import Path
# 引入执行字段和文件名的格式校验。
import re


# 设置 SOURCE_KEYS；取值为 ('sources', 'sourceSha256', 'finalSourceSha256')。
SOURCE_KEYS = ("sources", "sourceSha256", "finalSourceSha256")
# 设置 EVIDENCE_KEYS；取值为 ('evidence', 'evidenceSha256')。
EVIDENCE_KEYS = ("evidence", "evidenceSha256")
# 设置 EVIDENCE_DIRS；取值为 ('backend/docs/day64/evidence', 'backend/docs/day65/evidence')。
EVIDENCE_DIRS = ("backend/docs/day64/evidence", "backend/docs/day65/evidence")


# 构造 JSON 对象时拒绝重复键，避免后值悄悄覆盖前值。
def unique_object(pairs):
    # 准备本次检查或被测调用的结果，保存为 result；取值为 {}。
    result = {}
    # 逐个处理 pairs 中的 (key, value)，分别校验并累计结果。
    for key, value in pairs:
        # 当 key in result 时处理此分支，具体结果由下面的语句确定。
        if key in result:
            # 抛出 ValueError('duplicate JSON key')，拒绝当前非法输入或结束命令行入口。
            raise ValueError("duplicate JSON key")
        # 准备本次检查或被测调用的结果，保存为 result[key]；取值为 value。
        result[key] = value
    # 返回不含重复键的 JSON 对象。
    return result


# 读取声明文件的字节并计算 SHA-256，供证据完整性比较。
def digest(path):
    # 返回当前文件内容的 SHA-256 十六进制摘要。
    return hashlib.sha256(path.read_bytes()).hexdigest()


# 判断路径是否位于指定目录内，路径关系不成立时返回假。
def contained(path, directory):
    # 捕获本段可能出现的解析或文件异常，在下方转成受控诊断或释放资源。
    try:
        # 调用 path.relative_to(directory)，完成当前输入转换或测试核对。
        path.relative_to(directory)
        # 路径位于指定目录内返回 True；无法建立父子关系时返回 False。
        return True
    except ValueError:
        # 路径位于指定目录内返回 True；无法建立父子关系时返回 False。
        return False


# 限定源码和证据的目录与后缀，拒绝越界、链接及缺失文件。
def checked_path(root, manifest, name, source):
    # 当 not isinstance(name, str) or not name or Path(name).is_absolute() or ('..' in Path(name).parts) 时处理此分支，具体结果由下面的语句确定。
    if not isinstance(name, str) or not name or Path(name).is_absolute() or ".." in Path(name).parts:
        # 抛出 ValueError('unsafe path')，拒绝当前非法输入或结束命令行入口。
        raise ValueError("unsafe path")
    # 当 source 时处理此分支，具体结果由下面的语句确定。
    if source:
        # 准备相对于允许根目录的路径，保存为 relative；取值为 'backend/smart-mall-app/' + name if name.startswith('src/') else name。
        relative = "backend/smart-mall-app/" + name if name.startswith("src/") else name
        # 准备经过限制的文件路径，保存为 path；取值为 root / relative。
        path = root / relative
        # 准备是否为允许的 Java 源文件，保存为 java_source；取值为 relative.startswith(('backend/smart-mall-app/src/', 'backend/mall-ops-mcp/src/')) and path.suffix == '.java'。
        java_source = relative.startswith(("backend/smart-mall-app/src/", "backend/mall-ops-mcp/src/")) and path.suffix == ".java"
        # 准备是否为允许的数据库迁移文件，保存为 migration；取值为 relative.startswith('backend/smart-mall-app/src/main/resources/db/migration/') and path.suffix == '.sql'。
        migration = relative.startswith("backend/smart-mall-app/src/main/resources/db/migration/") and path.suffix == ".sql"
        # 准备是否为允许的 Maven 构建文件，保存为 build；取值为 relative in ('backend/pom.xml', 'backend/smart-mall-app/pom.xml', 'backend/mall-ops-mcp/pom.xml')。
        build = relative in ("backend/pom.xml", "backend/smart-mall-app/pom.xml", "backend/mall-ops-mcp/pom.xml")
        # 当 not (java_source or migration or build) 时处理此分支，具体结果由下面的语句确定。
        if not (java_source or migration or build):
            # 抛出 ValueError('source is outside approved Java/build/migration scope')，拒绝当前非法输入或结束命令行入口。
            raise ValueError("source is outside approved Java/build/migration scope")
        # 准备当前路径的允许边界，保存为 boundary；取值为 root / 'backend'。
        boundary = root / "backend"
    else:
        # 准备经过限制的文件路径，保存为 path；取值为 manifest.parent / name。
        path = manifest.parent / name
        # 准备当前路径的允许边界，保存为 boundary；取值为 manifest.parent。
        boundary = manifest.parent
        # 当 path.suffix not in ('.json', '.txt') 时处理此分支，具体结果由下面的语句确定。
        if path.suffix not in (".json", ".txt"):
            # 抛出 ValueError('unsupported evidence type')，拒绝当前非法输入或结束命令行入口。
            raise ValueError("unsupported evidence type")
    # 准备解析后的绝对路径，保存为 resolved；取值为 path.resolve()。
    resolved = path.resolve()
    # 当 not contained(resolved, boundary) 时处理此分支，具体结果由下面的语句确定。
    if not contained(resolved, boundary):
        # 抛出 ValueError('path escapes its allowed directory')，拒绝当前非法输入或结束命令行入口。
        raise ValueError("path escapes its allowed directory")
    # Evidence is ordinary saved data, never a symlink into an authentication directory.
    # 准备逐级检查的当前路径，保存为 current；取值为 path。
    current = path
    # 在 current != root 仍成立时逐级处理路径，直到到达允许根目录。
    while current != root:
        # 当 current.is_symlink() 时处理此分支，具体结果由下面的语句确定。
        if current.is_symlink():
            # 抛出 ValueError('symlink is not allowed')，拒绝当前非法输入或结束命令行入口。
            raise ValueError("symlink is not allowed")
        # 准备逐级检查的当前路径，保存为 current；取值为 current.parent。
        current = current.parent
    # 当 not path.is_file() 时处理此分支，具体结果由下面的语句确定。
    if not path.is_file():
        # 抛出 FileNotFoundError('declared file is missing')，拒绝当前非法输入或结束命令行入口。
        raise FileNotFoundError("declared file is missing")
    # 返回 path，交给上层汇总、输出或继续校验。
    return path


# 校验单份清单中声明的源码和证据摘要；证据损坏优先于源码变化，不给出系统验收结论。
def verify_manifest(root, manifest):
    # 准备本次检查或被测调用的结果，保存为 result；取值为 {'manifest': manifest.name, 'status': 'INVALID_MANIFEST', 'issues': []}。
    result = {"manifest": manifest.name, "status": "INVALID_MANIFEST", "issues": []}
    # 捕获本段可能出现的解析或文件异常，在下方转成受控诊断或释放资源。
    try:
        # 准备相对于允许根目录的路径，保存为 relative；取值为 manifest.absolute().relative_to(root.absolute())。
        relative = manifest.absolute().relative_to(root.absolute())
        # 准备仓库或夹具根目录，保存为 root；取值为 root.resolve()。
        root = root.resolve()
        # 设置 manifest；取值为 root / relative。
        manifest = root / relative
        # 准备本次检查或被测调用的结果，保存为 result['manifest']；取值为 str(relative)。
        result["manifest"] = str(relative)
        # 当 not any((contained(manifest, root / directory) for directory in EVIDENCE_DIRS)) 时处理此分支，具体结果由下面的语句确定。
        if not any(contained(manifest, root / directory) for directory in EVIDENCE_DIRS):
            # 抛出 ValueError('manifest is outside evidence directories')，拒绝当前非法输入或结束命令行入口。
            raise ValueError("manifest is outside evidence directories")
        # 设置 manifest；取值为 checked_path(root, manifest, manifest.name, False)。
        manifest = checked_path(root, manifest, manifest.name, False)
        # 准备有大小限制的原始输入字节，保存为 raw；取值为 manifest.read_bytes()。
        raw = manifest.read_bytes()
        # 计算并保存 本次检查或被测调用的结果，用于校验内容绑定。
        result["manifestSha256"] = hashlib.sha256(raw).hexdigest()
        # 准备解析后的输入对象，保存为 data；取值为 json.loads(raw, object_pairs_hook=unique_object)。
        data = json.loads(raw, object_pairs_hook=unique_object)
        # 当 not isinstance(data, dict) 时处理此分支，具体结果由下面的语句确定。
        if not isinstance(data, dict):
            # 抛出 ValueError('manifest must be an object')，拒绝当前非法输入或结束命令行入口。
            raise ValueError("manifest must be an object")
        # 准备待核对的源码与证据摘要分组，保存为 groups；取值为 []。
        groups = []
        # 逐个处理 ((SOURCE_KEYS, 'source'), (EVIDENCE_KEYS, 'evidence')) 中的 (keys, kind)，分别校验并累计结果。
        for keys, kind in ((SOURCE_KEYS, "source"), (EVIDENCE_KEYS, "evidence")):
            # 准备实际出现的兼容分区名称，保存为 present；取值为 [key for key in keys if key in data]。
            present = [key for key in keys if key in data]
            # 当 len(present) > 1 时处理此分支，具体结果由下面的语句确定。
            if len(present) > 1:
                # 抛出 ValueError('ambiguous hash sections')，拒绝当前非法输入或结束命令行入口。
                raise ValueError("ambiguous hash sections")
            # 准备当前摘要分区中的声明值，保存为 values；取值为 data.get(present[0], {}) if present else {}。
            values = data.get(present[0], {}) if present else {}
            # 当 not isinstance(values, dict) 时处理此分支，具体结果由下面的语句确定。
            if not isinstance(values, dict):
                # 抛出 ValueError('hash section must be an object')，拒绝当前非法输入或结束命令行入口。
                raise ValueError("hash section must be an object")
            # 当 kind == 'source' and (not values) 时处理此分支，具体结果由下面的语句确定。
            if kind == "source" and not values:
                # 抛出 ValueError('source hash section is required')，拒绝当前非法输入或结束命令行入口。
                raise ValueError("source hash section is required")
            # 准备本次检查或被测调用的结果，保存为 result[kind + 'Count']；取值为 len(values)。
            result[kind + "Count"] = len(values)
            # 将 (kind, values) 加入 groups，保留本轮处理结果。
            groups.append((kind, values))
        # 逐个处理 groups 中的 (kind, values)，分别校验并累计结果。
        for kind, values in groups:
            # 逐个处理 values.items() 中的 (name, expected)，分别校验并累计结果。
            for name, expected in values.items():
                # 准备当前文件的问题描述，保存为 issue；取值为 {'kind': kind, 'path': name}。
                issue = {"kind": kind, "path": name}
                # 捕获本段可能出现的解析或文件异常，在下方转成受控诊断或释放资源。
                try:
                    # 当 not isinstance(expected, str) or not re.fullmatch('[0-9a-fA-F]{64}', expected) 时处理此分支，具体结果由下面的语句确定。
                    if not isinstance(expected, str) or not re.fullmatch(r"[0-9a-fA-F]{64}", expected):
                        # 抛出 ValueError('invalid SHA-256')，拒绝当前非法输入或结束命令行入口。
                        raise ValueError("invalid SHA-256")
                    # 准备经过限制的文件路径，保存为 path；取值为 checked_path(root, manifest, name, kind == 'source')。
                    path = checked_path(root, manifest, name, kind == "source")
                    # 准备实际读取计算得到的摘要，保存为 actual；取值为 digest(path)。
                    actual = digest(path)
                    # 当 actual != expected.lower() 时处理此分支，具体结果由下面的语句确定。
                    if actual != expected.lower():
                        # 更新 issue 中的指定字段：；reason='hash_mismatch', expected=expected, actual=actual。
                        issue.update(reason="hash_mismatch", expected=expected, actual=actual)
                        # 将 issue 加入 result['issues']，保留本轮处理结果。
                        result["issues"].append(issue)
                except (ValueError, OSError) as error:
                    # 准备当前文件的问题描述，保存为 issue['reason']；取值为 'missing_file' if isinstance(error, FileNotFoundError) else 'invalid_path_or_hash'。
                    issue["reason"] = "missing_file" if isinstance(error, FileNotFoundError) else "invalid_path_or_hash"
                    # 将 issue 加入 result['issues']，保留本轮处理结果。
                    result["issues"].append(issue)
        # 准备本次检查或被测调用的结果，保存为 result['sourceOnly']；取值为 result['evidenceCount'] == 0。
        result["sourceOnly"] = result["evidenceCount"] == 0
        # 准备本次报告包含的问题类别，保存为 kinds；取值为 {issue['kind'] for issue in result['issues']}。
        kinds = {issue["kind"] for issue in result["issues"]}
        # 当 'evidence' in kinds 时处理此分支，具体结果由下面的语句确定。
        if "evidence" in kinds:
            # 准备本次检查或被测调用的结果，保存为 result['status']；取值为 'EVIDENCE_INVALID'。
            result["status"] = "EVIDENCE_INVALID"
        # 当 'source' in kinds 时处理此分支，具体结果由下面的语句确定。
        elif "source" in kinds:
            # 准备本次检查或被测调用的结果，保存为 result['status']；取值为 'SOURCE_CHANGED'。
            result["status"] = "SOURCE_CHANGED"
        else:
            # 准备本次检查或被测调用的结果，保存为 result['status']；取值为 'SOURCE_ONLY' if result['sourceOnly'] else 'HASHES_MATCH'。
            result["status"] = "SOURCE_ONLY" if result["sourceOnly"] else "HASHES_MATCH"
    except (ValueError, OSError) as error:
        # Never echo document content or untrusted exception strings into the report.
        # 将 {'kind': 'manifest', 'reason': type(error).__name__} 加入 result['issues']，保留本轮处理结果。
        result["issues"].append({"kind": "manifest", "reason": type(error).__name__})
    # 返回该清单的状态与逐文件问题；不会把哈希匹配当作系统验收通过。
    return result


# 仅在证据目录独占创建 JSON 报告，拒绝清单名称和符号链接。
def save_report(root, output, encoded):
    # 准备仓库或夹具根目录，保存为 root；取值为 root.resolve()。
    root = root.resolve()
    # 设置 output；取值为 output.absolute()。
    output = output.absolute()
    # 当 not contained(output.resolve(), root / 'backend/docs/day65/evidence') 时处理此分支，具体结果由下面的语句确定。
    if not contained(output.resolve(), root / "backend/docs/day65/evidence"):
        # 抛出 ValueError('output must be within backend/docs/day65/evidence')，拒绝当前非法输入或结束命令行入口。
        raise ValueError("output must be within backend/docs/day65/evidence")
    # 当 output.suffix != '.json' or 'manifest' in output.name 时处理此分支，具体结果由下面的语句确定。
    if output.suffix != ".json" or "manifest" in output.name:
        # 抛出 ValueError('output must be a JSON report, not a manifest')，拒绝当前非法输入或结束命令行入口。
        raise ValueError("output must be a JSON report, not a manifest")
    # 准备逐级检查的当前路径，保存为 current；取值为 output。
    current = output
    # 在 current != root 仍成立时逐级处理路径，直到到达允许根目录。
    while current != root:
        # 当 current.is_symlink() 时处理此分支，具体结果由下面的语句确定。
        if current.is_symlink():
            # 抛出 ValueError('symlink output is not allowed')，拒绝当前非法输入或结束命令行入口。
            raise ValueError("symlink output is not allowed")
        # 准备逐级检查的当前路径，保存为 current；取值为 current.parent。
        current = current.parent
    # Never overwrite an existing evidence artifact, even if an operator supplies its name.
    # 在上下文中使用 output.open('x')，退出时关闭对应句柄。
    with output.open("x") as stream:
        # 把编码后的报告写入当前独占打开的新文件。
        stream.write(encoded)


# 解析命令行参数，组织离线检查并输出报告或固定失败诊断。
def main():
    # 准备命令行参数解析器，保存为 parser；取值为 argparse.ArgumentParser(description=__doc__)。
    parser = argparse.ArgumentParser(description=__doc__)
    # 声明命令行参数 '--output' 及其类型、默认值或用途。
    parser.add_argument("--output", type=Path, help="Optional JSON output within backend/docs/day65/evidence")
    # 准备解析后的命令行参数，保存为 args；取值为 parser.parse_args()。
    args = parser.parse_args()
    # 准备仓库或夹具根目录，保存为 root；取值为 Path(__file__).resolve().parents[3]。
    root = Path(__file__).resolve().parents[3]
    # 准备待检查的清单路径集合，保存为 paths；取值为 sorted({path for directory in EVIDENCE_DIRS for path in (root / directory).glob('*manifest*.json')})。
    paths = sorted({path for directory in EVIDENCE_DIRS for path in (root / directory).glob("*manifest*.json")})
    # 准备各运行的统计报告，保存为 reports；取值为 [verify_manifest(root, path) for path in paths]。
    reports = [verify_manifest(root, path) for path in paths]
    # 准备按状态或分层统计的数量，保存为 counts；取值为 dict(Counter((report['status'] for report in reports)))。
    counts = dict(Counter(report["status"] for report in reports))
    # 准备待输出的检查报告，保存为 report；取值为 {'checkedAt': datetime.now(timezone.utc).isoformat(), 'gate': 'NOT_EVALUATED', 'scope': 'Only declared files; matching hashes do not prove depend…。
    report = {"checkedAt": datetime.now(timezone.utc).isoformat(), "gate": "NOT_EVALUATED",
              "scope": "Only declared files; matching hashes do not prove dependency completeness, successful tests or system acceptance",
              "counts": counts, "manifests": reports}
    # 准备编码后的 JSON 报告，保存为 encoded；取值为 json.dumps(report, ensure_ascii=False, indent=2) + '\n'。
    encoded = json.dumps(report, ensure_ascii=False, indent=2) + "\n"
    # 当 args.output 时处理此分支，具体结果由下面的语句确定。
    if args.output:
        # 捕获本段可能出现的解析或文件异常，在下方转成受控诊断或释放资源。
        try:
            # 仅在证据目录独占创建 JSON 报告，拒绝清单名称和符号链接。本次参数为 root, args.output, encoded。
            save_report(root, args.output, encoded)
        except (ValueError, OSError) as error:
            # 调用 parser.error('report output rejected (' + type(error).__name__ + '); use a new report filename')，完成当前输入转换或测试核对。
            parser.error("report output rejected (" + type(error).__name__ + "); use a new report filename")
    # 输出结构化检查结果；失败路径只携带受控诊断。
    print(json.dumps({"gate": report["gate"], "counts": counts, "output": str(args.output) if args.output else None}, ensure_ascii=False))
    # 当 not args.output 时处理此分支，具体结果由下面的语句确定。
    if not args.output:
        # 输出结构化检查结果；失败路径只携带受控诊断。
        print(encoded, end="")
    # 以 0 表示本轮处理满足当前工具的成功条件，以非零值向调用方报告输入拒绝或检查未通过。
    return 0 if reports and all(item["status"] == "HASHES_MATCH" for item in reports) else 1


# 仅在命令行直接执行文件时进入主流程，作为模块导入时不启动。
if __name__ == "__main__":
    # 抛出 SystemExit(main())，拒绝当前非法输入或结束命令行入口。
    raise SystemExit(main())
