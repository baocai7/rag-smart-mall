"""Offline regression checks. No image download, object-store upload or database connection."""
from contextlib import redirect_stdout
from io import StringIO
import json
from pathlib import Path
import struct
from types import SimpleNamespace
import tempfile
import unittest
from unittest.mock import patch
import zlib

import bundle
import fetch_photos
import import_bundle


def target():
    value = json.loads((bundle.ROOT/"target.example.json").read_bytes())
    value.update(database="smart_mall_dev", mysqlContainer="test-mysql", mysqlUser="test_user")
    return value


def image_fixture(products):
    return {p["key"]: dict(title=p["photoTitle"], path="assets/fixture.png", mime="image/png",
                          sha256="ab"*32, size=512, author="Test Author", license="CC0",
                          licenseUrl="https://creativecommons.org/publicdomain/zero/1.0/",
                          sourceUrl="https://commons.wikimedia.org/wiki/File:Fixture.png", reviewed=True)
            for p in products}


class ImportTests(unittest.TestCase):
    def test_catalog_has_complete_configuration_rows(self):
        products = bundle.catalog()
        self.assertEqual((len(products), sum(len(p["skus"]) for p in products)), (15, 34))
        mi14 = next(p for p in products if p["key"] == "MI14")
        self.assertEqual(mi14["skus"][0]["configuration"], "标准版 8GB+256GB")
        self.assertEqual(mi14["skus"][0]["salePrice"], "3999.00")
        self.assertTrue(all("毕设演示" in p["title"] for p in products))

    def test_missing_photos_stop_before_credentials_or_mutations(self):
        with patch("builtins.input") as prompt, patch.object(import_bundle.getpass, "getpass") as secret, \
             patch.object(import_bundle, "mysql") as database, patch.object(import_bundle, "upload_photos") as upload:
            with self.assertRaisesRegex(ValueError, "Photos have not"):
                import_bundle.apply(target())
            prompt.assert_not_called()
            secret.assert_not_called()
            database.assert_not_called()
            upload.assert_not_called()

    def test_target_and_publication_guards(self):
        for field, value in (("environment", "prod"), ("database", "smart_prod"), ("actorId", True),
                             ("mysqlContainer", "mysql;echo fail"), ("publish", "false")):
            config = target()
            config[field] = value
            with self.assertRaises(ValueError):
                bundle.check_target(config)
        config = target()
        config["publish"] = True
        with self.assertRaisesRegex(ValueError, "authorization"):
            bundle.check_target(config)
        for endpoint in ("http://example.com:9000", "http://user:secret@127.0.0.1:9000", "http://localhost:9000"):
            with self.assertRaises(ValueError):
                import_bundle.local_endpoint(endpoint)

    def test_sql_is_transactional_insert_only_and_draft_by_default(self):
        products = bundle.catalog()
        statement = bundle.sql_seed(products, image_fixture(products), target())
        self.assertLess(statement.index("START TRANSACTION"), statement.index("INSERT INTO"))
        self.assertGreater(statement.index("COMMIT"), statement.rindex("INSERT INTO"))
        self.assertNotRegex(statement, r"\b(UPDATE|DELETE|DROP|ALTER|TRUNCATE|REPLACE)\b")
        self.assertEqual(statement.count("INSERT INTO mall_sku ("), 34)
        self.assertEqual(statement.count("INSERT INTO mall_inventory ("), 34)
        self.assertEqual(statement.count("INSERT INTO mall_product_media ("), 15)
        self.assertNotIn("INSERT INTO ops_outbox_event", statement)
        self.assertIn("NOT EXISTS(SELECT 1 FROM mall_inventory WHERE id=", statement)
        self.assertIn("u.deleted_at IS NULL", statement)
        config = target()
        config.update(publish=True, indexingAuthorized=True)
        published = bundle.sql_seed(products, image_fixture(products), config)
        self.assertEqual(published.count("INSERT INTO ops_outbox_event ("), 15)

    def test_png_metadata_is_removed_and_pixel_stream_preserved(self):
        def chunk(tag, data):
            return struct.pack(">I", len(data))+tag+data+struct.pack(">I", zlib.crc32(tag+data)&0xffffffff)
        pixels = zlib.compress((b"\0"+b"\x80"*128)*128)
        raw = b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR", struct.pack(">IIBBBBB",128,128,8,0,0,0,0))
        raw += chunk(b"tEXt", b"Private\0remove-this-metadata")+chunk(b"eXIf", b"location metadata")
        raw += chunk(b"IDAT", pixels)+chunk(b"IEND", b"")
        clean, mime, extension = fetch_photos.remove_metadata(raw)
        self.assertEqual((mime, extension), ("image/png", ".png"))
        self.assertNotIn(b"remove-this-metadata", clean)
        self.assertNotIn(b"location metadata", clean)
        self.assertIn(pixels, clean)
        with self.assertRaises(ValueError):
            fetch_photos.remove_metadata(raw[:-2])

    def test_html_credit_is_plain_text(self):
        self.assertEqual(fetch_photos.plain('<a href="https://example.com">Test &amp; Author</a>'), "Test & Author")

    def test_database_password_is_not_a_process_argument_or_error(self):
        folder = Path(tempfile.mkdtemp(prefix="ecommerce-import-tests-", dir="/private/tmp"))
        with patch.object(import_bundle, "ROOT", folder), \
             patch.object(import_bundle.subprocess, "run", return_value=SimpleNamespace(returncode=0, stdout="OK")) as child:
            self.assertEqual(import_bundle.mysql(target(), "synthetic-test-secret", "SELECT 1;"), "OK")
            command = child.call_args.args[0]
            self.assertNotIn("synthetic-test-secret", " ".join(command))
            self.assertEqual(child.call_args.kwargs["env"]["MYSQL_PWD"], "synthetic-test-secret")
            self.assertIn("unix:///var/run/docker.sock", command)

    def test_default_entry_point_only_reports_readiness(self):
        with patch("sys.argv", ["import_bundle.py"]), patch.object(import_bundle, "apply") as apply, \
             redirect_stdout(StringIO()) as output:
            import_bundle.main()
        apply.assert_not_called()
        report = json.loads(output.getvalue())
        self.assertFalse(report["readyForApply"])
        self.assertEqual(len(report["missingPhotos"]), 15)


if __name__ == "__main__":
    unittest.main()
