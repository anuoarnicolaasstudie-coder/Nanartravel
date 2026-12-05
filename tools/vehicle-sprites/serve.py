"""Serves the vehicle sprite studio and saves the sprites it exports into the app.

Run from the project root:
  python tools/vehicle-sprites/serve.py                     # interactive studio on http://localhost:8777
  python tools/vehicle-sprites/serve.py --export            # headless batch export of all available models
  python tools/vehicle-sprites/serve.py --export uov_bus    # headless export of specific vehicle ids
"""
import argparse
import http.server
import json
import pathlib
import re
import shutil
import subprocess
import sys
import tempfile
import threading
import urllib.parse

HERE = pathlib.Path(__file__).resolve().parent
OUT = HERE.parent.parent / "app" / "src" / "main" / "res" / "drawable-xxxhdpi"
NAME = re.compile(r"^/save/(vehicle_[a-z0-9_]+)\.png$")
PNG = b"\x89PNG\r\n\x1a\n"
BROWSERS = [
    r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
    r"C:\Program Files\Google\Chrome\Application\chrome.exe",
]
DONE = threading.Event()
SAVED: list[str] = []


class Studio(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=str(HERE), **kwargs)

    def end_headers(self):
        self.send_header("Cache-Control", "no-store")
        super().end_headers()

    def do_POST(self):
        length = int(self.headers.get("Content-Length", 0))
        body = self.rfile.read(length) if 0 < length <= 8_000_000 else b""
        if self.path == "/done":
            SAVED.extend(json.loads(body or "[]"))
            DONE.set()
            self.send_response(200)
            self.end_headers()
            return
        match = NAME.match(self.path)
        if not match or not body.startswith(PNG):
            self.send_error(400, "Expected /save/vehicle_<name>.png with a PNG body")
            return
        OUT.mkdir(parents=True, exist_ok=True)
        target = OUT / f"{match.group(1)}.png"
        target.write_bytes(body)
        self.send_response(200)
        self.end_headers()
        self.wfile.write(f"saved {target.name} ({len(body)} bytes)".encode())


def run_export(only: str, views: str | None) -> int:
    browser = next((b for b in BROWSERS if pathlib.Path(b).exists()), None)
    if not browser:
        print("Error: Edge or Chrome not found for headless export.", file=sys.stderr)
        return 1
    server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Studio)
    port = server.server_address[1]
    threading.Thread(target=server.serve_forever, daemon=True).start()
    params = {"autoexport": "1", **({"only": only} if only else {}), **({"views": views} if views else {})}
    query = urllib.parse.urlencode(params)
    tmp = tempfile.mkdtemp(prefix="vehicle_studio_")
    proc = subprocess.Popen(
        [
            browser, "--headless=new", f"--user-data-dir={tmp}",
            "--no-first-run", "--no-default-browser-check",
            "--use-gl=angle", "--use-angle=swiftshader", "--enable-unsafe-swiftshader",
            f"http://127.0.0.1:{port}/?{query}",
        ],
        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
    )
    try:
        if not DONE.wait(180):
            print("Error: headless export timed out after 180s.", file=sys.stderr)
            return 1
        print(f"Exported {len(SAVED)} sprites to {OUT}: {', '.join(SAVED)}")
        return 0
    finally:
        proc.terminate()
        try:
            proc.wait(timeout=5)
        except subprocess.TimeoutExpired:
            proc.kill()
        server.shutdown()
        server.server_close()
        shutil.rmtree(tmp, ignore_errors=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--export", nargs="?", const="", default=None)
    parser.add_argument("--views", default=None)
    args = parser.parse_args()
    if args.export is not None:
        sys.exit(run_export(args.export, args.views))
    print(f"Vehicle sprite studio on http://localhost:8777, saving into {OUT}")
    http.server.ThreadingHTTPServer(("127.0.0.1", 8777), Studio).serve_forever()
