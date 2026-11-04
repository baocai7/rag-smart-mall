#!/bin/sh
set -eu
package_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
exec python3 -B "$package_dir/import_bundle.py" --apply
