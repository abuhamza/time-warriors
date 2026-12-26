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
# Built next to the input, so that the final mv replaces it in one step
NEW_DEB=$(mktemp "$DEB.XXXXXX")
trap 'rm -rf "$WORK" "$NEW_DEB"' EXIT

# Extract below $WORK so the package root does not inherit mktemp's 0700 mode
dpkg-deb -R "$DEB" "$WORK/root"

CONTROL="$WORK/root/DEBIAN/control"
if grep -q '^Depends:' "$CONTROL"; then
  sed -i 's/^Depends:.*/&, timewarrior/' "$CONTROL"
else
  echo "Depends: timewarrior" >> "$CONTROL"
fi

dpkg-deb --root-owner-group --build "$WORK/root" "$NEW_DEB"
chmod 0644 "$NEW_DEB"
mv "$NEW_DEB" "$DEB"
