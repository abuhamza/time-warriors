#!/usr/bin/env python3
"""Runs TimewGUI on a virtual display with its own data, and clicks, types and takes screenshots there.

See SKILL.md beside this file, or run it with --help. Never touches the user's timew data, settings or desktop.
"""
import argparse
import datetime as dt
import hashlib
import json
import os
import shutil
import signal
import socket
import subprocess
import sys
import tempfile
import time
from pathlib import Path
from xml.etree import ElementTree
from xml.sax.saxutils import quoteattr

SKILL = Path(__file__).resolve().parent
UNIT = SKILL.parents[2]
RUN = UNIT / ".dev" / "driver"  # ignored by git, separate for every worktree, and not deleted by `make clean`
STATE = RUN / "state.json"
LOG = RUN / "app.log"
# Not in RUN: the path of a Unix socket may only have 108 characters
SOCKET = Path(tempfile.gettempdir()) / f"timewgui-{os.getuid()}-{hashlib.sha256(str(UNIT).encode()).hexdigest()[:10]}.sock"
NO_NAME = {"unknown", "panel", "root pane", "layered pane", "groupbox", "scroll bar", "scroll pane"}


def fail(text):
    sys.exit(f"driver: {text}")


# --- Start and stop ---------------------------------------------------------------------------------------------------

def java_home():
    home = os.environ.get("JAVA_HOME") or "/usr/lib/jvm/java-21-openjdk-amd64"
    if not Path(home, "bin", "javac").exists():
        fail(f"no JDK in {home}; install openjdk-21-jdk or set JAVA_HOME")
    return home


def app_env(display=None, lang="C.UTF-8"):
    """Only what the app needs, so that it can't reach the user's desktop, D-Bus session or timew data."""
    home = RUN / "home"
    env = {
        "PATH": os.environ["PATH"],
        "LANG": lang,
        "HOME": str(home),
        "XDG_CONFIG_HOME": str(home / ".config"),
        "XDG_SESSION_TYPE": "x11",
        "DBUS_SESSION_BUS_ADDRESS": "disabled:",
        "TIMEWARRIORDB": str(RUN / "timew"),
    }
    if "TZ" in os.environ:
        env["TZ"] = os.environ["TZ"]
    if display:
        env["DISPLAY"] = display
    return env


def load_state():
    try:
        return json.loads(STATE.read_text())
    except FileNotFoundError:
        fail("the app is not running; use: driver.py start")


def is_ours(pid, word):
    """Whether the process is still the one we started, as its number may be used again."""
    try:
        return word in Path(f"/proc/{pid}/cmdline").read_bytes().decode(errors="replace")
    except (FileNotFoundError, ProcessLookupError):
        return False


def stop(_=None):
    if not STATE.exists():
        return
    state = json.loads(STATE.read_text())
    for pid, word in ((state["app"], str(SOCKET)), (state["xvfb"], "Xvfb")):
        if not is_ours(pid, word):
            continue
        os.kill(pid, signal.SIGTERM)
        deadline = time.time() + 5
        while is_ours(pid, word):
            if time.time() > deadline:
                os.kill(pid, signal.SIGKILL)
                break
            time.sleep(0.05)
    SOCKET.unlink(missing_ok=True)
    STATE.unlink()


PREFS = RUN / "prefs" / ".java" / ".userPrefs" / "com" / "timewgui" / "viewmodel" / "prefs.xml"


def read_prefs():
    if not PREFS.exists():
        return {}
    return {e.get("key"): e.get("value") for e in ElementTree.parse(PREFS).iter("entry")}


def write_prefs(prefs):
    PREFS.parent.mkdir(parents=True, exist_ok=True)
    entries = "".join(f"<entry key={quoteattr(k)} value={quoteattr(v)}/>" for k, v in prefs.items())
    PREFS.write_text(
        '<?xml version="1.0" encoding="UTF-8" standalone="no"?>'
        '<!DOCTYPE map SYSTEM "http://java.sun.com/dtd/preferences.dtd">'
        f'<map MAP_XML_VERSION="1.0">{entries}</map>'
    )


def seed():
    """The last two weeks of work, and as much of today as is over."""
    now = dt.datetime.now().replace(second=0, microsecond=0)
    plan = [("09:00", "10:30", ["website", "review"]), ("10:30", "12:00", ["api", "coding"]),
            ("13:00", "15:45", ["website", "design"]), ("16:00", "17:15", ["meeting"])]
    for days_ago in range(13, -1, -1):
        day = now.date() - dt.timedelta(days=days_ago)
        if day.weekday() >= 5 and days_ago:
            continue
        for start, end, tags in plan:
            start, end = (dt.datetime.combine(day, dt.time.fromisoformat(t)) for t in (start, end))
            if end < now:
                timew(["track", start.isoformat(), "-", end.isoformat(), *tags])


def start(args):
    missing = [tool for tool in ("Xvfb", "xdotool", "timew") if not shutil.which(tool)]
    if missing:
        fail(f"not installed: {', '.join(missing)}; see Prerequisites in SKILL.md")
    stop()
    home = java_home()
    done = subprocess.run(
        ["./gradlew", "-q", "--console=plain", "-I", str(SKILL / "classpath.init.gradle"), "printRuntimeClasspath"],
        cwd=UNIT, env={**os.environ, "JAVA_HOME": home}, capture_output=True, text=True,
    )
    classpath = next((l[len("CLASSPATH="):] for l in done.stdout.splitlines() if l.startswith("CLASSPATH=")), None)
    if done.returncode or not classpath:
        fail(f"the build failed\n{done.stdout}{done.stderr}")

    if not args.keep:
        for name in ("home", "timew", "prefs"):  # the screenshots stay, to compare before and after
            shutil.rmtree(RUN / name, ignore_errors=True)
    for name in ("home", "timew/data", "shots"):
        (RUN / name).mkdir(parents=True, exist_ok=True)
    (RUN / "timew" / "timewarrior.cfg").touch()

    # A copy of our own classes: a build beside the running app would otherwise pull them away from it
    shutil.rmtree(RUN / "classes", ignore_errors=True)
    entries = []
    for i, entry in enumerate(classpath.split(os.pathsep)):
        if Path(entry).is_dir():
            shutil.copytree(entry, RUN / "classes" / str(i))
            entry = str(RUN / "classes" / str(i))
        entries.append(entry)

    prefs = read_prefs()
    if not prefs:
        # Fixed, as the app would otherwise ask the desktop whether it is dark, and find nobody at the keyboard
        prefs = {"dark_mode": str(args.dark).lower(), "theme": args.theme, "idle_detection_enabled": "false"}
        if args.seed:
            seed()
    # The window takes its size from the settings, and there is no window manager to fit it to the display
    width, height = args.size
    prefs.update(window_width=str(width), window_height=str(height))
    prefs.update(args.pref)
    write_prefs(prefs)

    read, write = os.pipe()
    xvfb = subprocess.Popen(
        ["Xvfb", "-displayfd", str(write), "-screen", "0", f"{width}x{height}x24", "-nolisten", "tcp"],
        pass_fds=[write], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, start_new_session=True,
    )
    os.close(write)
    with os.fdopen(read) as pipe:
        display = ":" + pipe.readline().strip()
    if display == ":":
        fail("Xvfb didn't start")

    SOCKET.unlink(missing_ok=True)
    with LOG.open("w") as log:
        app = subprocess.Popen(
            [f"{home}/bin/java", f"-Duser.home={RUN / 'home'}", f"-Djava.util.prefs.userRoot={RUN / 'prefs'}",
             *(["-Djpackage.app-path=/opt/timewgui/bin/TimewGUI"] if args.installed else []),
             "-cp", os.pathsep.join(entries), str(SKILL / "Harness.java"), str(SOCKET)],
            cwd=RUN, env=app_env(display, args.lang), stdin=subprocess.DEVNULL, stdout=log, stderr=log, start_new_session=True,
        )
    STATE.write_text(json.dumps({"app": app.pid, "xvfb": xvfb.pid, "display": display, "size": [width, height]}))

    try:
        show_window(app)
    except BaseException:
        stop()
        raise
    print(f"running on display {display}, log: {LOG}")


def show_window(app):
    deadline = time.time() + 60
    while time.time() < deadline:
        if app.poll() is not None:
            fail(f"the app ended with code {app.returncode}\n{LOG.read_text()[-3000:]}")
        if SOCKET.exists() and any(n["role"] == "page tab" for n in nodes()):
            break
        time.sleep(0.2)
    else:
        fail(f"no window after 60 s, see {LOG}")
    # There is no window manager that would place the window or give it the focus
    window = xdotool("search", "--onlyvisible", "--name", "^TimewGUI$").split()[0]
    xdotool("windowmove", window, "0", "0", "windowfocus", window)
    # Out of the way: in the middle, where it starts, it would open a tooltip on the timeline
    xdotool("mousemove", *map(str, load_state()["size"]))
    wait_until(lambda: any(n["role"] == "frame" and n["box"][:2] == [0, 0] for n in nodes()), 10, "the window at 0,0")
    settle()


# --- Look -------------------------------------------------------------------------------------------------------------

def ask(request):
    state = load_state()
    with socket.socket(socket.AF_UNIX) as s:
        s.settimeout(20)
        try:
            s.connect(str(SOCKET))
        except OSError as e:
            if is_ours(state["app"], str(SOCKET)):
                fail(f"the app doesn't answer ({e})")
            fail(f"the app has ended, see {LOG}\n{LOG.read_text()[-2000:]}")
        s.sendall(request.encode())
        s.shutdown(socket.SHUT_WR)
        answer = b"".join(iter(lambda: s.recv(65536), b"")).decode()
    if answer.startswith("ERROR "):
        fail(answer)
    return answer


def nodes():
    found = [json.loads(line) for line in ask("tree").splitlines()]
    dx = dy = 0
    for n in found:
        if n["depth"] == 0:
            dx, dy = (0, 0) if n["name"] == "TimewGUI" else misplaced(n)
        if "box" in n:
            n["box"][0] += dx
            n["box"][1] += dy
    return found


def misplaced(window):
    """How far a second window, such as the idle dialog, is from where Java thinks: no window manager tells it."""
    try:
        lines = xdotool("search", "--onlyvisible", "--name", f"^{window['name']}$", "getwindowgeometry", "--shell")
    except subprocess.CalledProcessError:
        return 0, 0  # Just closed
    place = dict(line.split("=") for line in lines.split())
    return int(place["X"]) - window["box"][0], int(place["Y"]) - window["box"][1]


def describe(n):
    flags = [s for s in ("selected", "checked", "focused", "expanded") if s in n["states"].split(",")]
    if "enabled" not in n["states"].split(","):
        flags.append("disabled")
    if off_screen(n):
        flags.append("off-screen")
    value = f" value={n['value']!r}" if n["value"] is not None else ""
    return f"{n['role']} {n['name']!r}{value} {n.get('box')} {' '.join(flags)}".rstrip()


def tree(args):
    for n in nodes():
        if (n["role"] in NO_NAME | {"label"} and not n["name"]) or (args.filter and args.filter.lower() not in describe(n).lower()):
            continue
        print(describe(n))


def shot(args):
    settle()
    path = Path(args.name).resolve() if "/" in args.name else RUN / "shots" / f"{args.name}.png"
    ask(f"shot {path}")
    print(path)


def settle():
    """Until two looks in a row are the same, but not for long: a running timer changes all the time."""
    last = None
    for _ in range(10):
        now = ask("tree")
        if now == last:
            return
        last = now
        time.sleep(0.15)


def wait_until(check, seconds, what):
    deadline = time.time() + seconds
    while True:
        found = check()
        if found:
            return found
        if time.time() > deadline:
            fail(f"waited {seconds} s for {what}")
        time.sleep(0.15)


def wait(args):
    def check():
        return any(args.text.lower() in f"{n['name']} {n['value']}".lower() for n in nodes()) != args.gone
    wait_until(check, args.timeout, f"{args.text!r}{' to go' if args.gone else ''}")


# --- Act --------------------------------------------------------------------------------------------------------------

def xdotool(*args):
    env = {**os.environ, "DISPLAY": load_state()["display"]}
    return subprocess.run(["xdotool", *args], env=env, check=True, capture_output=True, text=True).stdout


def find(name, role, nth):
    def matches():
        found = [n for n in nodes() if n.get("box") and (not role or n["role"] == role)]
        exact = [n for n in found if n["name"] == name]
        return exact or [n for n in found if name.lower() in (n["name"] or "").lower()]
    found = wait_until(matches, 5, f"{role or 'something'} named {name!r}; rows further down a list are only there after scrolling")
    if nth is None and len(found) > 1:
        # A label inside of a button often has the same name, and a page has that of its entry in the sidebar
        usable = [n for n in found if n["role"] not in ("label", "unknown")]
        if len(usable) != 1:
            fail(f"{len(found)} match {name!r}; add --role or --nth\n" + "\n".join(f"{i}: {describe(n)}" for i, n in enumerate(found)))
        found = usable
    if (nth or 0) >= len(found):
        fail(f"only {len(found)} match {name!r}")
    return found[nth or 0]


def middle(n):
    left, top, w, h = n["box"]
    return left + w // 2, top + h // 2


def off_screen(n):
    """What is scrolled away keeps its place in the tree, but has no size."""
    return "box" not in n or 0 in n["box"][2:]


def into_view(args):
    """Finds something and, if need be, scrolls to it with the mouse over the middle of the page or dialog."""
    width, height = load_state()["size"]
    for _ in range(60):
        n = find(args.name, args.role, args.nth)
        if not off_screen(n):
            return n
        wheel("4" if n["box"][1] < height // 2 else "5", 1, width // 2, height // 2)
        settle()
    fail(f"can't scroll to {describe(n)}")


def wheel(button, times, x, y):
    xdotool("mousemove", str(x), str(y))
    xdotool("click", "--repeat", str(times), "--delay", "30", button)
    time.sleep(0.1)


def click(args):
    if args.at:
        x, y = args.at
    else:
        if not args.name:
            fail("click needs a name or --at X Y")
        x, y = middle(into_view(args))
    xdotool("mousemove", str(x), str(y))
    time.sleep(0.05)
    xdotool("click", *(["--repeat", "2", "--delay", "80"] if args.double else []), "1")
    time.sleep(0.2)
    settle()


def drag(args):
    x1, y1, x2, y2 = args.points
    xdotool("mousemove", str(x1), str(y1), "mousedown", "1")
    for i in range(1, 11):
        xdotool("mousemove", str(x1 + (x2 - x1) * i // 10), str(y1 + (y2 - y1) * i // 10))
        time.sleep(0.03)
    xdotool("mouseup", "1")
    time.sleep(0.2)
    settle()


def type_text(args):
    if args.text.isascii():
        xdotool("type", "--delay", "15", "--", args.text)
    else:
        # xdotool maps such characters to a spare key for a moment, and Java misses some of them
        ask(f"clip {args.text}")
        xdotool("key", "ctrl+v")
    time.sleep(0.2)
    settle()


def key(args):
    xdotool("key", "--delay", "40", *args.keys)
    time.sleep(0.2)
    settle()


def scroll(args):
    width, height = load_state()["size"]
    x, y = args.at or (width // 2, height // 2)
    wheel("5" if args.steps > 0 else "4", abs(args.steps), x, y)
    settle()


def timew(words):
    done = subprocess.run(["timew", *words], env=app_env(), stdin=subprocess.DEVNULL, capture_output=True, text=True)
    if done.returncode:
        fail(f"timew {' '.join(words)}\n{done.stdout}{done.stderr}")
    return done.stdout


def size(text):
    width, height = map(int, text.split("x"))  # argparse turns a ValueError into a usage message
    return width, height


def pref(text):
    key, value = text.split("=", 1)
    return key, value


def main():
    # Before argparse, which would take the options of timew for its own
    if sys.argv[1:2] == ["timew"]:
        load_state()
        print(timew(sys.argv[2:]), end="")
        return

    parser = argparse.ArgumentParser(description="Drives TimewGUI on a virtual display.")
    commands = parser.add_subparsers(required=True, metavar="command")

    def command(name, run, text):
        sub = commands.add_parser(name, help=text)
        sub.set_defaults(run=run)
        return sub

    p = command("start", start, "build and start with fresh data; stops the one that runs")
    p.add_argument("--seed", action="store_true", help="two weeks of sample intervals")
    p.add_argument("--keep", action="store_true", help="keep data and settings of the last run, except for --size and --pref")
    p.add_argument("--dark", action="store_true")
    p.add_argument("--installed", action="store_true", help="behave like an installed app, for the setup of AI apps in Settings")
    p.add_argument("--theme", default="tide", choices=["tide", "savanna", "granite"])
    p.add_argument("--lang", default="C.UTF-8", help="the system's language, one of `locale -a` such as de_DE.UTF-8")
    p.add_argument("--size", type=size, default="1200x800", help="WIDTHxHEIGHT of the window")
    p.add_argument("--pref", type=pref, action="append", default=[], metavar="KEY=VALUE", help="a setting, see PREF_* in AppState.kt")
    command("stop", stop, "end the app and its display")
    command("tree", tree, "what is on the screen: role, name, [x, y, width, height]").add_argument("filter", nargs="?")
    command("shot", shot, "screenshot; prints the path").add_argument("name", nargs="?", default="latest")
    p = command("click", click, "click something by its name")
    p.add_argument("name", nargs="?")
    p.add_argument("--role")
    p.add_argument("--nth", type=int)
    p.add_argument("--at", type=int, nargs=2, metavar=("X", "Y"))
    p.add_argument("--double", action="store_true")
    p = command("drag", drag, "drag with the mouse, as on the timeline")
    p.add_argument("points", type=int, nargs=4, metavar=("X1", "Y1", "X2", "Y2"))
    command("type", type_text, "type into the focused field").add_argument("text")
    command("key", key, "press keys, such as Tab or ctrl+a").add_argument("keys", nargs="+")
    p = command("scroll", scroll, "scroll down, or up with a negative number")
    p.add_argument("steps", type=int)
    p.add_argument("--at", type=int, nargs=2, metavar=("X", "Y"))
    p = command("wait", wait, "until a text is there")
    p.add_argument("text")
    p.add_argument("--gone", action="store_true")
    p.add_argument("--timeout", type=float, default=10)
    commands.add_parser("timew", help="run timew on the app's data")

    args = parser.parse_args()
    args.run(args)


if __name__ == "__main__":
    main()
