"""Single entry point for a local-development demo import. Defaults to an offline plan."""
import argparse
from datetime import datetime, timezone
import getpass
import hashlib
import hmac
import json
import os
from pathlib import Path
import subprocess
import sys
from urllib.error import HTTPError
from urllib.parse import quote, urlsplit
from urllib.request import build_opener, HTTPRedirectHandler, ProxyHandler, Request

from bundle import ROOT, catalog, check_target, image_records, require, sha, sql_seed


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, request, fp, code, message, headers, url):
        raise ValueError("Redirect refused for a local authenticated request")


def local_endpoint(value):
    parsed = urlsplit(value)
    require(parsed.scheme in {"http", "https"} and parsed.hostname in {"127.0.0.1", "::1"},
            "Use an explicit loopback IP for the local service")
    require(not parsed.username and not parsed.password and not parsed.query and not parsed.fragment,
            "Credentials and query parameters do not belong in the service URL")
    require(parsed.path in {"", "/"}, "Expected the MinIO service origin without a path")
    return value.rstrip("/")


def signed_request(method, url, raw, access_key, secret_key, mime=None):
    parsed = urlsplit(url)
    now = datetime.now(timezone.utc)
    day, stamp = now.strftime("%Y%m%d"), now.strftime("%Y%m%dT%H%M%SZ")
    scope = day+"/us-east-1/s3/aws4_request"
    payload_hash = sha(raw)
    headers = {"host": parsed.netloc, "x-amz-content-sha256": payload_hash, "x-amz-date": stamp}
    if mime:
        headers["content-type"] = mime
        headers["x-amz-meta-sha256"] = payload_hash
    names = ";".join(sorted(headers))
    canonical = method+"\n"+parsed.path+"\n\n"
    canonical += "".join(name+":"+headers[name]+"\n" for name in sorted(headers))+"\n"+names+"\n"+payload_hash
    string_to_sign = "AWS4-HMAC-SHA256\n"+stamp+"\n"+scope+"\n"+sha(canonical.encode())
    key = ("AWS4"+secret_key).encode()
    for value in (day, "us-east-1", "s3", "aws4_request"):
        key = hmac.new(key, value.encode(), hashlib.sha256).digest()
    signature = hmac.new(key, string_to_sign.encode(), hashlib.sha256).hexdigest()
    headers["Authorization"] = "AWS4-HMAC-SHA256 Credential="+access_key+"/"+scope+", SignedHeaders="+names+", Signature="+signature
    request = Request(url, data=raw if method == "PUT" else None, method=method, headers=headers)
    return build_opener(ProxyHandler({}), NoRedirect()).open(request, timeout=30)


def upload_photos(products, images, target, access_key, secret_key):
    endpoint = local_endpoint(target["minioEndpoint"])
    for product in products:
        image = images[product["key"]]
        data = (ROOT/image["path"]).read_bytes()
        extension = Path(image["path"]).suffix
        key = f"ecommerce-import/v3/{product['key']}-{image['sha256']}{extension}"
        url = endpoint+"/"+quote(target["bucket"]+"/"+key, safe="/-_.~")
        try:
            with signed_request("GET", url, b"", access_key, secret_key) as response:
                existing = response.read(10*1024*1024+1)
                require(sha(existing) == image["sha256"], "Existing image content differs; import stopped")
        except HTTPError as error:
            require(error.code == 404, "MinIO read failed with HTTP "+str(error.code))
            with signed_request("PUT", url, data, access_key, secret_key, image["mime"]) as response:
                require(response.status in {200, 201}, "MinIO did not accept the image")
            with signed_request("GET", url, b"", access_key, secret_key) as response:
                require(sha(response.read(10*1024*1024+1)) == image["sha256"], "Uploaded image verification failed")
        print("Image verified: "+product["realModel"])


def mysql(target, password, statement):
    runtime = ROOT / ".runtime"
    runtime.mkdir(exist_ok=True)
    config = runtime / "docker"
    config.mkdir(exist_ok=True)
    command = [
        target["docker"], "--config", str(config), "--host", "unix:///var/run/docker.sock",
        "exec", "-i", "-e", "MYSQL_PWD", target["mysqlContainer"], "mysql",
        "--batch", "--raw", "--skip-column-names", "--default-character-set=utf8mb4",
        "-u"+target["mysqlUser"], target["database"],
    ]
    result = subprocess.run(command, input=statement, text=True, capture_output=True,
                            env={"PATH": os.defpath, "MYSQL_PWD": password}, timeout=180)
    if result.returncode:
        # Do not print raw database or Docker error output, which may contain sensitive target details.
        raise ValueError("MySQL command failed; no success receipt was issued. Check local access, target schema and namespace conflicts.")
    return result.stdout


def plan():
    products = catalog()
    missing, unreviewed = [], []
    manifest = ROOT / "assets/manifest.json"
    images = json.loads(manifest.read_bytes()) if manifest.exists() else {}
    for product in products:
        image = images.get(product["key"])
        if not image or not (ROOT/image["path"]).exists():
            missing.append(product["key"])
        elif image.get("reviewed") is not True:
            unreviewed.append(product["key"])
    if not missing and not unreviewed:
        image_records(products)
    return dict(products=len(products), skus=sum(len(p["skus"]) for p in products),
                demoStockPerSku=20, demoPriceBasis="dated historical reference",
                productStatus="DRAFT by default; initial ON_SALE requires separately authorized indexing",
                missingPhotos=missing, photosAwaitingVisualReview=unreviewed,
                databaseVerified=False, readyForApply=not missing and not unreviewed)


def configure():
    example = json.loads((ROOT/"target.example.json").read_bytes())
    local = ROOT/"target.local.json"
    if local.exists():
        return json.loads(local.read_bytes())
    print("Configure a local development target. Passwords are requested later and are never stored.")
    target = {}
    for name, default in example.items():
        value = input(f"{name} [{default}]: ").strip()
        if isinstance(default, bool):
            require(value.lower() in {"", "true", "false"}, "Enter true or false for "+name)
            target[name] = value.lower() == "true" if value else default
        else:
            target[name] = int(value or default) if name == "actorId" else value or default
    check_target(target)
    local_endpoint(target["minioEndpoint"])
    with local.open("x", encoding="utf-8") as handle:
        json.dump(target, handle, ensure_ascii=False, indent=2)
        handle.write("\n")
    return target


def apply(target):
    check_target(target)
    local_endpoint(target["minioEndpoint"])
    products = catalog()
    images = image_records(products)
    print(json.dumps(plan(), ensure_ascii=False, indent=2))
    require(input("Enter the exact local database name to import this demo batch: ").strip() == target["database"],
            "The selected database was not confirmed")
    if target.get("publish", False):
        require(input("Publishing queues the configured search/embedding worker. Type PUBLISH to confirm: ").strip() == "PUBLISH",
                "Publication was not confirmed")
    password = getpass.getpass("Local MySQL password: ")
    access_key = getpass.getpass("Local MinIO access key: ")
    secret_key = getpass.getpass("Local MinIO secret key: ")
    require(password and access_key and secret_key, "Credentials were not supplied")
    # Validate the local SQL connection before uploading anything. The transaction repeats all data guards.
    require(mysql(target, password, "SELECT 'LOCAL_SQL_READY';").strip() == "LOCAL_SQL_READY",
            "Unexpected local database response")
    statement = sql_seed(products, images, target)
    upload_photos(products, images, target, access_key, secret_key)
    output = mysql(target, password, statement)
    require("ECOMD3_IMPORT_OK" in output.splitlines(), "No committed import acknowledgement")
    ids = ",".join(str(p["id"]) for p in products)
    count_sql = ("SELECT COUNT(*) FROM mall_product WHERE id IN ("+ids+");"
                 "SELECT COUNT(*) FROM mall_sku WHERE product_id IN ("+ids+");"
                 "SELECT COUNT(*) FROM mall_inventory i JOIN mall_sku s ON s.id=i.sku_id "
                 "WHERE s.product_id IN ("+ids+");"
                 "SELECT COUNT(*) FROM mall_product_media WHERE product_id IN ("+ids+");")
    counts = [int(line) for line in mysql(target, password, count_sql).splitlines()]
    expected = [len(products), sum(len(p["skus"]) for p in products), sum(len(p["skus"]) for p in products), len(products)]
    require(counts == expected, "Import committed but the final row counts require investigation")
    receipt = dict(batch="ECOMD3", database=target["database"], products=counts[0], skus=counts[1],
                   inventoryRows=counts[2], images=counts[3], sqlSha256=sha(statement.encode()),
                   verifiedAt=datetime.now(timezone.utc).isoformat(),
                   searchIndex="PRODUCT_UPSERT queued" if target.get("publish", False) else "not queued for DRAFT import",
                   liveShoppingJourney="not executed by this seed importer")
    path = ROOT/".runtime"/("receipt-"+datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%S%fZ")+".json")
    with path.open("x", encoding="utf-8") as handle:
        json.dump(receipt, handle, ensure_ascii=False, indent=2)
    print(json.dumps(receipt, ensure_ascii=False, indent=2))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true", help="prompt for and import into a confirmed local dev target")
    parser.add_argument("--target", type=Path, help="explicit credential-free target JSON")
    args = parser.parse_args()
    if not args.apply:
        print(json.dumps(plan(), ensure_ascii=False, indent=2))
        return
    target = json.loads(args.target.read_bytes()) if args.target else configure()
    apply(target)


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, KeyError, subprocess.SubprocessError) as error:
        sys.exit(str(error))
