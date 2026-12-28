#!/usr/bin/env python3
"""Check that a packaged TimewGUI answers as an MCP server over stdin and stdout.

Also that it has all its tools, refuses get_status while AI access is off, and doesn't load the window.
Runs on temporary data, never on the user's own. Doesn't need timew.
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

TOOLS = {
    "get_status", "list_entries", "analyze_time", "list_tasks",
    "start_timer", "stop_timer", "add_entry", "edit_entry", "delete_entry",
    "add_tasks", "update_tasks", "delete_task",
}

CLASS_LOG = "classes.log"
WINDOW_CLASSES = ("androidx.compose.", "org.jetbrains.skiko.", "java.awt.", "com.timewgui.viewmodel.")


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
    env["JAVA_TOOL_OPTIONS"] = " ".join([
        # On Linux, Java takes the home directory from the account, not from HOME
        f'"-Duser.home={home}"',
        # Only Linux knows this one. Elsewhere the server reads the AI access setting of the current user.
        f'"-Djava.util.prefs.userRoot={home}"',
        # Relative to the working directory: -Xlog takes the colon in a Windows path for a separator
        f"-Xlog:class+load:file={CLASS_LOG}:none",
    ])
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
    check_tools(client.request(2, "tools/list", {}))
    check_access_is_off(client.request(3, "tools/call", {"name": "get_status", "arguments": {}}))
    client.close()
    return f"timewgui {info.get('version')} answered after {startup:.2f} s"


def check_tools(result):
    names = {tool["name"] for tool in result.get("tools", [])}
    if names != TOOLS:
        raise SmokeError(f"wrong tools: missing {sorted(TOOLS - names)}, unexpected {sorted(names - TOOLS)}")


def check_access_is_off(result):
    content = result.get("content") or [{}]
    text = content[0].get("text", "")
    if result.get("isError") is not True or not text.startswith("AI access is off"):
        raise SmokeError(f"get_status wasn't refused, although AI access is off by default: {result}\n"
                         "On macOS and Windows this script reads the current user's own setting, so AI access must be off there.")


def check_loaded_classes(log):
    if not log.is_file():
        raise SmokeError("Java didn't log the classes it loaded")
    # Each line is like `java.lang.Object source: jrt:/java.base`
    classes = [line.split(" ", 1)[0] for line in log.read_text(errors="replace").splitlines()]
    if not any(name.startswith("com.timewgui.") for name in classes):
        raise SmokeError(f"the log of {len(classes)} loaded classes has none of TimewGUI")
    unwanted = [name for name in classes if name.startswith(WINDOW_CLASSES)]
    if unwanted:
        raise SmokeError(f"the server loads {len(unwanted)} classes of the window, first {', '.join(unwanted[:5])}")
    return len(classes)


def main():
    if len(sys.argv) != 2:
        sys.exit(f"Usage: {sys.argv[0]} <launcher>")
    launcher = os.path.abspath(sys.argv[1])  # The server gets another working directory
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as directory:
        home = Path(directory)
        with open(home / "stderr.log", "w+b") as log:
            started = time.monotonic()
            process = subprocess.Popen(
                [launcher, "--mcp"],
                stdin=subprocess.PIPE,
                stdout=subprocess.PIPE,
                stderr=log,
                cwd=home,
                env=isolated_environment(home),
            )
            try:
                try:
                    answer = check(process, started)
                finally:
                    process.kill()  # Does nothing if it has ended
                    process.wait()
                loaded = check_loaded_classes(home / CLASS_LOG)
            except SmokeError as error:
                log.seek(0)
                print(f"--- stderr\n{log.read().decode(errors='replace')}", file=sys.stderr)
                sys.exit(f"ERROR: {error}")
    print(f"OK: {answer}, has its {len(TOOLS)} tools, refuses get_status while AI access is off, "
          f"and loads none of the window among {loaded} classes")


if __name__ == "__main__":
    main()
