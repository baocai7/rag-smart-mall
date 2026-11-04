"""Prepare locally reviewable product/SKU rows and transactional MySQL seed SQL."""
import hashlib
import json
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parent
PREFIX = "ECOMD3-"
ROOT_CATEGORY = 88701000
ATTRIBUTE = 88703001
WAREHOUSE = 88750001


def require(condition, message):
    if not condition:
        raise ValueError(message)


def sha(data):
    return hashlib.sha256(data).hexdigest()


def json_text(value):
    return json.dumps(value, ensure_ascii=False, separators=(",", ":"), sort_keys=True)


def sql(value):
    if value is None:
        return "NULL"
    if isinstance(value, int):
        return str(value)
    return "CONVERT(0x" + str(value).encode("utf-8").hex() + " USING utf8mb4)"


def catalog():
    manifest = json.loads((ROOT / "package.json").read_bytes())
    for name, expected in manifest["factsSha256"].items():
        require(name in {"catalog.json", "photos.json"} and sha((ROOT/name).read_bytes()) == expected,
                "The reviewed catalog or photo map changed")
    products = json.loads((ROOT / "catalog.json").read_bytes())
    photos = json.loads((ROOT / "photos.json").read_bytes())
    require(len(products) == len(photos) == manifest["products"], "Unexpected product count")
    require({p["key"] for p in products} == photos.keys(), "Unmatched image candidate")
    seen = set()
    for product in products:
        key = product["key"]
        require(product["productNo"] == PREFIX+key and product["photoTitle"] == photos[key], "Wrong batch namespace")
        require(product["priceBasis"] == "historical_reference_for_demo", "Unexpected demo pricing basis")
        for sku in product["skus"]:
            require(sku["code"] not in seen and sku["code"].startswith(PREFIX+key+"-"), "Duplicate SKU")
            seen.add(sku["code"])
            require(re.fullmatch(r"[0-9]{1,10}\.[0-9]{2}", sku["salePrice"]), "Invalid decimal price")
            require(sku["specJson"] == json_text({str(ATTRIBUTE): sku["configuration"]}) and
                    sku["specHash"] == sha(sku["specJson"].encode()), "Specification hash mismatch")
            require(sku["marketPrice"] is None and sku["weightGrams"] == 0 and sku["stock"] == 20,
                    "Unexpected demo configuration")
    require(len(seen) == manifest["skus"], "Unexpected SKU count")
    return products


def image_records(products):
    path = ROOT / "assets/manifest.json"
    require(path.exists(), "Photos have not been downloaded and reviewed. Run fetch_photos.py first.")
    records = json.loads(path.read_bytes())
    require(set(records) == {p["key"] for p in products}, "Image manifest does not match this batch")
    for product in products:
        record = records[product["key"]]
        require(record["title"] == product["photoTitle"], "Photo title mismatch")
        require(record.get("reviewed") is True, "Photo requires visual identity/PII review: "+product["key"])
        file = ROOT / record["path"]
        require(file.resolve().parent == (ROOT / "assets").resolve(), "Asset path leaves the package")
        raw = file.read_bytes()
        require(sha(raw) == record["sha256"] and 0 < len(raw) <= 10*1024*1024, "Invalid photo file")
        require(record["mime"] in {"image/png", "image/jpeg", "image/webp"}, "Unsupported photo MIME")
        require(bool(record.get("author")) and record.get("licenseUrl", "").startswith("https://creativecommons.org/"),
                "Missing image attribution")
        require(record.get("license") in {"CC0", "CC BY 2.0", "CC BY 2.5", "CC BY 3.0", "CC BY 4.0",
                                         "CC BY-SA 2.0", "CC BY-SA 2.5", "CC BY-SA 3.0", "CC BY-SA 4.0"},
                "Unapproved image licence")
    return records


def check_target(target):
    require(target.get("environment") == "dev", "Only an explicitly selected local dev target is supported")
    for field in ("database", "mysqlContainer", "mysqlUser"):
        require(isinstance(target.get(field), str) and re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9_.-]{0,63}", target[field]),
                "Invalid target field: "+field)
    require(not re.search(r"prod|staging|live", target["database"], re.I), "Production-like database refused")
    require(type(target.get("actorId")) is int and 0 < target["actorId"] < 2**63, "Invalid actor ID")
    require(re.fullmatch(r"[a-z0-9][a-z0-9.-]{1,61}[a-z0-9]", target.get("bucket", "")), "Invalid bucket")
    require(type(target.get("publish", False)) is bool and type(target.get("indexingAuthorized", False)) is bool,
            "Publication and indexing settings must be booleans")
    require(not target.get("publish", False) or target.get("indexingAuthorized", False),
            "Publishing requires explicit authorization for the configured search/embedding provider")


def sql_seed(products, images, target):
    check_target(target)
    actor = target["actorId"]
    publish = target.get("publish", False)
    product_status = "ON_SALE" if publish else "DRAFT"
    tables = []

    def table(name, columns, rows, keys):
        tables.append((name, columns, rows, keys))

    categories = sorted({(p["categoryCode"], p["category"]) for p in products})
    category_ids = {code: ROOT_CATEGORY+i for i, (code, _) in enumerate(categories, 1)}
    brands = sorted({(p["brandCode"], p["brand"]) for p in products})
    brand_ids = {code: 88702000+i for i, (code, _) in enumerate(brands, 1)}
    table("mall_category", ["id","parent_id","category_code","name","level","path","status"],
          [[ROOT_CATEGORY,None,"ECOMD3_ROOT","真实型号 · 毕设演示",1,"/","ENABLED"]]+
          [[category_ids[code],ROOT_CATEGORY,code,name,2,f"/{ROOT_CATEGORY}/","ENABLED"] for code,name in categories],
          ["id","category_code"])
    table("mall_brand", ["id","brand_code","name","description","status"],
          [[brand_ids[code],code,name,"真实品牌识别名；本批次用于毕设演示","ENABLED"] for code,name in brands],
          ["id","brand_code"])
    table("mall_attribute", ["id","attribute_code","name","value_type","status"],
          [[ATTRIBUTE,"ECOMD3_VARIANT","演示规格","TEXT","ENABLED"]], ["id","attribute_code"])
    table("mall_category_attribute", ["category_id","attribute_id","required_flag","sku_flag","sort_order"],
          [[category_ids[code],ATTRIBUTE,1,1,10] for code,_ in categories], ["category_id","attribute_id"])
    file_rows, product_rows, sku_rows, spec_rows, media_rows, inventory_rows, outbox_rows = [],[],[],[],[],[],[]
    for product in products:
        image = images[product["key"]]
        extension = Path(image["path"]).suffix
        object_key = f"ecommerce-import/v3/{product['key']}-{image['sha256']}{extension}"
        description = (
            f"真实型号：{product['realModel']}。本地毕设演示商品。\n"
            "页面售价为演示配置，采用已注明日期的历史发行标价作参考；库存每规格20件为模拟库存。"
            "重量0表示未提供业务重量。照片仅供型号外观参考，颜色及配件以所列规格说明为准。\n"
            f"价格资料日期：{product['sourceDate']}；资料来源：{product['sourceUrl']}\n"
            "资料归属：维基百科条目贡献者，CC BY-SA 4.0；https://creativecommons.org/licenses/by-sa/4.0/\n"
            f"图片作者：{image['author']}；图片来源：{image['sourceUrl']}；许可：{image['licenseUrl']}。"
            "图片使用来源服务提供的等比缩略版本，剥离附加元数据。"
        )
        file_rows.append([product["fileId"],target["bucket"],object_key,product["key"]+extension,image["mime"],
                          image["size"],bytes.fromhex(image["sha256"]),"PRODUCT_MEDIA","ACTIVE",actor])
        product_rows.append([product["id"],product["productNo"],category_ids[product["categoryCode"]],
                             brand_ids[product["brandCode"]],product["title"],"本地演示价 · 历史资料有出处",
                             description,"仅供本地毕设演示，支付及履约使用项目演示流程。",product_status,1,0,actor,actor])
        for sku in product["skus"]:
            sku_rows.append([sku["id"],product["id"],sku["code"],sku["specJson"],bytes.fromhex(sku["specHash"]),
                             sku["salePrice"],None,0,"ENABLED",0])
            spec_rows.append([sku["id"],ATTRIBUTE,sku["configuration"],10])
            inventory_rows.append([sku["inventoryId"],WAREHOUSE,sku["id"],sku["stock"],0,0])
        media_rows.append([product["mediaId"],product["id"],product["fileId"],"IMAGE",1,10,
                           product["realModel"]+"型号外观参考照片"])
        if publish:
            outbox_rows.append([product["outboxId"],str(product["outboxId"]).zfill(26),"PRODUCT",product["id"],1,
                               "PRODUCT_UPSERT",json_text(dict(productId=str(product["id"]),status="ON_SALE",targetVersion=1)),"NEW"])
    table("sys_file_object", ["id","bucket","object_key","original_name","content_type","size_bytes","sha256","biz_type","status","created_by"], file_rows, ["id","bucket","object_key"])
    table("mall_product", ["id","product_no","category_id","brand_id","title","subtitle","detail_html","service_policy","status","version","search_version","created_by","updated_by"], product_rows, ["id","product_no"])
    table("mall_sku", ["id","product_id","sku_code","spec_json","spec_hash","sale_price","market_price","weight_grams","status","version"],sku_rows,["id","sku_code","product_id","spec_hash"])
    table("mall_sku_spec", ["sku_id","attribute_id","value_text","sort_order"],spec_rows,["sku_id","attribute_id"])
    table("mall_product_media", ["id","product_id","file_id","media_type","is_main","sort_order","alt_text"],media_rows,["id","product_id","file_id"])
    table("mall_warehouse", ["id","warehouse_code","name","region_code","status"],
          [[WAREHOUSE,"ECOMD3_WH","毕设本地演示仓","310000","ENABLED"]],["id","warehouse_code"])
    table("mall_inventory", ["id","warehouse_id","sku_id","on_hand_qty","reserved_qty","version"],inventory_rows,["id","warehouse_id","sku_id"])
    table("ops_outbox_event", ["id","event_id","aggregate_type","aggregate_id","aggregate_version","event_type","payload_json","status"],outbox_rows,["id","event_id","aggregate_type","aggregate_id","aggregate_version","event_type"])

    def literal(value):
        return "0x"+value.hex() if isinstance(value, bytes) else sql(value)

    def guard(condition):
        return "SELECT IF(("+condition+"),1,(SELECT x FROM (SELECT 1 x UNION ALL SELECT 2) e)) AS import_guard;"

    statements = [
        "SET NAMES utf8mb4;",
        "SET SESSION sql_mode='STRICT_ALL_TABLES,NO_ENGINE_SUBSTITUTION';",
        guard("GET_LOCK(CONCAT(DATABASE(),':ECOMD3'),10)=1"),
        "SET TRANSACTION ISOLATION LEVEL SERIALIZABLE;",
        "START TRANSACTION;",
        guard("DATABASE()="+sql(target["database"])),
        guard(f"EXISTS(SELECT 1 FROM sys_user u JOIN sys_user_role ur ON ur.user_id=u.id "
              f"JOIN sys_role r ON r.id=ur.role_id WHERE u.id={actor} AND u.status='ACTIVE' "
              "AND u.deleted_at IS NULL AND r.role_code='PLATFORM_ADMIN' AND r.status='ACTIVE')"),
    ]
    # Lock and verify collisions before the first insert. Inserts never update existing rows.
    for name, columns, rows, keys in tables:
        for row in rows:
            values = dict(zip(columns,row))
            primary = keys[0]
            match = [f"t.{primary}={literal(values[primary])}"]
            if primary == "id":
                if "sku_code" in keys:
                    match.append("t.sku_code="+literal(values["sku_code"]))
                    match.append("(t.product_id="+literal(values["product_id"])+" AND t.spec_hash="+literal(values["spec_hash"])+")")
                elif "object_key" in keys:
                    match.append("(t.bucket="+literal(values["bucket"])+" AND t.object_key="+literal(values["object_key"])+")")
                elif "warehouse_id" in keys:
                    match.append("(t.warehouse_id="+literal(values["warehouse_id"])+" AND t.sku_id="+literal(values["sku_id"])+")")
                elif name == "mall_product_media":
                    match.append("(t.product_id="+literal(values["product_id"])+" AND t.file_id="+literal(values["file_id"])+")")
                elif name == "ops_outbox_event":
                    match.append("t.event_id="+literal(values["event_id"]))
                    match.append("(t.aggregate_type='PRODUCT' AND t.aggregate_id="+literal(values["aggregate_id"])+" AND t.aggregate_version=1 AND t.event_type='PRODUCT_UPSERT')")
                elif len(keys) > 1:
                    match.append("t."+keys[1]+"="+literal(values[keys[1]]))
            else:
                match = [" AND ".join("t."+key+"="+literal(values[key]) for key in keys)]
            same = " AND ".join("t."+key+" <=> "+literal(values[key]) for key in keys)
            if name == "sys_file_object":
                same += " AND t.sha256="+literal(values["sha256"])+" AND t.size_bytes="+str(values["size_bytes"])
            statements.append(guard(f"NOT EXISTS(SELECT 1 FROM {name} t WHERE ({' OR '.join(match)}) AND NOT({same}))"))
    for product in products:
        statements.append(f"SET @fresh_{product['id']}=NOT EXISTS(SELECT 1 FROM mall_product WHERE id={product['id']});")
    for name, columns, rows, keys in tables:
        primary_keys = keys[:1] if keys[0] == "id" else keys
        for row in rows:
            values = dict(zip(columns,row))
            exists = " AND ".join(key+"="+literal(values[key]) for key in primary_keys)
            when = f"NOT EXISTS(SELECT 1 FROM {name} WHERE {exists})"
            if name == "ops_outbox_event":
                when += f" AND @fresh_{values['aggregate_id']}=1"
            statements.append(f"INSERT INTO {name} ({','.join(columns)}) SELECT "+",".join(map(literal,row))+" WHERE "+when+";")
    statements.extend(["COMMIT;","SELECT RELEASE_LOCK(CONCAT(DATABASE(),':ECOMD3'));","SELECT 'ECOMD3_IMPORT_OK';"])
    return "\n".join(statements)+"\n"
