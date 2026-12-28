"""Turns AI access on and off while one packaged server runs. Only for CI runners: it changes the current user's setting."""
import importlib.util, os, subprocess, sys, tempfile, time
from pathlib import Path

assert os.environ.get("CI") == "true"
spec = importlib.util.spec_from_file_location("smoke", "scripts/smoke-mcp.py")
smoke = importlib.util.module_from_spec(spec)
spec.loader.exec_module(smoke)


def switch(on):
    subprocess.run(["java", ".github/trial/Switch.java", str(on).lower()], check=True)


def answer(client, number):
    result = client.request(number, "tools/call", {"name": "get_status", "arguments": {}})
    return result.get("isError"), result["content"][0]["text"]


with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as directory:
    Path(directory, "timewarrior.cfg").touch()
    env = {**os.environ, "TIMEWARRIORDB": directory}
    process = subprocess.Popen([os.path.abspath(sys.argv[1]), "--mcp"], stdin=subprocess.PIPE, stdout=subprocess.PIPE, env=env)
    try:
        client = smoke.Client(process)
        client.request(1, "initialize", {"protocolVersion": "2025-06-18", "capabilities": {},
                                         "clientInfo": {"name": "trial", "version": "1"}})
        client.send({"method": "notifications/initialized"})
        failed = False
        for number, on in enumerate([None, True, False, True, False], start=2):
            if on is not None:
                switch(on)
            time.sleep(1)
            error, text = answer(client, number)
            refused = text.startswith("AI access is off")
            right = refused != bool(on)
            failed |= not right
            print(f"{'ok   ' if right else 'WRONG'} switch={on} isError={error} {text[:160]!r}", flush=True)
        client.close()
        sys.exit(failed)
    finally:
        process.kill()
