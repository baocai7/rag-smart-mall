#!/usr/bin/env python3
"""Check declared source/evidence hashes. This does not decide the P0 system gate."""
import argparse
from collections import Counter
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import re


SOURCE_KEYS = ("sources", "sourceSha256", "finalSourceSha256")
EVIDENCE_KEYS = ("evidence", "evidenceSha256")
EVIDENCE_DIRS = ("backend/docs/day64/evidence", "backend/docs/day65/evidence")


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError("duplicate JSON key")
        result[key] = value
    return result


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def contained(path, directory):
    try:
        path.relative_to(directory)
        return True
    except ValueError:
        return False


def checked_path(root, manifest, name, source):
    if not isinstance(name, str) or not name or Path(name).is_absolute() or ".." in Path(name).parts:
        raise ValueError("unsafe path")
    if source:
        relative = "backend/smart-mall-app/" + name if name.startswith("src/") else name
        path = root / relative
        java_source = relative.startswith(("backend/smart-mall-app/src/", "backend/mall-ops-mcp/src/")) and path.suffix == ".java"
        migration = relative.startswith("backend/smart-mall-app/src/main/resources/db/migration/") and path.suffix == ".sql"
        build = relative in ("backend/pom.xml", "backend/smart-mall-app/pom.xml", "backend/mall-ops-mcp/pom.xml")
        if not (java_source or migration or build):
            raise ValueError("source is outside approved Java/build/migration scope")
        boundary = root / "backend"
    else:
        path = manifest.parent / name
        boundary = manifest.parent
        if path.suffix not in (".json", ".txt"):
            raise ValueError("unsupported evidence type")
    resolved = path.resolve()
    if not contained(resolved, boundary):
        raise ValueError("path escapes its allowed directory")
    # Evidence is ordinary saved data, never a symlink into an authentication directory.
    current = path
    while current != root:
        if current.is_symlink():
            raise ValueError("symlink is not allowed")
        current = current.parent
    if not path.is_file():
        raise FileNotFoundError("declared file is missing")
    return path


def verify_manifest(root, manifest):
    result = {"manifest": manifest.name, "status": "INVALID_MANIFEST", "issues": []}
    try:
        relative = manifest.absolute().relative_to(root.absolute())
        root = root.resolve()
        manifest = root / relative
        result["manifest"] = str(relative)
        if not any(contained(manifest, root / directory) for directory in EVIDENCE_DIRS):
            raise ValueError("manifest is outside evidence directories")
        manifest = checked_path(root, manifest, manifest.name, False)
        raw = manifest.read_bytes()
        result["manifestSha256"] = hashlib.sha256(raw).hexdigest()
        data = json.loads(raw, object_pairs_hook=unique_object)
        if not isinstance(data, dict):
            raise ValueError("manifest must be an object")
        groups = []
        for keys, kind in ((SOURCE_KEYS, "source"), (EVIDENCE_KEYS, "evidence")):
            present = [key for key in keys if key in data]
            if len(present) > 1:
                raise ValueError("ambiguous hash sections")
            values = data.get(present[0], {}) if present else {}
            if not isinstance(values, dict):
                raise ValueError("hash section must be an object")
            if kind == "source" and not values:
                raise ValueError("source hash section is required")
            result[kind + "Count"] = len(values)
            groups.append((kind, values))
        for kind, values in groups:
            for name, expected in values.items():
                issue = {"kind": kind, "path": name}
                try:
                    if not isinstance(expected, str) or not re.fullmatch(r"[0-9a-fA-F]{64}", expected):
                        raise ValueError("invalid SHA-256")
                    path = checked_path(root, manifest, name, kind == "source")
                    actual = digest(path)
                    if actual != expected.lower():
                        issue.update(reason="hash_mismatch", expected=expected, actual=actual)
                        result["issues"].append(issue)
                except (ValueError, OSError) as error:
                    issue["reason"] = "missing_file" if isinstance(error, FileNotFoundError) else "invalid_path_or_hash"
                    result["issues"].append(issue)
        result["sourceOnly"] = result["evidenceCount"] == 0
        kinds = {issue["kind"] for issue in result["issues"]}
        if "evidence" in kinds:
            result["status"] = "EVIDENCE_INVALID"
        elif "source" in kinds:
            result["status"] = "SOURCE_CHANGED"
        else:
            result["status"] = "SOURCE_ONLY" if result["sourceOnly"] else "HASHES_MATCH"
    except (ValueError, OSError) as error:
        # Never echo document content or untrusted exception strings into the report.
        result["issues"].append({"kind": "manifest", "reason": type(error).__name__})
    return result


def save_report(root, output, encoded):
    root = root.resolve()
    output = output.absolute()
    if not contained(output.resolve(), root / "backend/docs/day65/evidence"):
        raise ValueError("output must be within backend/docs/day65/evidence")
    if output.suffix != ".json" or "manifest" in output.name:
        raise ValueError("output must be a JSON report, not a manifest")
    current = output
    while current != root:
        if current.is_symlink():
            raise ValueError("symlink output is not allowed")
        current = current.parent
    # Never overwrite an existing evidence artifact, even if an operator supplies its name.
    with output.open("x") as stream:
        stream.write(encoded)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, help="Optional JSON output within backend/docs/day65/evidence")
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[3]
    paths = sorted({path for directory in EVIDENCE_DIRS for path in (root / directory).glob("*manifest*.json")})
    reports = [verify_manifest(root, path) for path in paths]
    counts = dict(Counter(report["status"] for report in reports))
    report = {"checkedAt": datetime.now(timezone.utc).isoformat(), "gate": "NOT_EVALUATED",
              "scope": "Only declared files; matching hashes do not prove dependency completeness, successful tests or system acceptance",
              "counts": counts, "manifests": reports}
    encoded = json.dumps(report, ensure_ascii=False, indent=2) + "\n"
    if args.output:
        try:
            save_report(root, args.output, encoded)
        except (ValueError, OSError) as error:
            parser.error("report output rejected (" + type(error).__name__ + "); use a new report filename")
    print(json.dumps({"gate": report["gate"], "counts": counts, "output": str(args.output) if args.output else None}, ensure_ascii=False))
    if not args.output:
        print(encoded, end="")
    return 0 if reports and all(item["status"] == "HASHES_MATCH" for item in reports) else 1


if __name__ == "__main__":
    raise SystemExit(main())
