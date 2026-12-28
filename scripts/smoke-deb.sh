#!/usr/bin/env bash
set -euo pipefail

# Install a built .deb and check that it answers as an MCP server and opens its window under Xvfb.
# Installs packages system-wide, so it only runs when CI=true.
# Usage: CI=true bash scripts/smoke-deb.sh <deb>

DEB="${1:?Usage: $0 <deb>}"

if [ "${CI:-}" != "true" ]; then
  echo "ERROR: refusing to run without CI=true: this installs packages system-wide" >&2
  exit 1
fi

if [ ! -f "$DEB" ]; then
  echo "ERROR: Package not found: $DEB" >&2
  exit 1
fi

# apt only treats an argument as a file if it looks like a path
DEB="$(realpath "$DEB")"

SUDO=""
if [ "$(id -u)" -ne 0 ]; then
  SUDO="sudo"
fi

$SUDO apt-get update
$SUDO env DEBIAN_FRONTEND=noninteractive apt-get install -y "$DEB" xvfb x11-utils

# Before there is a display, which the server must not need
python3 "$(dirname "$0")/smoke-mcp.py" /opt/timewgui/bin/TimewGUI

WORK=$(mktemp -d)
APP_LOG="$WORK/app.log"
XVFB_PID=""
APP_PID=""

cleanup() {
  # The app has its own process group, so this also stops what it started
  if [ -n "$APP_PID" ]; then
    kill -- "-$APP_PID" 2>/dev/null || true
    for _ in 1 2 3 4 5; do
      kill -0 -- "-$APP_PID" 2>/dev/null || break
      sleep 1
    done
    kill -KILL -- "-$APP_PID" 2>/dev/null || true
  fi
  if [ -n "$XVFB_PID" ]; then
    kill "$XVFB_PID" 2>/dev/null || true
    wait "$XVFB_PID" 2>/dev/null || true
  fi
  rm -rf "$WORK"
}
trap cleanup EXIT

fail() {
  echo "ERROR: $1" >&2
  echo "--- app log" >&2
  cat "$APP_LOG" >&2
  exit 1
}

# Xvfb picks a free display and writes its number once it accepts connections
Xvfb -displayfd 3 -screen 0 1280x800x24 3> "$WORK/display" > "$WORK/xvfb.log" 2>&1 &
XVFB_PID=$!
for _ in $(seq 1 100); do
  [ -s "$WORK/display" ] && break
  kill -0 "$XVFB_PID" 2>/dev/null || break
  sleep 0.1
done
if [ ! -s "$WORK/display" ]; then
  cat "$WORK/xvfb.log" >&2
  echo "ERROR: Xvfb did not start" >&2
  exit 1
fi
DISPLAY=":$(cat "$WORK/display")"
export DISPLAY

mkdir "$WORK/timewarrior"
TIMEWARRIORDB="$WORK/timewarrior" SKIKO_RENDER_API=SOFTWARE \
  setsid /opt/timewgui/bin/TimewGUI > "$APP_LOG" 2>&1 &
APP_PID=$!

app_running() {
  kill -0 "$APP_PID" 2>/dev/null
}

# The tree also lists windows that were never shown, so ask each one for its state
window_shown() {
  local id
  for id in $(xwininfo -root -tree 2>/dev/null | awk '/"TimewGUI":/ { print $1 }'); do
    xwininfo -id "$id" 2>/dev/null | grep 'Map State: IsViewable' > /dev/null && return 0
  done
  return 1
}

DEADLINE=$((SECONDS + 60))
until window_shown; do
  app_running || fail "the app exited before opening a window"
  [ "$SECONDS" -lt "$DEADLINE" ] || fail "no TimewGUI window after 60 seconds"
  sleep 1
done

sleep 3
app_running || fail "the app exited after opening its window"
# After a crash Compose shows an error dialog, which keeps the process alive
! grep 'Exception in thread' "$APP_LOG" > /dev/null || fail "the app threw an uncaught exception"

echo "OK: TimewGUI opened its window and kept running"
