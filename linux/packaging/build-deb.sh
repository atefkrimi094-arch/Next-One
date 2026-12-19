#!/usr/bin/env bash
# Build a Debian package from the source tree. No root, no debhelper.
#
#   ./packaging/build-deb.sh [output-dir]
#
# Produces blackleg_<version>_all.deb plus SHA256SUMS.txt.

set -euo pipefail

here=$(cd "$(dirname "$0")" && pwd)
src=$(cd "$here/.." && pwd)
out=${1:-$src/dist}
version=$(cd "$src" && python3 -c "from blackleg import __version__; print(__version__)")

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

pkg=$work/blackleg
lib=$pkg/usr/lib/python3/dist-packages/blackleg

install -d "$pkg/DEBIAN" "$pkg/usr/bin" "$lib" \
           "$pkg/usr/share/doc/blackleg" "$pkg/usr/share/man/man1"

install -m 0644 "$src"/blackleg/*.py "$lib/"
install -d "$lib/data"
install -m 0644 "$src"/blackleg/data/*.json "$lib/data/"

install -m 0644 "$src/README.md" "$pkg/usr/share/doc/blackleg/README.md"
install -m 0644 "$here/debian/copyright" "$pkg/usr/share/doc/blackleg/copyright"
sed -e "s/@VERSION@/$version/" "$here/debian/blackleg.1" | gzip -9n > "$pkg/usr/share/man/man1/blackleg.1.gz"
chmod 0644 "$pkg/usr/share/man/man1/blackleg.1.gz"

cat > "$pkg/usr/bin/blackleg" <<'LAUNCHER'
#!/usr/bin/env python3
import sys

# Debian's interpreter has this on sys.path already; other builds (pyenv,
# /usr/local) do not, and the package would be invisible there.
sys.path.append("/usr/lib/python3/dist-packages")

from blackleg.cli import main

if __name__ == "__main__":
    sys.exit(main())
LAUNCHER
chmod 0755 "$pkg/usr/bin/blackleg"

size=$(du -sk --exclude=DEBIAN "$pkg" | cut -f1)
sed -e "s/@VERSION@/$version/" -e "s/@SIZE@/$size/" "$here/debian/control.in" > "$pkg/DEBIAN/control"
chmod 0644 "$pkg/DEBIAN/control"

mkdir -p "$out"
target="$out/blackleg_${version}_all.deb"
dpkg-deb --root-owner-group -Zgzip -z9 --build "$pkg" "$target" >/dev/null

cd "$out"
sha256sum "$(basename "$target")" > SHA256SUMS.txt

printf 'built %s\n' "$target"
dpkg-deb --info "$target" | sed -n '1,12p'
