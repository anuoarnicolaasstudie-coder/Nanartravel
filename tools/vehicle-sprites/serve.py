"""Serves the vehicle sprite studio and saves the sprites it exports into the app.

Run from the project root:  python tools/vehicle-sprites/serve.py   (then open http://localhost:8777)
GET serves this folder (index.html, studio.js, models/). POST /save/<name>.png writes the PNG body to
app/src/main/res/drawable-xxxhdpi/<name>.png. Only names like vehicle_ns_ic_hero are accepted.
"""
import http.server
import pathlib
import re

HERE = pathlib.Path(__file__).resolve().parent
OUT = HERE.parent.parent / "app" / "src" / "main" / "res" / "drawable-xxxhdpi"
NAME = re.compile(r"^/save/(vehicle_[a-z0-9_]+)\.png$")
PNG = b"\x89PNG\r\n\x1a\n"


class Studio(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=str(HERE), **kwargs)

    def end_headers(self):
        self.send_header("Cache-Control", "no-store")
        super().end_headers()

    def do_POST(self):
        match = NAME.match(self.path)
        length = int(self.headers.get("Content-Length", 0))
        body = self.rfile.read(length) if 0 < length <= 8_000_000 else b""
        if not match or not body.startswith(PNG):
            self.send_error(400, "Expected /save/vehicle_<name>.png with a PNG body")
            return
        OUT.mkdir(parents=True, exist_ok=True)
        target = OUT / f"{match.group(1)}.png"
        target.write_bytes(body)
        self.send_response(200)
        self.end_headers()
        self.wfile.write(f"saved {target.name} ({len(body)} bytes)".encode())


if __name__ == "__main__":
    print(f"Vehicle sprite studio on http://localhost:8777, saving into {OUT}")
    http.server.ThreadingHTTPServer(("127.0.0.1", 8777), Studio).serve_forever()
