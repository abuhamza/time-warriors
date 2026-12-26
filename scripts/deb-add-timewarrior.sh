#!/usr/bin/env bash
set -euo pipefail

# Add timewarrior to the Depends of a built .deb, in place.
# Safe to run twice: a package that already depends on it is left untouched.
# Usage: bash scripts/deb-add-timewarrior.sh <deb>

DEB="${1:?Usage: $0 <deb>}"

DEPENDS="$(dpkg-deb -f "$DEB" Depends)"
if grep -qE '(^|[,|])[[:space:]]*timewarrior([[:space:],|(:]|$)' <<< "$DEPENDS"; then
  echo "$DEB already depends on timewarrior"
  exit 0
fi

WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

# Extract below $WORK so the package root does not inherit mktemp's 0700 mode
dpkg-deb -R "$DEB" "$WORK/root"

CONTROL="$WORK/root/DEBIAN/control"
if grep -q '^Depends:' "$CONTROL"; then
  sed -i 's/^Depends:.*/&, timewarrior/' "$CONTROL"
else
  echo "Depends: timewarrior" >> "$CONTROL"
fi

dpkg-deb --root-owner-group --build "$WORK/root" "$DEB"
