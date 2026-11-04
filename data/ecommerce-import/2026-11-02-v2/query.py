"""Read the offline price evidence with explicit region, basis and unit filters."""
import argparse
from contextlib import closing
import json
import sqlite3
import sys

from prepare import DB_NAME, ROOT, minor

BASES = {
    "purchase": ("sample_purchase", "sample_purchase_per_metre", "sample_purchase_quantity_average"),
    "release": ("release_config", "release_model", "release_floor"),
    "snapshot": ("chain_single_item_listed",),
}


def query(args):
    kind = args.kind or ("snapshot" if args.region == "HK" else "purchase")
    clauses = ["region = ?", "currency = ?"]
    values = [args.region, "HKD" if args.region == "HK" else "CNY"]
    selected = BASES[kind]
    if args.basis:
        if args.basis not in selected:
            raise ValueError("The selected basis does not belong to this kind.")
        selected = (args.basis,)
    clauses.append("basis IN (" + ",".join("?" for _ in selected) + ")")
    values.extend(selected)
    for column, value in (("brand", args.brand), ("category", args.category),
                          ("channel", args.platform), ("unit", args.unit)):
        if value:
            clauses.append(column + " = ?")
            values.append(value)
    if args.keyword:
        clauses.append("instr(lower(brand || ' ' || name || ' ' || coalesce(model,'') || ' ' || "
                       "coalesce(configuration,'')), lower(?)) > 0")
        values.append(args.keyword)
    if args.max_price is not None:
        clauses.append("amount_minor <= ?")
        values.append(minor(args.max_price))
    if args.sort == "price" and (not args.basis or not args.unit):
        raise ValueError("Price sorting requires both --basis and --unit.")
    order = "amount_minor, record_id" if args.sort == "price" else "brand, name, record_id"
    where = " AND ".join(clauses)
    database = ROOT / "release" / DB_NAME
    with closing(sqlite3.connect(database.as_uri() + "?mode=ro&immutable=1", uri=True)) as connection:
        connection.row_factory = sqlite3.Row
        total = connection.execute("SELECT COUNT(*) FROM prices WHERE " + where, values).fetchone()[0]
        cursor = connection.execute("SELECT * FROM prices WHERE " + where + " ORDER BY " + order + " LIMIT ?",
                                    [*values, args.limit])
        items = []
        for record in cursor:
            item = dict(record)
            cents = item.pop("amount_minor")
            item["amount"] = f"{cents // 100}.{cents % 100:02d}"
            items.append(item)
    return dict(region=args.region, kind=kind, matched=total, returned=len(items), items=items)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("keyword", nargs="?", default="")
    parser.add_argument("--region", choices=("CN-mainland", "HK"), default="CN-mainland")
    parser.add_argument("--kind", choices=tuple(BASES))
    parser.add_argument("--basis", choices=tuple(basis for group in BASES.values() for basis in group))
    parser.add_argument("--brand")
    parser.add_argument("--category")
    parser.add_argument("--platform", help="exact source channel, preserving combined or missing channels")
    parser.add_argument("--unit")
    parser.add_argument("--max-price", help="positive amount with at most two decimals, in the region's currency")
    parser.add_argument("--sort", choices=("name", "price"), default="name")
    parser.add_argument("--limit", type=int, default=20)
    args = parser.parse_args()
    if not 1 <= args.limit <= 200:
        parser.error("--limit must be between 1 and 200")
    print(json.dumps(query(args), ensure_ascii=False, indent=2))


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, sqlite3.Error) as error:
        sys.exit(str(error))
