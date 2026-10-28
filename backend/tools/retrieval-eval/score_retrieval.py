#!/usr/bin/env python3
"""Offline source-level retrieval metrics; never executes a query or decides a system gate."""
import argparse
import hashlib
import json
import math
from pathlib import Path
import re
import statistics


MAX_BYTES = 10 * 1024 * 1024
FREEZE_FIELDS = {"dataVersion", "indexVersion", "chatModelProfile", "embeddingModelProfile",
                 "promptVersion", "parametersSha256", "retriever"}
METRICS = ("recallAt5", "mrrObserved", "ndcgAtK")


class InvalidInput(ValueError):
    """Fixed diagnostic codes only: never echo untrusted input or file content."""


def require(condition, code):
    if not condition:
        raise InvalidInput(code)


def fields(value, expected):
    require(type(value) is dict and set(value) == expected, "INVALID_FIELDS")


def token(value):
    require(type(value) is str and re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9_.:-]{0,127}", value),
            "INVALID_IDENTIFIER")
    return value


def source_id(value):
    require(type(value) is str and re.fullmatch(r"[1-9][0-9]{0,19}", value)
            and int(value) <= 18446744073709551615, "INVALID_SOURCE_ID")
    return value


def sequence(value, maximum, nonempty=False):
    require(type(value) is list and len(value) <= maximum and (value or not nonempty),
            "INVALID_ARRAY")
    return value


def integer(value, low, high):
    require(type(value) is int and low <= value <= high, "INVALID_INTEGER")


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        require(key not in result, "DUPLICATE_JSON_KEY")
        result[key] = value
    return result


def reject_constant(_):
    raise InvalidInput("NONFINITE_JSON_NUMBER")


def decode(raw):
    require(len(raw) <= MAX_BYTES, "INPUT_TOO_LARGE")
    try:
        return json.loads(raw, object_pairs_hook=unique_object, parse_constant=reject_constant)
    except (UnicodeError, json.JSONDecodeError, RecursionError):
        raise InvalidInput("INVALID_JSON") from None


def canonical_sha(value):
    return hashlib.sha256(json.dumps(value, sort_keys=True, separators=(",", ":"),
                                     ensure_ascii=True, allow_nan=False).encode()).hexdigest()


def case_metrics(relevant, hits, k):
    """First occurrence earns credit at its ORIGINAL rank, even across duplicate chunks."""
    if not relevant:
        return {name: None for name in METRICS}
    seen = set()
    relevant_ranks = []
    for rank, identifier in enumerate(hits, 1):
        if identifier in relevant and identifier not in seen:
            relevant_ranks.append(rank)
        seen.add(identifier)
    ideal = sum(1 / math.log2(rank + 1) for rank in range(1, min(k, len(relevant)) + 1))
    return {"recallAt5": sum(rank <= 5 for rank in relevant_ranks) / len(relevant),
            "mrrObserved": 1 / relevant_ranks[0] if relevant_ranks else 0.0,
            "ndcgAtK": sum(1 / math.log2(rank + 1) for rank in relevant_ranks if rank <= k) / ideal}


def mean_metrics(rows):
    return {name: statistics.mean(row[name] for row in rows) if rows else None for name in METRICS}


def spread(values):
    present = [value for value in values if value is not None]
    return {"contributingRuns": len(present), "median": statistics.median(present) if present else None,
            "min": min(present) if present else None, "max": max(present) if present else None}


def score(data, k=5):
    integer(k, 1, 1000)
    fields(data, {"schemaVersion", "dataset", "frozen", "runs"})
    require(type(data["schemaVersion"]) is int and data["schemaVersion"] == 1, "UNSUPPORTED_SCHEMA")
    dataset = data["dataset"]
    fields(dataset, {"datasetId", "version", "cases"})
    token(dataset["datasetId"])
    token(dataset["version"])
    expected = {}
    for case in sequence(dataset["cases"], 10000, True):
        fields(case, {"caseId", "relevantSourceIds"})
        identifier = token(case["caseId"])
        require(identifier not in expected, "DUPLICATE_CASE")
        relevant = [source_id(item) for item in sequence(case["relevantSourceIds"], 1000)]
        require(len(relevant) == len(set(relevant)), "DUPLICATE_JUDGMENT")
        expected[identifier] = set(relevant)
    frozen = data["frozen"]
    fields(frozen, FREEZE_FIELDS)
    for name in FREEZE_FIELDS - {"parametersSha256", "retriever"}:
        token(frozen[name])
    require(frozen["retriever"] in ("BM25", "KNN", "RRF"), "INVALID_RETRIEVER")
    require(type(frozen["parametersSha256"]) is str
            and re.fullmatch(r"[0-9a-f]{64}", frozen["parametersSha256"]), "INVALID_HASH")
    binding = canonical_sha({"dataset": dataset, "frozen": frozen})
    run_ids, trace_ids, reports = set(), set(), []
    measured_started = False
    for run in sequence(data["runs"], 100, True):
        fields(run, {"runId", "phase", "bindingSha256", "cases"})
        identifier = token(run["runId"])
        require(identifier not in run_ids, "DUPLICATE_RUN")
        run_ids.add(identifier)
        require(run["bindingSha256"] == binding, "BINDING_MISMATCH")
        require(run["phase"] in ("WARMUP", "MEASURED"), "INVALID_PHASE")
        require(not (measured_started and run["phase"] == "WARMUP"), "LATE_WARMUP")
        measured_started = measured_started or run["phase"] == "MEASURED"
        cases, successful, adjusted = [], [], []
        observed, success_count, failures, empty_count = set(), 0, 0, 0
        for case in sequence(run["cases"], 10000, True):
            fields(case, {"caseId", "traceId", "status", "sourceIds", "latencyMs"})
            case_id = token(case["caseId"])
            require(case_id in expected and case_id not in observed, "CASE_COVERAGE_MISMATCH")
            observed.add(case_id)
            trace = token(case["traceId"])
            require(trace not in trace_ids, "REUSED_TRACE")
            trace_ids.add(trace)
            require(case["status"] in ("SUCCESS", "DEPENDENCY_FAILURE"), "INVALID_STATUS")
            integer(case["latencyMs"], 0, 86400000)
            hits = [source_id(item) for item in sequence(case["sourceIds"], 1000)]
            failed = case["status"] == "DEPENDENCY_FAILURE"
            require(not (failed and hits), "FAILURE_HAS_HITS")
            metrics = case_metrics(expected[case_id], hits, k)
            judged = bool(expected[case_id])
            if failed:
                failures += 1
                if judged:
                    adjusted.append({name: 0.0 for name in METRICS})
                metrics = {name: None for name in METRICS}
            else:
                success_count += 1
                empty_count += not hits
                if judged:
                    successful.append(metrics)
                    adjusted.append(metrics)
            cases.append({"caseId": case_id, "traceId": trace, "status": case["status"],
                          "rankedHitCount": len(hits), "uniqueSourceCount": len(set(hits)),
                          "judgmentCount": len(expected[case_id]), **metrics})
        require(observed == set(expected), "CASE_COVERAGE_MISMATCH")
        reports.append({"runId": identifier, "phase": run["phase"], "caseCount": len(cases),
                        "successCount": success_count, "dependencyFailureCount": failures,
                        "successfulEmptyCount": empty_count, "errorRate": failures / len(cases),
                        "noResultRateAmongSuccesses": empty_count / success_count if success_count else None,
                        "judgedSuccessCount": len(successful), "judgedTotalCount": len(adjusted),
                        "successfulJudgedMacro": mean_metrics(successful),
                        "serviceAdjustedJudgedMacro": mean_metrics(adjusted), "cases": cases})
    measured = [run for run in reports if run["phase"] == "MEASURED"]
    warmup_count = len(reports) - len(measured)
    aggregate = {section: {name: spread([run[section][name] for run in measured]) for name in METRICS}
                 for section in ("successfulJudgedMacro", "serviceAdjustedJudgedMacro")}
    aggregate["errorRate"] = spread([run["errorRate"] for run in measured])
    aggregate["noResultRateAmongSuccesses"] = spread([run["noResultRateAmongSuccesses"] for run in measured])
    return {"schemaVersion": 1, "gate": "NOT_EVALUATED", "bindingSha256": binding,
            "k": k, "retriever": frozen["retriever"],
            "scope": "Offline source-level binary judgments; supplied rankings only; no generation/refusal/quality acceptance",
            "datasetCaseCount": len(expected), "judgedCaseCount": sum(bool(items) for items in expected.values()),
            "warmupRuns": warmup_count, "measuredRuns": len(measured),
            "repetitionProtocol": "SATISFIED" if warmup_count >= 1 and len(measured) >= 3 else "INSUFFICIENT_RUNS",
            "formalDatasetReview": "NOT_EVALUATED", "aggregateMeasured": aggregate, "runs": reports}


def ordinary_path(root, path, directory):
    root = root.absolute()
    path = Path(path).absolute()
    require(".." not in path.parts and path.suffix == ".json", "UNSAFE_PATH")
    try:
        path.relative_to(root / directory)
    except ValueError:
        raise InvalidInput("UNSAFE_PATH") from None
    current = path
    while current != root:
        require(not current.is_symlink(), "SYMLINK_PATH")
        current = current.parent
    return path


def read_input(root, path):
    path = ordinary_path(root, path, "backend/tools/retrieval-eval/inputs")
    require(path.is_file(), "MISSING_INPUT")
    # Bounded read, including when the file changes after stat. No imports/includes/URLs are followed.
    with path.open("rb") as stream:
        raw = stream.read(MAX_BYTES + 1)
    return raw, decode(raw)


def save_output(root, path, report):
    path = ordinary_path(root, path, "backend/docs/day65/evidence")
    require(re.fullmatch(r"retrieval-metrics-[A-Za-z0-9_.-]+\.json", path.name), "UNSAFE_OUTPUT_NAME")
    with path.open("x", encoding="utf-8") as stream:
        stream.write(json.dumps(report, indent=2, ensure_ascii=False, allow_nan=False) + "\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input", type=Path)
    parser.add_argument("--k", type=int, default=5)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[3]
    try:
        raw, data = read_input(root, args.input)
        report = score(data, args.k)
        report["inputSha256"] = hashlib.sha256(raw).hexdigest()
        if args.output:
            save_output(root, args.output, report)
        print(json.dumps(report, ensure_ascii=False, allow_nan=False))
        return 0
    except (InvalidInput, OSError, RecursionError) as error:
        code = str(error) if isinstance(error, InvalidInput) else type(error).__name__
        print(json.dumps({"status": "REJECTED", "reason": code, "gate": "NOT_EVALUATED"}))
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
