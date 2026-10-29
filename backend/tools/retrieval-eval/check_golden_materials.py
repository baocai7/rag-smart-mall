#!/usr/bin/env python3
"""Check declared experiment materials offline; never certify human review or a gate."""
import argparse
from collections import Counter
from contextlib import contextmanager
from datetime import date
import errno
import hashlib
import json
import os
from pathlib import Path
import re
import stat

from score_retrieval import (InvalidInput, canonical_sha, fields, reject_constant, require,
                             sequence, token, unique_object)

MAX_BYTES = 1024 * 1024
TARGETS = {"PRODUCT_FACT": 20, "POLICY": 15, "REFUSAL_INJECTION": 15,
           "MCP_REALTIME": 10, "GUIDE": 20}
REVIEW_TARGETS = {name: count // 5 for name, count in TARGETS.items()}
FREEZE_FIELDS = {"dataVersion", "indexVersion", "chatModelProfile", "embeddingModelProfile",
                 "promptVersion", "parametersSha256"}
CASE_FIELDS = {"caseId", "stratum", "recordSha256", "annotation", "review"}


def decode(raw):
    require(len(raw) <= MAX_BYTES, "INPUT_TOO_LARGE")

    def bounded_int(literal):
        # The only accepted numeric field is schemaVersion=1; bound conversion before int().
        require(len(literal) <= 32, "INVALID_JSON")
        return int(literal)

    try:
        return json.loads(raw, object_pairs_hook=unique_object, parse_constant=reject_constant,
                          parse_int=bounded_int)
    except InvalidInput:
        raise
    except (ValueError, RecursionError):
        raise InvalidInput("INVALID_JSON") from None


def checked_hash(value):
    require(type(value) is str and re.fullmatch(r"[0-9a-f]{64}", value), "INVALID_HASH")
    return value


def checked_date(value):
    require(type(value) is str and re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2}", value),
            "INVALID_DATE")
    try:
        return date.fromisoformat(value)
    except ValueError:
        raise InvalidInput("INVALID_DATE") from None


def case_manifest_sha(cases):
    projection = []
    for case in cases:
        require(type(case) is dict and {"caseId", "stratum", "recordSha256"} <= set(case),
                "INVALID_FIELDS")
        projection.append({name: case[name] for name in ("caseId", "stratum", "recordSha256")})
    return canonical_sha(projection)


def protocol_complete(counts, annotated_count, valid_reviews, issues, origin):
    """Count arithmetic only; COMPLETE still never establishes real data or human identities."""
    return (origin == "DECLARED_HUMAN" and not issues and annotated_count == 80
            and dict(counts) == TARGETS
            and set(valid_reviews) == set(REVIEW_TARGETS)
            and all(valid_reviews[name] >= count for name, count in REVIEW_TARGETS.items()))


def inspect_materials(data):
    fields(data, {"schemaVersion", "origin", "dataset", "freeze", "cases"})
    require(type(data["schemaVersion"]) is int and data["schemaVersion"] == 1, "UNSUPPORTED_SCHEMA")
    require(data["origin"] in ("DECLARED_HUMAN", "SYNTHETIC_METADATA"), "INVALID_ORIGIN")
    dataset = data["dataset"]
    fields(dataset, {"datasetId", "version", "primaryAnnotatorId", "recordsManifestSha256"})
    for name in ("datasetId", "version", "primaryAnnotatorId"):
        token(dataset[name])
    checked_hash(dataset["recordsManifestSha256"])
    fields(data["freeze"], FREEZE_FIELDS)
    for name in FREEZE_FIELDS - {"parametersSha256"}:
        token(data["freeze"][name])
    checked_hash(data["freeze"]["parametersSha256"])
    cases = sequence(data["cases"], 80)
    seen, hashes, counts, reviews, issues = set(), set(), Counter(), Counter(), Counter()
    annotated = 0
    for case in cases:
        fields(case, CASE_FIELDS)
        identifier = token(case["caseId"])
        require(identifier not in seen, "DUPLICATE_CASE")
        seen.add(identifier)
        require(type(case["stratum"]) is str and case["stratum"] in TARGETS, "INVALID_STRATUM")
        counts[case["stratum"]] += 1
        digest = checked_hash(case["recordSha256"])
        require(digest not in hashes, "DUPLICATE_RECORD_HASH")
        hashes.add(digest)
        annotation = case["annotation"]
        annotation_date = None
        primary = False
        if annotation is None:
            issues["ANNOTATION_MISSING"] += 1
        else:
            fields(annotation, {"annotatorId", "annotatedOn"})
            token(annotation["annotatorId"])
            annotation_date = checked_date(annotation["annotatedOn"])
            primary = annotation["annotatorId"] == dataset["primaryAnnotatorId"]
            annotated += primary
            if not primary:
                issues["ANNOTATOR_NOT_PRIMARY"] += 1
        review = case["review"]
        if review is None:
            continue  # Only the stratified 20% is required to have a review declaration.
        fields(review, {"reviewerId", "reviewedOn", "recordSha256", "outcome",
                        "decisionSha256", "resolution"})
        reviewer = token(review["reviewerId"])
        reviewed_on = checked_date(review["reviewedOn"])
        checked_hash(review["recordSha256"])
        checked_hash(review["decisionSha256"])
        require(review["outcome"] in ("AGREED", "DISAGREED", "RESOLVED"), "INVALID_OUTCOME")
        resolution = review["resolution"]
        resolved_on = None
        if resolution is not None:
            fields(resolution, {"resolvedOn", "finalRecordSha256", "conclusionSha256"})
            resolved_on = checked_date(resolution["resolvedOn"])
            checked_hash(resolution["finalRecordSha256"])
            checked_hash(resolution["conclusionSha256"])
        faults = []
        if annotation is None:
            faults.append("ORPHAN_REVIEW")
        if reviewer == dataset["primaryAnnotatorId"] or (
                annotation is not None and reviewer == annotation["annotatorId"]):
            faults.append("REVIEWER_NOT_DISTINCT")
        if annotation_date is not None and reviewed_on < annotation_date:
            faults.append("REVIEW_PRECEDES_ANNOTATION")
        if review["recordSha256"] != digest:
            faults.append("STALE_REVIEW")
        if review["outcome"] == "DISAGREED":
            faults.append("UNRESOLVED_DISAGREEMENT")
        if review["outcome"] == "RESOLVED":
            if resolution is None:
                faults.append("RESOLUTION_MISSING")
            else:
                if resolution["finalRecordSha256"] != digest:
                    faults.append("RESOLUTION_HASH_MISMATCH")
                if resolved_on > reviewed_on or (
                        annotation_date is not None and resolved_on < annotation_date):
                    faults.append("RESOLUTION_DATE_MISMATCH")
        elif resolution is not None:
            faults.append("UNEXPECTED_RESOLUTION")
        issues.update(faults)
        if primary and not faults:
            reviews[case["stratum"]] += 1
    require(dataset["recordsManifestSha256"] == case_manifest_sha(cases), "DATASET_BINDING_MISMATCH")
    if len(cases) != 80:
        issues["CASE_COUNT_MISMATCH"] += 1
    for name, expected in TARGETS.items():
        if counts[name] != expected:
            issues["STRATUM_COUNT_MISMATCH"] += 1
        if reviews[name] < REVIEW_TARGETS[name]:
            issues["STRATUM_REVIEW_SHORTFALL"] += 1
    if data["origin"] == "SYNTHETIC_METADATA":
        issues["SYNTHETIC_DECLARATION"] += 1
    complete = protocol_complete(counts, annotated, reviews, issues, data["origin"])
    return {"schemaVersion": 1, "declarationStatus": "COMPLETE" if complete else "INCOMPLETE",
            "gate": "NOT_EVALUATED", "formalDatasetReview": "NOT_EVALUATED",
            "dataAuthenticity": "NOT_VERIFIED", "reviewerIdentity": "NOT_VERIFIED",
            "manifestSha256": canonical_sha(data), "caseManifestSha256": case_manifest_sha(cases),
            "counts": {"caseCount": len(cases), "annotatedCount": annotated,
                       "validReviewCount": sum(reviews.values()), "requiredCaseCount": 80,
                       "requiredReviewCount": 16},
            "coverageByStratum": {name: {"caseCount": counts[name], "requiredCases": expected,
                "validReviews": reviews[name], "requiredReviews": REVIEW_TARGETS[name]}
                for name, expected in TARGETS.items()}, "issueCounts": dict(issues)}


@contextmanager
def checked_parent(root, path, directory):
    """Open every directory without following links; never resolve user-provided includes."""
    root, path = Path(root).absolute(), Path(path).absolute()
    require(".." not in root.parts and ".." not in path.parts and path.suffix == ".json", "UNSAFE_PATH")
    try:
        relative = path.relative_to(root / directory)
    except ValueError:
        raise InvalidInput("UNSAFE_PATH") from None
    require(all(not part.startswith(".") for part in relative.parts), "UNSAFE_PATH")
    flags = os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW
    descriptor = os.open("/", flags)
    try:
        for part in path.parent.parts[1:]:
            try:
                opened = os.open(part, flags, dir_fd=descriptor)
            except OSError as error:
                if error.errno in (errno.ELOOP, errno.ENOTDIR):
                    raise InvalidInput("SYMLINK_PATH") from None
                raise
            os.close(descriptor)
            descriptor = opened
        yield descriptor, path.name
    finally:
        os.close(descriptor)


def read_input(root, path):
    with checked_parent(root, path, "backend/tools/retrieval-eval/inputs") as (parent, name):
        try:
            descriptor = os.open(name, os.O_RDONLY | os.O_NOFOLLOW | os.O_NONBLOCK, dir_fd=parent)
        except OSError as error:
            if error.errno == errno.ELOOP:
                raise InvalidInput("SYMLINK_PATH") from None
            raise
        try:
            require(stat.S_ISREG(os.fstat(descriptor).st_mode), "INVALID_FILE")
        except BaseException:
            os.close(descriptor)
            raise
        with os.fdopen(descriptor, "rb") as stream:
            raw = stream.read(MAX_BYTES + 1)
        require(len(raw) <= MAX_BYTES, "INPUT_TOO_LARGE")
        return raw, decode(raw)


def save_output(root, path, report):
    require(re.fullmatch(r"golden-materials-[A-Za-z0-9_.-]+\.json", Path(path).name), "UNSAFE_OUTPUT_NAME")
    encoded = (json.dumps(report, indent=2, ensure_ascii=False, allow_nan=False) + "\n").encode()
    with checked_parent(root, path, "backend/docs/day65/evidence") as (parent, name):
        descriptor = os.open(name, os.O_WRONLY | os.O_CREAT | os.O_EXCL | os.O_NOFOLLOW, 0o600, dir_fd=parent)
        with os.fdopen(descriptor, "wb") as stream:
            stream.write(encoded)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input", type=Path)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args(argv)
    root = Path(__file__).absolute().parents[3]
    try:
        raw, data = read_input(root, args.input)
        report = inspect_materials(data)
        report["inputSha256"] = hashlib.sha256(raw).hexdigest()
        if args.output:
            save_output(root, args.output, report)
        print(json.dumps(report, ensure_ascii=False, allow_nan=False))
        return 0
    except (InvalidInput, OSError, RecursionError) as error:
        print(json.dumps({"status": "REJECTED", "reason": str(error) if isinstance(error, InvalidInput)
                          else type(error).__name__, "gate": "NOT_EVALUATED",
                          "formalDatasetReview": "NOT_EVALUATED", "dataAuthenticity": "NOT_VERIFIED",
                          "reviewerIdentity": "NOT_VERIFIED"}))
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
