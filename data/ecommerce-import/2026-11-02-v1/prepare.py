"""Offline preparation only; no network, credentials, database or API client."""
import argparse
from collections import Counter
from datetime import date
from decimal import Decimal
import gzip
import hashlib
import json
from pathlib import Path
import re
import sys
import unicodedata

ROOT = Path(__file__).resolve().parent
VERSION = "2026-11-02-v1"
DAY = "2026-11-02"
HK_SOURCE = "https://online-price-watch.consumer.org.hk/opw/opendata/pricewatch.json"
HK_ATTRIBUTION = "香港消费者委员会（数据知识产权拥有人）；香港特别行政区政府 DATA.GOV.HK"
HK_DIGEST = "9ff71434fdc9dde73b9ffd10964aefc779b5665d71d20dfe295da266c1071801"


def check(ok, msg):
    if not ok:
        raise ValueError(msg)


def clean(value):
    check(isinstance(value, str), "expected text")
    result = " ".join(unicodedata.normalize("NFKC", value).split())
    check(result and not any(unicodedata.category(c) == "Cc" for c in result), "invalid text")
    return result


def amount(value):
    check(type(value) in (str, int) and re.fullmatch(r"[0-9]{1,10}(\.[0-9]{1,2})?", str(value)),
          f"not a decimal amount: {value!r}")
    dec = Decimal(value)
    check(dec > 0, "zero or negative observation")
    return format(dec, ".2f")


def dump(obj, pretty=False):
    return json.dumps(obj, ensure_ascii=False, sort_keys=True, allow_nan=False,
                      indent=2 if pretty else None, separators=None if pretty else (",", ":"))


def lines(rows):
    return "".join(dump(r) + "\n" for r in rows).encode()


def sha(blob):
    return hashlib.sha256(blob).hexdigest()


def unique(key, seen, label):
    check(key not in seen, f"duplicate {label}: {key}")
    seen.add(key)


def mainland(data):
    check((data["retrievedOn"], data["region"], data["currency"], data["licence"]) ==
          (DAY, "CN-mainland", "CNY", "CC-BY-SA-4.0"), "unexpected mainland scope")
    catalog, prices, codes, obs, names = [], [], set(), set(), set()
    for key, title, brand, cat, source, event, basis, channel, variants in data["rows"]:
        no = "ECN-" + key
        check(re.fullmatch(r"[A-Z0-9][A-Z0-9_-]{0,31}", no), f"invalid productNo: {no}")
        title = clean(title)
        check(len(title.encode("utf-16-le")) // 2 <= 200, "title too long")
        unique(no, codes, "productNo")
        unique((brand, title.casefold()), names, "brand/title")
        check(brand in data["brands"] and cat in data["categories"], f"unmapped {no}")
        _, url, locator = data["sources"][source]
        check(re.fullmatch(r"https://(zh|en)\.wikipedia\.org/w/index\.php\?oldid=[1-9]\d*", url),
              f"unversioned source: {source}")
        check(re.fullmatch(r"\d{4}-\d{2}(-\d{2})?", event), f"bad date: {event}")
        check(date.fromisoformat(event + ("-01" if len(event) == 7 else "")) <= date.fromisoformat(DAY),
              "future release")
        check(variants and basis in {"release_config", "release_model", "release_floor"}, "bad basis")
        row = dict(productNo=no, title=title, brandCode=brand, brand=data["brands"][brand],
                   categoryCode=cat, category=data["categories"][cat], region=data["region"],
                   sourceId=source, sourceUrl=url, retrievedOn=DAY, licence=data["licence"])
        catalog.append(row)
        for variant, price in variants:
            check((variant is not None) == (basis == "release_config"), "model/config mismatch")
            variant = clean(variant) if variant is not None else None
            unique((no, variant, event), obs, "configuration/date")
            prices.append(dict(productNo=no, configuration=variant, eventDate=event, basis=basis,
                               historicalChannel=channel, currency=data["currency"], amount=amount(price),
                               region=data["region"], sourceId=source, sourceUrl=url, locator=locator,
                               retrievedOn=DAY, licence=data["licence"]))
    return sorted(catalog, key=lambda x: x["productNo"]), sorted(prices, key=lambda x: (x["productNo"], x["configuration"] or ""))


def hong_kong(raw):
    check(sha(raw) == HK_DIGEST, "HK source hash changed; prepare a new release")
    data = json.loads(raw)
    out, seen, duplicate_names, retailers = [], set(), Counter(), Counter()
    for p in data:
        check(type(p["code"]) in (str, int), "invalid OPW product code")
        code = str(p["code"])  # preserve original case; never treat the code as a GTIN
        check(re.fullmatch(r"[a-zA-Z0-9]+", code), f"bad code {code}")
        unique(code, seen, "OPW product code")
        title, brand, *cats = [clean(p[field]["zh-Hans"]) for field in
                              ("name", "brand", "cat1Name", "cat2Name", "cat3Name")]
        offers = {}
        for o in p["offers"]:
            check(o["supermarketCode"] not in offers, "duplicate offer for retailer")
            offers[o["supermarketCode"]] = o["zh-Hans"]
        quotes, chains = [], set()
        for q in sorted(p["prices"], key=lambda x: x["supermarketCode"]):
            chain = q["supermarketCode"]
            unique(chain, chains, f"chain in {code}")
            quotes.append(dict(chain=chain, amount=amount(q["price"]), offerText=offers.get(chain)))
            retailers[chain] += 1
        check(quotes and offers.keys() <= chains, f"unmatched price/offer: {code}")
        duplicate_names[(brand, title)] += 1
        out.append(dict(sourceCode=code, title=title, brand=brand, categoryPath=cats,
                        region="HK", currency="HKD", basis="chain_single_item_listed",
                        snapshotDate=DAY, retrievedOn=DAY, prices=quotes,
                        sourceUrl=HK_SOURCE, attribution=HK_ATTRIBUTION))
    return sorted(out, key=lambda x: x["sourceCode"]), retailers, sum(n > 1 for n in duplicate_names.values())


def compile_package():
    cn_bytes = (ROOT / "input/mainland.json").read_bytes()
    hk_bytes = gzip.decompress((ROOT / "input/hk-pricewatch.json.gz").read_bytes())
    data = json.loads(cn_bytes)
    cn, prices = mainland(data)
    hk, chains, collisions = hong_kong(hk_bytes)
    taxonomy = {k: data[k] for k in ("brands", "categories")}
    summary = {
        "version": VERSION, "retrievedOn": DAY,
        "mainland": {"products": len(cn), "brands": len({p["brandCode"] for p in cn}),
                     "categories": len({p["categoryCode"] for p in cn}), "priceObservations": len(prices),
                     "priceBasisCounts": dict(Counter(p["basis"] for p in prices)),
                     "historicalChannelObservations": sum(p["historicalChannel"] is not None for p in prices),
                     "currency": "CNY", "liveOffersVerified": 0, "sellableSkuRequests": 0},
        "hongKong": {"sourceProducts": len(hk), "distinctBrandLabels": len({p["brand"] for p in hk}),
                     "topLevelCategories": len({p["categoryPath"][0] for p in hk}),
                     "distinctLeafPaths": len({tuple(p["categoryPath"]) for p in hk}),
                     "chainCounts": dict(chains), "chainPriceObservations": sum(chains.values()),
                     "duplicateBrandTitleGroupsKeptByCode": collisions, "currency": "HKD",
                     "fileLastModifiedUTC": "2026-11-02T05:00:02Z", "sourceResponseUTC": "2026-11-02T06:16:45Z",
                     "sourceUrl": HK_SOURCE, "attribution": HK_ATTRIBUTION},
        "inputSha256": {"input/mainland.json": sha(cn_bytes), "hk-pricewatch.json (decompressed)": sha(hk_bytes)}
    }
    ids = {group: dict.fromkeys(sorted(taxonomy[group])) for group in taxonomy}
    files = {"cn-products.jsonl": lines(cn), "cn-prices.jsonl": lines(prices),
             "hk-pricewatch.jsonl": lines(hk), "cn-id-map.template.json": (dump(ids, True)+"\n").encode(),
             "cn-taxonomy.json": (dump(taxonomy, True)+"\n").encode()}
    summary["outputSha256"] = {name: sha(content) for name, content in files.items()}
    files["manifest.json"] = (dump(summary, True) + "\n").encode()
    return files, summary, cn


def draft_rows(cn, ids):
    for group, field in (("brands", "brandCode"), ("categories", "categoryCode")):
        check(isinstance(ids, dict) and isinstance(ids.get(group), dict), f"missing {group} mapping")
        required = {r[field] for r in cn}
        check(set(ids[group]) == required, f"missing/extra {group} codes")
        for value in ids[group].values():
            check(type(value) is int and 0 < value < 2**63, f"{group} needs a positive Java Long ID")
        check(len(set(ids[group].values())) == len(required), f"ambiguous {group} mapping")
    return [dict(method="POST", path="/api/v1/admin/products",
                 body=dict(productNo=p["productNo"], title=p["title"],
                           brandId=ids["brands"][p["brandCode"]], categoryId=ids["categories"][p["categoryCode"]]),
                 sourceUrl=p["sourceUrl"], licence=p["licence"]) for p in cn]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    group = parser.add_mutually_exclusive_group()
    group.add_argument("--export", type=Path, help="write all outputs into a NEW directory")
    group.add_argument("--drafts", type=Path, help="print unsubmitted mainland product requests for a local ID map")
    args = parser.parse_args()
    files, summary, cn = compile_package()
    if args.export:
        args.export.mkdir(exist_ok=False)
        for name, content in files.items():
            with (args.export / name).open("xb") as handle:
                handle.write(content)
    else:
        for name, content in files.items():
            check((ROOT / "release" / name).read_bytes() == content, f"release mismatch: {name}")
    if args.drafts:
        sys.stdout.buffer.write(lines(draft_rows(cn, json.loads(args.drafts.read_bytes()))))
    else:
        print(dump({"result": "exported" if args.export else "verified",
                    "mainland": summary["mainland"], "hongKong": summary["hongKong"]}, True))


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, KeyError, TypeError) as exc:
        sys.exit(f"Cannot prepare package: {exc}")
