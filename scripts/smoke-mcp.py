#!/usr/bin/env python3
"""Check that a packaged TimewGUI answers as an MCP server over stdin and stdout.

Runs on temporary data, never on the user's own.
Usage: python3 scripts/smoke-mcp.py <launcher>
"""

import json
import os
import queue
import subprocess
import sys
import tempfile
import threading
import time
from pathlib import Path

ANSWER_SECONDS = 30
EXIT_SECONDS = 10


class SmokeError(Exception):
    pass


def isolated_environment(home):
    database = home / "timewarrior"
    database.mkdir()
    (database / "timewarrior.cfg").touch()
    env = dict(os.environ)
    env.pop("DISPLAY", None)
    env.pop("WAYLAND_DISPLAY", None)
    env["HOME"] = env["USERPROFILE"] = str(home)
    env["TIMEWARRIORDB"] = str(database)
    # On Linux, Java takes the home directory from the account, not from HOME
    env["JAVA_TOOL_OPTIONS"] = f'"-Duser.home={home}" "-Djava.util.prefs.userRoot={home}"'
    return env


def parse(line):
    try:
        message = json.loads(line.decode("utf-8"))
    except ValueError:
        message = None
    if not isinstance(message, dict) or message.get("jsonrpc") != "2.0":
        raise SmokeError(f"stdout has a line that isn't JSON-RPC: {line!r}")
    return message


class Client:
    def __init__(self, process):
        self.process = process
        self.lines = queue.Queue()
        self.reader = threading.Thread(target=self._read, daemon=True)
        self.reader.start()

    def _read(self):
        for line in self.process.stdout:
            self.lines.put(line)
        self.lines.put(None)

    def _next_message(self, deadline, waiting_for):
        try:
            line = self.lines.get(timeout=max(0, deadline - time.monotonic()))
        except queue.Empty:
            raise SmokeError(f"{waiting_for} took too long") from None
        return None if line is None else parse(line)

    def send(self, message):
        try:
            self.process.stdin.write(json.dumps({"jsonrpc": "2.0", **message}).encode() + b"\n")
            self.process.stdin.flush()
        except OSError as error:
            raise SmokeError(f"the server doesn't read stdin: {error}") from None

    def request(self, request_id, method, params):
        self.send({"id": request_id, "method": method, "params": params})
        deadline = time.monotonic() + ANSWER_SECONDS
        while True:
            message = self._next_message(deadline, f"the answer to {method}")
            if message is None:
                raise SmokeError(f"stdout closed before the answer to {method}")
            if message.get("id") == request_id:
                if "result" not in message:
                    raise SmokeError(f"{method} failed: {message}")
                return message["result"]

    def close(self):
        self.process.stdin.close()
        deadline = time.monotonic() + EXIT_SECONDS
        while self._next_message(deadline, "closing stdout") is not None:
            pass
        try:
            code = self.process.wait(timeout=max(0, deadline - time.monotonic()))
        except subprocess.TimeoutExpired:
            raise SmokeError(f"still running {EXIT_SECONDS} seconds after stdin closed") from None
        if code != 0:
            raise SmokeError(f"exit code {code}")


def check(process, started):
    client = Client(process)
    server = client.request(1, "initialize", {
        "protocolVersion": "2025-06-18",
        "capabilities": {},
        "clientInfo": {"name": "smoke-mcp", "version": "1"},
    })
    startup = time.monotonic() - started
    info = server.get("serverInfo", {})
    if info.get("name") != "timewgui":
        raise SmokeError(f"unexpected serverInfo: {info}")
    client.send({"method": "notifications/initialized"})
    tools = client.request(2, "tools/list", {}).get("tools")
    if not tools:
        raise SmokeError("the tool list is missing")
    client.close()
    names = ", ".join(tool["name"] for tool in tools)
    print(f"OK: timewgui {info.get('version')} answered after {startup:.2f} s, tools: {names}")


def main():
    if len(sys.argv) != 2:
        sys.exit(f"Usage: {sys.argv[0]} <launcher>")
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as directory:
        home = Path(directory)
        with open(home / "stderr.log", "w+b") as log:
            started = time.monotonic()
            process = subprocess.Popen(
                [sys.argv[1], "--mcp"],
                stdin=subprocess.PIPE,
                stdout=subprocess.PIPE,
                stderr=log,
                env=isolated_environment(home),
            )
            try:
                check(process, started)
            except SmokeError as error:
                process.kill()
                process.wait()
                log.seek(0)
                print(f"--- stderr\n{log.read().decode(errors='replace')}", file=sys.stderr)
                sys.exit(f"ERROR: {error}")


if __name__ == "__main__":
    main()
