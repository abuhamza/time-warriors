#!/usr/bin/env bash
set -euo pipefail

# Finish a built .deb in place: add what jpackage leaves out.
# - Depends: timewarrior
# - Recommends: libxss1, which idle detection on X11 loads while running, so jpackage can't see it
# - The menu directories. Its postinst runs xdg-desktop-menu, which fails, and the whole install
#   with it, on a system without a desktop (WSL, minimal installs) where they do not exist.
# Safe to run twice: a package that already depends on timewarrior is left untouched.
# Usage: bash scripts/finish-deb.sh <deb>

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

sed -i '/^Package:/a Recommends: libxss1' "$CONTROL"

mkdir -p "$WORK/root/usr/share/applications" "$WORK/root/usr/share/desktop-directories"

dpkg-deb --root-owner-group --build "$WORK/root" "$NEW_DEB"
chmod 0644 "$NEW_DEB"
mv "$NEW_DEB" "$DEB"
