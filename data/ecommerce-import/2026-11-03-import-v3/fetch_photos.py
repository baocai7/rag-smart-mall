"""Acquire exact Wikimedia file candidates, enforce free licences and remove metadata."""
import argparse
from html.parser import HTMLParser
import json
import struct
import sys
import time
from urllib.parse import urlencode, urlsplit
from urllib.request import build_opener, HTTPRedirectHandler, ProxyHandler, Request
import zlib

from bundle import ROOT, catalog, require, sha

ALLOWED = {"CC0", "CC BY 2.0", "CC BY 2.5", "CC BY 3.0", "CC BY 4.0",
           "CC BY-SA 2.0", "CC BY-SA 2.5", "CC BY-SA 3.0", "CC BY-SA 4.0"}


class Text(HTMLParser):
    def __init__(self):
        super().__init__()
        self.parts = []

    def handle_data(self, value):
        self.parts.append(value)


def plain(value):
    parser = Text()
    parser.feed(value)
    return " ".join(" ".join(parser.parts).split())


class WikimediaRedirect(HTTPRedirectHandler):
    def redirect_request(self, request, fp, code, message, headers, url):
        require(urlsplit(url).scheme == "https" and urlsplit(url).hostname in
                {"commons.wikimedia.org", "upload.wikimedia.org", "thumb.wikimedia.org"},
                "Unexpected Wikimedia redirect")
        return super().redirect_request(request, fp, code, message, headers, url)


def download(url):
    parsed = urlsplit(url)
    require(parsed.scheme == "https" and parsed.hostname in
            {"commons.wikimedia.org", "upload.wikimedia.org", "thumb.wikimedia.org"}, "Unexpected asset host")
    request = Request(url, headers={"User-Agent": "GraduationCatalogImport/1.0 (read-only local teaching catalog)"})
    opener = build_opener(ProxyHandler({}), WikimediaRedirect())
    with opener.open(request, timeout=30) as response:
        body = response.read(10*1024*1024+1)
        require(len(body) <= 10*1024*1024, "Image or metadata response exceeds package limit")
        return body


def remove_metadata(raw):
    if raw.startswith(b"\x89PNG\r\n\x1a\n"):
        pos, output, image_data, ended, header = 8, bytearray(raw[:8]), False, False, False
        while pos < len(raw):
            require(pos+12 <= len(raw), "Truncated PNG")
            length = int.from_bytes(raw[pos:pos+4], "big")
            end = pos+12+length
            require(end <= len(raw), "Truncated PNG chunk")
            tag = raw[pos+4:pos+8]
            chunk = raw[pos+8:pos+8+length]
            require(zlib.crc32(tag+chunk) & 0xffffffff == int.from_bytes(raw[end-4:end], "big"), "Bad PNG checksum")
            require(header or tag == b"IHDR", "PNG header must be first")
            if tag == b"IHDR":
                require(not header and length == 13, "Invalid PNG header")
                header = True
                width, height = struct.unpack(">II", chunk[:8])
                require(128 <= width <= 8000 and 128 <= height <= 8000, "Unexpected PNG dimensions")
            require(tag not in {b"acTL", b"fcTL", b"fdAT"}, "Animated PNG is not a product photo")
            if tag in {b"IHDR", b"PLTE", b"IDAT", b"IEND", b"tRNS", b"cHRM", b"gAMA", b"iCCP", b"sRGB", b"pHYs"}:
                output.extend(raw[pos:end])
            image_data = image_data or tag == b"IDAT"
            if tag == b"IEND":
                ended = True
                break
            pos = end
        require(image_data and ended, "Incomplete PNG")
        return bytes(output), "image/png", ".png"
    require(raw.startswith(b"\xff\xd8"), "Only JPEG and PNG photos are accepted")
    pos, output, dimensions = 2, bytearray(raw[:2]), False
    while pos < len(raw):
        start = pos
        require(raw[pos] == 255, "Invalid JPEG marker")
        while pos < len(raw) and raw[pos] == 255:
            pos += 1
        require(pos < len(raw), "Truncated JPEG marker")
        marker = raw[pos]
        pos += 1
        require(pos+2 <= len(raw), "Truncated JPEG header")
        length = int.from_bytes(raw[pos:pos+2], "big")
        end = pos+length
        require(length >= 2 and end <= len(raw), "Truncated JPEG segment")
        if marker in {0xC0, 0xC1, 0xC2}:
            height, width = struct.unpack(">HH", raw[pos+3:pos+7])
            require(128 <= width <= 8000 and 128 <= height <= 8000, "Unexpected JPEG dimensions")
            dimensions = True
        if marker == 0xDA:
            require(dimensions and raw.endswith(b"\xff\xd9"), "Incomplete JPEG")
            output.extend(raw[start:])
            return bytes(output), "image/jpeg", ".jpg"
        if marker not in {0xE1, 0xED, 0xFE}:  # EXIF/XMP, IPTC and JPEG comments
            output.extend(raw[start:end])
        pos = end
    raise ValueError("Missing JPEG image data")


def fetch(product):
    title = "File:"+product["photoTitle"]
    params = dict(action="query", titles=title, prop="imageinfo", iiprop="url|extmetadata|size|sha1",
                  iiurlwidth=1000, format="json", formatversion=2)
    pages = json.loads(download("https://commons.wikimedia.org/w/api.php?"+urlencode(params)))["query"]["pages"]
    require(len(pages) == 1 and "imageinfo" in pages[0], "Missing exact Commons file: "+title)
    info = pages[0]["imageinfo"][0]
    meta = info["extmetadata"]
    licence = plain(meta["LicenseShortName"]["value"])
    require(licence in ALLOWED, "Unapproved image licence: "+licence)
    author = plain(meta["Artist"]["value"])
    license_url = meta["LicenseUrl"]["value"]
    if license_url.startswith("//"):
        license_url = "https:"+license_url
    require(author and license_url.startswith("https://creativecommons.org/"), "Incomplete free-licence attribution")
    media_url = info.get("thumburl", info["url"])
    original = download(media_url)
    cleaned, mime, extension = remove_metadata(original)
    relative = "assets/"+product["key"]+"-"+sha(cleaned)[:16]+extension
    file = ROOT / relative
    if file.exists():
        require(file.read_bytes() == cleaned, "Unexpected cached image")
    else:
        with file.open("xb") as handle:
            handle.write(cleaned)
    return dict(title=product["photoTitle"], path=relative, mime=mime, size=len(cleaned),
                sha256=sha(cleaned), author=author, license=licence, licenseUrl=license_url,
                sourceUrl=info["descriptionurl"], downloadUrl=media_url, sourceSha1=info["sha1"],
                downloadedSha256=sha(original), reviewed=False,
                changes="Wikimedia thumbnail; EXIF/IPTC/comments or PNG metadata removed")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fetch", action="store_true", help="download the exact file candidates")
    args = parser.parse_args()
    require(args.fetch, "Use --fetch to explicitly acquire the public image files")
    asset_dir = ROOT / "assets"
    asset_dir.mkdir(exist_ok=True)
    manifest_file = asset_dir / "manifest.json"
    records = json.loads(manifest_file.read_bytes()) if manifest_file.exists() else {}
    for product in catalog():
        if product["key"] in records:
            saved = records[product["key"]]
            cached = ROOT/saved["path"]
            require(cached.resolve().parent == asset_dir.resolve(), "Cached asset path leaves this package")
            if saved["title"] == product["photoTitle"] and cached.exists() and sha(cached.read_bytes()) == saved["sha256"]:
                print("Cached "+product["key"])
                continue
        records[product["key"]] = fetch(product)
        manifest_file.write_text(json.dumps(records, ensure_ascii=False, indent=2)+"\n", encoding="utf-8")
        print("Acquired "+product["key"]+"; visual review pending")
        time.sleep(1)
    print("Review each downloaded image for exact model, readable identifiers and suitability before enabling import.")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, KeyError) as error:
        sys.exit(str(error))
