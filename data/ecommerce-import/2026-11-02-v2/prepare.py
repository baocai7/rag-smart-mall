"""Build a new research database or verify the distributed one, entirely offline."""
import argparse
from collections import Counter
from contextlib import closing
from datetime import date
from decimal import Decimal
import hashlib
import json
from pathlib import Path
import re
import sqlite3
import sys

ROOT = Path(__file__).resolve().parent
V1 = ROOT.parent / "2026-11-02-v1" / "release"
DAY = "2026-11-02"
DB_NAME = "catalog-research.sqlite3"
RIGHTS = "报告署名引用；再分发和商业展示许可待核"
HK_RIGHTS = "香港消费者委员会（数据知识产权拥有人），香港特别行政区政府 DATA.GOV.HK；https://data.gov.hk/en/terms-and-conditions"
FIELDS = ("record_id", "item_ref", "region", "currency", "category", "brand", "name",
          "model", "configuration", "basis", "amount_minor", "unit", "channel", "shop",
          "offer_text", "event_date", "report_date", "snapshot_date", "retrieved_on",
          "source_url", "source_locator", "rights")


def require(condition, message):
    if not condition:
        raise ValueError(message)


def digest(blob):
    return hashlib.sha256(blob).hexdigest()


def packed(row):
    return json.dumps(row, ensure_ascii=False, sort_keys=True, separators=(",", ":"))


def minor(amount):
    require(isinstance(amount, str) and re.fullmatch(r"[0-9]{1,10}(?:\.[0-9]{1,2})?", amount),
            f"Invalid price: {amount!r}")
    result = int(Decimal(amount) * 100)
    require(result > 0, "Expected a positive observed price")
    return result


def fact_rows():
    sources = json.loads((ROOT / "sources.json").read_bytes())
    samples = (ROOT / "reviewed-samples.jsonl").read_text(encoding="utf-8").splitlines()
    rows = []
    for line in samples:
        s = json.loads(line)
        source = sources[s["src"]]
        channel = s["platform"]
        require(channel in {None, "京东", "天猫", "淘宝", "拼多多", "唯品会", "苏宁易购", "淘宝/天猫"},
                "Unexpected online platform")
        require(bool(channel) == bool(s["shop"]), "Missing channel or shop")
        require(source["url"].startswith("https://") and s["ref"] and s["name"] and s["brand"], "Missing provenance")
        published = source["published"]
        require(re.fullmatch(r"[0-9]{4}(-[0-9]{2}-[0-9]{2})?", published), "Invalid report date")
        require(date.fromisoformat(published if len(published) == 10 else published+"-01-01") <= date.fromisoformat(DAY),
                "Report from the future")
        key = f"CN:{s['src']}:{s['ref']}"
        basis = "sample_purchase"
        if s["src"] == "CAMP":
            basis = "sample_purchase_quantity_average"
        elif s["src"] == "PIPE":
            require(s["unit"] == "米", "Expected a per-metre quote")
            basis = "sample_purchase_per_metre"
        rows.append(dict(record_id=key, item_ref=key, region="CN-mainland", currency="CNY",
                         category=s["category"], brand=s["brand"], name=s["name"], model=s["model"],
                         configuration=s["spec"], basis=basis, amount_minor=minor(s["price"]),
                         unit=s["unit"], channel=channel, shop=s["shop"], offer_text=None,
                         event_date=None, report_date=published, snapshot_date=None, retrieved_on=DAY,
                         source_url=source["url"], source_locator=f"{source['table']} · {s['ref']}", rights=RIGHTS))
    require(len({r["record_id"] for r in rows}) == len(rows), "Duplicate source row")
    return rows


def v1_rows():
    manifest = json.loads((V1 / "manifest.json").read_bytes())

    def read(name):
        data = (V1 / name).read_bytes()
        require(digest(data) == manifest["outputSha256"][name], f"Changed V1 input: {name}")
        return [json.loads(line) for line in data.splitlines()]

    products = {s["productNo"]: s for s in read("cn-products.jsonl")}
    for price in read("cn-prices.jsonl"):
        key = price["productNo"]
        product = products[key]
        business_key = [key, price["basis"], price["configuration"], price["eventDate"]]
        yield dict(record_id="V1:"+digest(packed(business_key).encode()), item_ref=key, region="CN-mainland",
                   currency="CNY", category=product["category"], brand=product["brand"], name=product["title"],
                   model=None, configuration=price["configuration"], basis=price["basis"],
                   amount_minor=minor(price["amount"]), unit="件", channel=price["historicalChannel"],
                   shop=None, offer_text=None, event_date=price["eventDate"], report_date=None, snapshot_date=None,
                   retrieved_on=price["retrievedOn"], source_url=price["sourceUrl"], source_locator=price["locator"],
                   rights="维基百科条目贡献者，CC BY-SA 4.0；https://creativecommons.org/licenses/by-sa/4.0/")
    for product in read("hk-pricewatch.jsonl"):
        key = "HK:"+product["sourceCode"]
        for quote in product["prices"]:
            channel = quote["chain"]
            snapshot = product["snapshotDate"]
            yield dict(record_id=f"{key}:{channel}:{snapshot}", item_ref=key, region="HK", currency="HKD",
                       category=" > ".join(product["categoryPath"]), brand=product["brand"], name=product["title"],
                       model=None, configuration=None, basis=product["basis"], amount_minor=minor(quote["amount"]),
                       unit="单件包装", channel=channel, shop=None, offer_text=quote["offerText"],
                       event_date=None, report_date=None, snapshot_date=snapshot, retrieved_on=product["retrievedOn"],
                       source_url=product["sourceUrl"], source_locator=product["sourceCode"], rights=HK_RIGHTS)


def canonical(row):
    return tuple(row[field] for field in FIELDS)


def compile_data():
    new = fact_rows()
    rows = sorted([*new, *v1_rows()], key=lambda r: r["record_id"])
    require(len({r["record_id"] for r in rows}) == len(rows), "Duplicate observation")
    lines = b"".join((packed(row)+"\n").encode() for row in new)
    logical_hash = digest(b"".join((packed(row)+"\n").encode() for row in rows))
    counts = Counter(r["channel"] for r in new)
    summary = dict(version="2026-11-02-v2", retrievedOn=DAY, newObservations=len(new),
                   newDistinctBrandLabels=len({r["brand"] for r in new}),
                   newCategoryCounts=dict(Counter(r["category"] for r in new)),
                   newChannelCounts={k or "未逐行披露": v for k, v in counts.items()},
                   singleNamedPlatform=len(new)-counts[None]-counts["淘宝/天猫"],
                   totalRows=len(rows), allBasisCounts=dict(Counter(r["basis"] for r in rows)),
                   allRegionCounts=dict(Counter(r["region"] for r in rows)),
                   logicalRowsSha256=logical_hash, newJsonlSha256=digest(lines),
                   inputSha256={n: digest((ROOT/n).read_bytes()) for n in ("sources.json", "reviewed-samples.jsonl")},
                   v1ManifestSha256=digest((V1/"manifest.json").read_bytes()))
    return rows, lines, summary


def build(folder, rows, output, summary):
    folder.mkdir(exist_ok=False)
    db = folder / DB_NAME
    with db.open("xb"):
        pass
    with closing(sqlite3.connect(db.as_uri()+"?mode=rw", uri=True)) as cx:
        cx.execute("PRAGMA journal_mode=MEMORY")
        cx.execute("PRAGMA temp_store=MEMORY")
        cx.execute("""CREATE TABLE prices (
            record_id TEXT PRIMARY KEY, item_ref TEXT NOT NULL, region TEXT NOT NULL, currency TEXT NOT NULL,
            category TEXT NOT NULL, brand TEXT NOT NULL, name TEXT NOT NULL, model TEXT, configuration TEXT,
            basis TEXT NOT NULL, amount_minor INTEGER NOT NULL CHECK(amount_minor > 0), unit TEXT NOT NULL,
            channel TEXT, shop TEXT, offer_text TEXT, event_date TEXT, report_date TEXT, snapshot_date TEXT,
            retrieved_on TEXT NOT NULL, source_url TEXT NOT NULL, source_locator TEXT NOT NULL, rights TEXT NOT NULL,
            CHECK ((region='HK' AND currency='HKD') OR (region='CN-mainland' AND currency='CNY'))
        ) WITHOUT ROWID""")
        cx.executemany("INSERT INTO prices VALUES ("+",".join("?" for _ in FIELDS)+")", map(canonical, rows))
        cx.execute("CREATE INDEX price_lookup ON prices(region, currency, category, basis, unit, amount_minor)")
        cx.execute("CREATE INDEX price_brand ON prices(brand, region)")
        cx.commit()
    (folder / "cn-online-purchases.jsonl").write_bytes(output)
    (folder / "manifest.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2, sort_keys=True)+"\n", encoding="utf-8")


def verify(folder, rows, output, summary):
    require(json.loads((folder / "manifest.json").read_bytes()) == summary, "Manifest differs from inputs")
    require((folder / "cn-online-purchases.jsonl").read_bytes() == output, "New observation rows differ")
    with closing(sqlite3.connect((folder / DB_NAME).as_uri()+"?mode=ro&immutable=1", uri=True)) as cx:
        require(cx.execute("PRAGMA integrity_check").fetchone() == ("ok",), "Database integrity failure")
        cursor = cx.execute("SELECT "+",".join(FIELDS)+" FROM prices ORDER BY record_id")
        for row in rows:
            require(cursor.fetchone() == canonical(row), f"Database mismatch at {row['record_id']}")
        require(cursor.fetchone() is None, "Extra database row")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--export", type=Path, help="build in a new, previously nonexistent directory")
    args = parser.parse_args()
    rows, output, summary = compile_data()
    folder = args.export.resolve() if args.export else ROOT / "release"
    if args.export:
        build(folder, rows, output, summary)
    verify(folder, rows, output, summary)
    print(f"Verified {summary['newObservations']} new mainland purchase observations, {len(rows)} total price records.")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, OSError, sqlite3.Error) as error:
        sys.exit(str(error))
