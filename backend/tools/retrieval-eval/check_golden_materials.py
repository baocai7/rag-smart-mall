#!/usr/bin/env python3
"""Check declared experiment materials offline; never certify human review or a gate."""
# 引入解析命令行参数。
import argparse
# 引入按状态或分层累计数量。
from collections import Counter
# 引入在上下文退出时可靠关闭目录描述符。
from contextlib import contextmanager
# 引入检查真实日期或输出 UTC 检查时间。
from datetime import date
# 引入识别链接或目录相关系统错误。
import errno
# 引入计算 SHA-256 摘要。
import hashlib
# 引入编解码严格 JSON 数据。
import json
# 引入通过目录描述符安全打开文件。
import os
# 引入使用路径对象约束文件边界。
from pathlib import Path
# 引入执行字段和文件名的格式校验。
import re
# 引入识别普通文件类型。
import stat

# 引入复用检索评估的输入契约、摘要与指标函数。
from score_retrieval import (InvalidInput, canonical_sha, fields, reject_constant, require,
                             sequence, token, unique_object)

# 设置 MAX_BYTES；取值为 1024 * 1024。
MAX_BYTES = 1024 * 1024
# 设置 TARGETS；取值为 {'PRODUCT_FACT': 20, 'POLICY': 15, 'REFUSAL_INJECTION': 15, 'MCP_REALTIME': 10, 'GUIDE': 20}。
TARGETS = {"PRODUCT_FACT": 20, "POLICY": 15, "REFUSAL_INJECTION": 15,
           "MCP_REALTIME": 10, "GUIDE": 20}
# 设置 REVIEW_TARGETS；取值为 {name: count // 5 for (name, count) in TARGETS.items()}。
REVIEW_TARGETS = {name: count // 5 for name, count in TARGETS.items()}
# 设置 FREEZE_FIELDS；取值为 {'dataVersion', 'indexVersion', 'chatModelProfile', 'embeddingModelProfile', 'promptVersion', 'parametersSha256'}。
FREEZE_FIELDS = {"dataVersion", "indexVersion", "chatModelProfile", "embeddingModelProfile",
                 "promptVersion", "parametersSha256"}
# 设置 CASE_FIELDS；取值为 {'caseId', 'stratum', 'recordSha256', 'annotation', 'review'}。
CASE_FIELDS = {"caseId", "stratum", "recordSha256", "annotation", "review"}


# 在大小限制内严格解析 JSON，统一收敛非法编码、重复键和格式错误。
def decode(raw):
    # 校验输入字节数不能超过当前工具上限；不满足时报告 'INPUT_TOO_LARGE'。
    require(len(raw) <= MAX_BYTES, "INPUT_TOO_LARGE")

    # 在整数转换前限制字面量长度，避免超长数字消耗不受控资源。
    def bounded_int(literal):
        # The only accepted numeric field is schemaVersion=1; bound conversion before int().
        # 校验JSON 整数字面量不能超过转换前的长度限制；不满足时报告 'INVALID_JSON'。
        require(len(literal) <= 32, "INVALID_JSON")
        # 字面量长度通过限制后才执行整数转换。
        return int(literal)

    # 捕获本段可能出现的解析或文件异常，在下方转成受控诊断或释放资源。
    try:
        # 返回通过当前严格解析规则检查的 JSON 数据。
        return json.loads(raw, object_pairs_hook=unique_object, parse_constant=reject_constant,
                          parse_int=bounded_int)
    except InvalidInput:
        # 继续抛出原异常，保留已经确定的错误类型。
        raise
    except (ValueError, RecursionError):
        # 抛出 InvalidInput('INVALID_JSON')，拒绝当前非法输入或结束命令行入口。
        raise InvalidInput("INVALID_JSON") from None


# 要求摘要为 64 位小写十六进制字符串。
def checked_hash(value):
    # 校验摘要必须是 64 位小写十六进制字符串；不满足时报告 'INVALID_HASH'。
    require(type(value) is str and re.fullmatch(r"[0-9a-f]{64}", value), "INVALID_HASH")
    # 返回格式正确的原始 SHA-256 字符串。
    return value


# 同时检查 YYYY-MM-DD 格式和真实日历日期。
def checked_date(value):
    # 校验日期必须精确符合 YYYY-MM-DD 格式；不满足时报告 'INVALID_DATE'。
    require(type(value) is str and re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2}", value),
            "INVALID_DATE")
    # 捕获本段可能出现的解析或文件异常，在下方转成受控诊断或释放资源。
    try:
        # 返回真实日历日期对象，供标注、解决争议和复核顺序比较。
        return date.fromisoformat(value)
    except ValueError:
        # 抛出 InvalidInput('INVALID_DATE')，拒绝当前非法输入或结束命令行入口。
        raise InvalidInput("INVALID_DATE") from None


# 只绑定有序的用例 ID、分层与记录摘要，不把复核声明混入记录清单。
def case_manifest_sha(cases):
    # 准备只含身份、分层和摘要的记录投影，保存为 projection；取值为 []。
    projection = []
    # 逐个处理 cases 中的 case，分别校验并累计结果。
    for case in cases:
        # 校验对象的字段集合必须与当前契约完全一致；不满足时报告 'INVALID_FIELDS'。
        require(type(case) is dict and {"caseId", "stratum", "recordSha256"} <= set(case),
                "INVALID_FIELDS")
        # 将 {name: case[name] for name in ('caseId', 'stratum', 'recordSha256')} 加入 projection，保留本轮处理结果。
        projection.append({name: case[name] for name in ("caseId", "stratum", "recordSha256")})
    # 返回有序记录投影的摘要；标注人与复核声明的变化不会混入该投影。
    return canonical_sha(projection)


# 只检查 80 条标注与各分层 20% 复核的数量协议，不证明数据真实性或人工身份。
def protocol_complete(counts, annotated_count, valid_reviews, issues, origin):
    """Count arithmetic only; COMPLETE still never establishes real data or human identities."""
    # 只有人工来源声明、80 条主标注、各分层目标和复核数均满足且无问题时才返回真。
    return (origin == "DECLARED_HUMAN" and not issues and annotated_count == 80
            and dict(counts) == TARGETS
            and set(valid_reviews) == set(REVIEW_TARGETS)
            and all(valid_reviews[name] >= count for name, count in REVIEW_TARGETS.items()))


# 核对分层样本、主标注人、独立复核、争议解决和摘要绑定，汇总材料缺口。
def inspect_materials(data):
    # 核对对象的完整字段集合：data, {'schemaVersion', 'origin', 'dataset', 'freeze', 'cases'}。
    fields(data, {"schemaVersion", "origin", "dataset", "freeze", "cases"})
    # 校验只接受整数类型且值为 1 的结构版本；不满足时报告 'UNSUPPORTED_SCHEMA'。
    require(type(data["schemaVersion"]) is int and data["schemaVersion"] == 1, "UNSUPPORTED_SCHEMA")
    # 校验来源只能声明为人工材料或合成元数据；不满足时报告 'INVALID_ORIGIN'。
    require(data["origin"] in ("DECLARED_HUMAN", "SYNTHETIC_METADATA"), "INVALID_ORIGIN")
    # 准备数据集定义，保存为 dataset；取值为 data['dataset']。
    dataset = data["dataset"]
    # 核对对象的完整字段集合：dataset, {'datasetId', 'version', 'primaryAnnotatorId', 'recordsManifestSha256'}。
    fields(dataset, {"datasetId", "version", "primaryAnnotatorId", "recordsManifestSha256"})
    # 逐个处理 ('datasetId', 'version', 'primaryAnnotatorId') 中的 name，分别校验并累计结果。
    for name in ("datasetId", "version", "primaryAnnotatorId"):
        # 检查标识符字符与长度：dataset[name]。
        token(dataset[name])
    # 检查小写 SHA-256 格式：dataset['recordsManifestSha256']。
    checked_hash(dataset["recordsManifestSha256"])
    # 核对对象的完整字段集合：data['freeze'], FREEZE_FIELDS。
    fields(data["freeze"], FREEZE_FIELDS)
    # 逐个处理 FREEZE_FIELDS - {'parametersSha256'} 中的 name，分别校验并累计结果。
    for name in FREEZE_FIELDS - {"parametersSha256"}:
        # 检查标识符字符与长度：data['freeze'][name]。
        token(data["freeze"][name])
    # 检查小写 SHA-256 格式：data['freeze']['parametersSha256']。
    checked_hash(data["freeze"]["parametersSha256"])
    # 准备当前用例列表，保存为 cases；取值为 sequence(data['cases'], 80)。
    cases = sequence(data["cases"], 80)
    # 准备已经出现的标识集合、已经出现的记录摘要集合、按状态或分层统计的数量、各分层的有效复核计数、材料问题分类计数，保存为 (seen, hashes, counts, reviews, issues)；取值为 (set(), set(), Counter(), Counter(), Counter())。
    seen, hashes, counts, reviews, issues = set(), set(), Counter(), Counter(), Counter()
    # 准备符合主标注人要求的标注数量，保存为 annotated；取值为 0。
    annotated = 0
    # 逐个处理 cases 中的 case，分别校验并累计结果。
    for case in cases:
        # 核对对象的完整字段集合：case, CASE_FIELDS。
        fields(case, CASE_FIELDS)
        # 准备通过格式检查的标识符，保存为 identifier；取值为 token(case['caseId'])。
        identifier = token(case["caseId"])
        # 校验数据集中的用例 ID 不能重复；不满足时报告 'DUPLICATE_CASE'。
        require(identifier not in seen, "DUPLICATE_CASE")
        # 把 identifier 加入 seen，用于后续去重检查。
        seen.add(identifier)
        # 校验用例分层必须属于预先定义的五类之一；不满足时报告 'INVALID_STRATUM'。
        require(type(case["stratum"]) is str and case["stratum"] in TARGETS, "INVALID_STRATUM")
        # 累计 counts[case['stratum']]，把当前样本的数量或状态纳入统计。
        counts[case["stratum"]] += 1
        # 准备通过格式检查的记录摘要，保存为 digest；取值为 checked_hash(case['recordSha256'])。
        digest = checked_hash(case["recordSha256"])
        # 校验不同用例不能使用同一记录摘要充数；不满足时报告 'DUPLICATE_RECORD_HASH'。
        require(digest not in hashes, "DUPLICATE_RECORD_HASH")
        # 把 digest 加入 hashes，用于后续去重检查。
        hashes.add(digest)
        # 准备当前标注声明，保存为 annotation；取值为 case['annotation']。
        annotation = case["annotation"]
        # 准备当前标注日期，保存为 annotation_date；取值为 None。
        annotation_date = None
        # 准备标注者是否为声明的主标注人，保存为 primary；取值为 False。
        primary = False
        # 当 annotation is None 时处理此分支，具体结果由下面的语句确定。
        if annotation is None:
            # 累计 issues['ANNOTATION_MISSING']，把当前样本的数量或状态纳入统计。
            issues["ANNOTATION_MISSING"] += 1
        else:
            # 核对对象的完整字段集合：annotation, {'annotatorId', 'annotatedOn'}。
            fields(annotation, {"annotatorId", "annotatedOn"})
            # 检查标识符字符与长度：annotation['annotatorId']。
            token(annotation["annotatorId"])
            # 准备当前标注日期，保存为 annotation_date；取值为 checked_date(annotation['annotatedOn'])。
            annotation_date = checked_date(annotation["annotatedOn"])
            # 准备标注者是否为声明的主标注人，保存为 primary；取值为 annotation['annotatorId'] == dataset['primaryAnnotatorId']。
            primary = annotation["annotatorId"] == dataset["primaryAnnotatorId"]
            # 累计 annotated，把当前样本的数量或状态纳入统计。
            annotated += primary
            # 当 not primary 时处理此分支，具体结果由下面的语句确定。
            if not primary:
                # 累计 issues['ANNOTATOR_NOT_PRIMARY']，把当前样本的数量或状态纳入统计。
                issues["ANNOTATOR_NOT_PRIMARY"] += 1
        # 准备当前复核声明，保存为 review；取值为 case['review']。
        review = case["review"]
        # 当 review is None 时处理此分支，具体结果由下面的语句确定。
        if review is None:
            # 跳过当前不适用的记录，继续检查后续记录。
            continue  # Only the stratified 20% is required to have a review declaration.
        # 核对对象的完整字段集合：review, {'reviewerId', 'reviewedOn', 'recordSha256', 'outcome', 'decisionSha256', 'resolution'}。
        fields(review, {"reviewerId", "reviewedOn", "recordSha256", "outcome",
                        "decisionSha256", "resolution"})
        # 准备复核者 ID，保存为 reviewer；取值为 token(review['reviewerId'])。
        reviewer = token(review["reviewerId"])
        # 准备复核日期，保存为 reviewed_on；取值为 checked_date(review['reviewedOn'])。
        reviewed_on = checked_date(review["reviewedOn"])
        # 检查小写 SHA-256 格式：review['recordSha256']。
        checked_hash(review["recordSha256"])
        # 检查小写 SHA-256 格式：review['decisionSha256']。
        checked_hash(review["decisionSha256"])
        # 校验复核结论只允许一致、有争议或已解决；不满足时报告 'INVALID_OUTCOME'。
        require(review["outcome"] in ("AGREED", "DISAGREED", "RESOLVED"), "INVALID_OUTCOME")
        # 准备争议解决声明，保存为 resolution；取值为 review['resolution']。
        resolution = review["resolution"]
        # 准备争议解决日期，保存为 resolved_on；取值为 None。
        resolved_on = None
        # 当 resolution is not None 时处理此分支，具体结果由下面的语句确定。
        if resolution is not None:
            # 核对对象的完整字段集合：resolution, {'resolvedOn', 'finalRecordSha256', 'conclusionSha256'}。
            fields(resolution, {"resolvedOn", "finalRecordSha256", "conclusionSha256"})
            # 准备争议解决日期，保存为 resolved_on；取值为 checked_date(resolution['resolvedOn'])。
            resolved_on = checked_date(resolution["resolvedOn"])
            # 检查小写 SHA-256 格式：resolution['finalRecordSha256']。
            checked_hash(resolution["finalRecordSha256"])
            # 检查小写 SHA-256 格式：resolution['conclusionSha256']。
            checked_hash(resolution["conclusionSha256"])
        # 准备当前复核的异常原因列表，保存为 faults；取值为 []。
        faults = []
        # 当 annotation is None 时处理此分支，具体结果由下面的语句确定。
        if annotation is None:
            # 将 'ORPHAN_REVIEW' 加入 faults，保留本轮处理结果。
            faults.append("ORPHAN_REVIEW")
        # 当 reviewer == dataset['primaryAnnotatorId'] or (annotation is not None and reviewer == annotation['annotatorId']) 时处理此分支，具体结果由下面的语句确定。
        if reviewer == dataset["primaryAnnotatorId"] or (
                annotation is not None and reviewer == annotation["annotatorId"]):
            # 将 'REVIEWER_NOT_DISTINCT' 加入 faults，保留本轮处理结果。
            faults.append("REVIEWER_NOT_DISTINCT")
        # 当 annotation_date is not None and reviewed_on < annotation_date 时处理此分支，具体结果由下面的语句确定。
        if annotation_date is not None and reviewed_on < annotation_date:
            # 将 'REVIEW_PRECEDES_ANNOTATION' 加入 faults，保留本轮处理结果。
            faults.append("REVIEW_PRECEDES_ANNOTATION")
        # 当 review['recordSha256'] != digest 时处理此分支，具体结果由下面的语句确定。
        if review["recordSha256"] != digest:
            # 将 'STALE_REVIEW' 加入 faults，保留本轮处理结果。
            faults.append("STALE_REVIEW")
        # 当 review['outcome'] == 'DISAGREED' 时处理此分支，具体结果由下面的语句确定。
        if review["outcome"] == "DISAGREED":
            # 将 'UNRESOLVED_DISAGREEMENT' 加入 faults，保留本轮处理结果。
            faults.append("UNRESOLVED_DISAGREEMENT")
        # 当 review['outcome'] == 'RESOLVED' 时处理此分支，具体结果由下面的语句确定。
        if review["outcome"] == "RESOLVED":
            # 当 resolution is None 时处理此分支，具体结果由下面的语句确定。
            if resolution is None:
                # 将 'RESOLUTION_MISSING' 加入 faults，保留本轮处理结果。
                faults.append("RESOLUTION_MISSING")
            else:
                # 当 resolution['finalRecordSha256'] != digest 时处理此分支，具体结果由下面的语句确定。
                if resolution["finalRecordSha256"] != digest:
                    # 将 'RESOLUTION_HASH_MISMATCH' 加入 faults，保留本轮处理结果。
                    faults.append("RESOLUTION_HASH_MISMATCH")
                # 当 resolved_on > reviewed_on or (annotation_date is not None and resolved_on < annotation_date) 时处理此分支，具体结果由下面的语句确定。
                if resolved_on > reviewed_on or (
                        annotation_date is not None and resolved_on < annotation_date):
                    # 将 'RESOLUTION_DATE_MISMATCH' 加入 faults，保留本轮处理结果。
                    faults.append("RESOLUTION_DATE_MISMATCH")
        # 当 resolution is not None 时处理此分支，具体结果由下面的语句确定。
        elif resolution is not None:
            # 将 'UNEXPECTED_RESOLUTION' 加入 faults，保留本轮处理结果。
            faults.append("UNEXPECTED_RESOLUTION")
        # 更新 issues 中的指定字段：faults。
        issues.update(faults)
        # 当 primary and (not faults) 时处理此分支，具体结果由下面的语句确定。
        if primary and not faults:
            # 累计 reviews[case['stratum']]，把当前样本的数量或状态纳入统计。
            reviews[case["stratum"]] += 1
    # 校验数据集摘要必须绑定当前有序用例身份、分层和记录摘要；不满足时报告 'DATASET_BINDING_MISMATCH'。
    require(dataset["recordsManifestSha256"] == case_manifest_sha(cases), "DATASET_BINDING_MISMATCH")
    # 当 len(cases) != 80 时处理此分支，具体结果由下面的语句确定。
    if len(cases) != 80:
        # 累计 issues['CASE_COUNT_MISMATCH']，把当前样本的数量或状态纳入统计。
        issues["CASE_COUNT_MISMATCH"] += 1
    # 逐个处理 TARGETS.items() 中的 (name, expected)，分别校验并累计结果。
    for name, expected in TARGETS.items():
        # 当 counts[name] != expected 时处理此分支，具体结果由下面的语句确定。
        if counts[name] != expected:
            # 累计 issues['STRATUM_COUNT_MISMATCH']，把当前样本的数量或状态纳入统计。
            issues["STRATUM_COUNT_MISMATCH"] += 1
        # 当 reviews[name] < REVIEW_TARGETS[name] 时处理此分支，具体结果由下面的语句确定。
        if reviews[name] < REVIEW_TARGETS[name]:
            # 累计 issues['STRATUM_REVIEW_SHORTFALL']，把当前样本的数量或状态纳入统计。
            issues["STRATUM_REVIEW_SHORTFALL"] += 1
    # 当 data['origin'] == 'SYNTHETIC_METADATA' 时处理此分支，具体结果由下面的语句确定。
    if data["origin"] == "SYNTHETIC_METADATA":
        # 累计 issues['SYNTHETIC_DECLARATION']，把当前样本的数量或状态纳入统计。
        issues["SYNTHETIC_DECLARATION"] += 1
    # 准备数量与声明协议是否满足，保存为 complete；取值为 protocol_complete(counts, annotated, reviews, issues, data['origin'])。
    complete = protocol_complete(counts, annotated, reviews, issues, data["origin"])
    # 返回材料数量、分层覆盖及问题计数；完整声明仍不证明真实数据或人工身份。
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


# 逐级以禁止跟随链接的方式打开父目录，并向调用方提供目录描述符。
@contextmanager
def checked_parent(root, path, directory):
    """Open every directory without following links; never resolve user-provided includes."""
    # 准备仓库或夹具根目录、经过限制的文件路径，保存为 (root, path)；取值为 (Path(root).absolute(), Path(path).absolute())。
    root, path = Path(root).absolute(), Path(path).absolute()
    # 校验文件必须是指定允许目录中的普通 JSON 路径；不满足时报告 'UNSAFE_PATH'。
    require(".." not in root.parts and ".." not in path.parts and path.suffix == ".json", "UNSAFE_PATH")
    # 捕获本段可能出现的解析或文件异常，在下方转成受控诊断或释放资源。
    try:
        # 准备相对于允许根目录的路径，保存为 relative；取值为 path.relative_to(root / directory)。
        relative = path.relative_to(root / directory)
    except ValueError:
        # 抛出 InvalidInput('UNSAFE_PATH')，拒绝当前非法输入或结束命令行入口。
        raise InvalidInput("UNSAFE_PATH") from None
    # 校验文件必须是指定允许目录中的普通 JSON 路径；不满足时报告 'UNSAFE_PATH'。
    require(all(not part.startswith(".") for part in relative.parts), "UNSAFE_PATH")
    # 准备禁止跟随链接的目录打开选项，保存为 flags；取值为 os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW。
    flags = os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW
    # 准备当前打开的目录或文件描述符，保存为 descriptor；取值为 os.open('/', flags)。
    descriptor = os.open("/", flags)
    # 捕获本段可能出现的解析或文件异常，在下方转成受控诊断或释放资源。
    try:
        # 逐个处理 path.parent.parts[1:] 中的 part，分别校验并累计结果。
        for part in path.parent.parts[1:]:
            # 捕获本段可能出现的解析或文件异常，在下方转成受控诊断或释放资源。
            try:
                # 准备新打开的子目录描述符，保存为 opened；取值为 os.open(part, flags, dir_fd=descriptor)。
                opened = os.open(part, flags, dir_fd=descriptor)
            except OSError as error:
                # 当 error.errno in (errno.ELOOP, errno.ENOTDIR) 时处理此分支，具体结果由下面的语句确定。
                if error.errno in (errno.ELOOP, errno.ENOTDIR):
                    # 抛出 InvalidInput('SYMLINK_PATH')，拒绝当前非法输入或结束命令行入口。
                    raise InvalidInput("SYMLINK_PATH") from None
                # 继续抛出原异常，保留已经确定的错误类型。
                raise
            # 关闭已打开的描述符 descriptor，避免句柄泄漏。
            os.close(descriptor)
            # 准备当前打开的目录或文件描述符，保存为 descriptor；取值为 opened。
            descriptor = opened
        yield descriptor, path.name
    finally:
        # 关闭已打开的描述符 descriptor，避免句柄泄漏。
        os.close(descriptor)


# 从允许的输入目录有界读取文件，再按当前工具的 JSON 契约解析。
def read_input(root, path):
    # 在上下文中使用 checked_parent(root, path, 'backend/tools/retrieval-eval/inputs')，退出时关闭对应句柄。
    with checked_parent(root, path, "backend/tools/retrieval-eval/inputs") as (parent, name):
        # 捕获本段可能出现的解析或文件异常，在下方转成受控诊断或释放资源。
        try:
            # 准备当前打开的目录或文件描述符，保存为 descriptor；取值为 os.open(name, os.O_RDONLY | os.O_NOFOLLOW | os.O_NONBLOCK, dir_fd=parent)。
            descriptor = os.open(name, os.O_RDONLY | os.O_NOFOLLOW | os.O_NONBLOCK, dir_fd=parent)
        except OSError as error:
            # 当 error.errno == errno.ELOOP 时处理此分支，具体结果由下面的语句确定。
            if error.errno == errno.ELOOP:
                # 抛出 InvalidInput('SYMLINK_PATH')，拒绝当前非法输入或结束命令行入口。
                raise InvalidInput("SYMLINK_PATH") from None
            # 继续抛出原异常，保留已经确定的错误类型。
            raise
        # 捕获本段可能出现的解析或文件异常，在下方转成受控诊断或释放资源。
        try:
            # 校验输入描述符必须指向普通文件，不能是目录或其他特殊文件；不满足时报告 'INVALID_FILE'。
            require(stat.S_ISREG(os.fstat(descriptor).st_mode), "INVALID_FILE")
        except BaseException:
            # 关闭已打开的描述符 descriptor，避免句柄泄漏。
            os.close(descriptor)
            # 继续抛出原异常，保留已经确定的错误类型。
            raise
        # 在上下文中使用 os.fdopen(descriptor, 'rb')，退出时关闭对应句柄。
        with os.fdopen(descriptor, "rb") as stream:
            # 准备有大小限制的原始输入字节，保存为 raw；取值为 stream.read(MAX_BYTES + 1)。
            raw = stream.read(MAX_BYTES + 1)
        # 校验输入字节数不能超过当前工具上限；不满足时报告 'INPUT_TOO_LARGE'。
        require(len(raw) <= MAX_BYTES, "INPUT_TOO_LARGE")
        # 同时返回受限读取的原始字节与解析对象，便于上层绑定输入摘要。
        return raw, decode(raw)


# 在允许的证据目录独占创建新报告，避免覆盖已有证据。
def save_output(root, path, report):
    # 校验输出名称必须使用当前报告类型规定的前缀与 JSON 后缀；不满足时报告 'UNSAFE_OUTPUT_NAME'。
    require(re.fullmatch(r"golden-materials-[A-Za-z0-9_.-]+\.json", Path(path).name), "UNSAFE_OUTPUT_NAME")
    # 准备编码后的 JSON 报告，保存为 encoded；取值为 (json.dumps(report, indent=2, ensure_ascii=False, allow_nan=False) + '\n').encode()。
    encoded = (json.dumps(report, indent=2, ensure_ascii=False, allow_nan=False) + "\n").encode()
    # 在上下文中使用 checked_parent(root, path, 'backend/docs/day65/evidence')，退出时关闭对应句柄。
    with checked_parent(root, path, "backend/docs/day65/evidence") as (parent, name):
        # 准备当前打开的目录或文件描述符，保存为 descriptor；取值为 os.open(name, os.O_WRONLY | os.O_CREAT | os.O_EXCL | os.O_NOFOLLOW, 384, dir_fd=parent)。
        descriptor = os.open(name, os.O_WRONLY | os.O_CREAT | os.O_EXCL | os.O_NOFOLLOW, 0o600, dir_fd=parent)
        # 在上下文中使用 os.fdopen(descriptor, 'wb')，退出时关闭对应句柄。
        with os.fdopen(descriptor, "wb") as stream:
            # 把编码后的报告写入当前独占打开的新文件。
            stream.write(encoded)


# 解析命令行参数，组织离线检查并输出报告或固定失败诊断。
def main(argv=None):
    # 准备命令行参数解析器，保存为 parser；取值为 argparse.ArgumentParser(description=__doc__)。
    parser = argparse.ArgumentParser(description=__doc__)
    # 声明命令行参数 'input' 及其类型、默认值或用途。
    parser.add_argument("input", type=Path)
    # 声明命令行参数 '--output' 及其类型、默认值或用途。
    parser.add_argument("--output", type=Path)
    # 准备解析后的命令行参数，保存为 args；取值为 parser.parse_args(argv)。
    args = parser.parse_args(argv)
    # 准备仓库或夹具根目录，保存为 root；取值为 Path(__file__).absolute().parents[3]。
    root = Path(__file__).absolute().parents[3]
    # 捕获本段可能出现的解析或文件异常，在下方转成受控诊断或释放资源。
    try:
        # 准备有大小限制的原始输入字节、解析后的输入对象，保存为 (raw, data)；取值为 read_input(root, args.input)。
        raw, data = read_input(root, args.input)
        # 调用 inspect_materials 检查当前输入，将结果保存在 report 供后续断言。
        report = inspect_materials(data)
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
        # 输出结构化检查结果；失败路径只携带受控诊断。
        print(json.dumps({"status": "REJECTED", "reason": str(error) if isinstance(error, InvalidInput)
                          else type(error).__name__, "gate": "NOT_EVALUATED",
                          "formalDatasetReview": "NOT_EVALUATED", "dataAuthenticity": "NOT_VERIFIED",
                          "reviewerIdentity": "NOT_VERIFIED"}))
        # 以 0 表示本轮处理满足当前工具的成功条件，以非零值向调用方报告输入拒绝或检查未通过。
        return 2


# 仅在命令行直接执行文件时进入主流程，作为模块导入时不启动。
if __name__ == "__main__":
    # 抛出 SystemExit(main())，拒绝当前非法输入或结束命令行入口。
    raise SystemExit(main())
