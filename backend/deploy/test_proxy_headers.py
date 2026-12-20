"""Exercise the deployment Caddyfile against a local echo upstream."""
import http.client
import json
import os
from pathlib import Path
import socket
import subprocess
import tempfile
import threading
import time
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


class EchoHandler(BaseHTTPRequestHandler):
    def do_GET(self):
        body = json.dumps({key.lower(): value for key, value in self.headers.items()}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *_args):
        pass


class ProxyHeaderTests(unittest.TestCase):
    def test_edge_strips_untrusted_forwarding_headers_and_sets_trusted_values(self):
        executable = os.environ.get("CADDY_BIN", "caddy")
        with ThreadingHTTPServer(("127.0.0.1", 0), EchoHandler) as upstream:
            worker = threading.Thread(target=upstream.serve_forever, daemon=True)
            worker.start()
            try:
                with socket.socket() as listener:
                    listener.bind(("127.0.0.1", 0))
                    proxy_port = listener.getsockname()[1]
                with tempfile.TemporaryDirectory(prefix="football-proxy-test-") as directory:
                    config = Path(directory) / "Caddyfile"
                    source = Path(__file__).with_name("Caddyfile").read_text(encoding="utf-8")
                    # Use only loopback HTTP; the test never contacts a CA or real backend.
                    config.write_text("{\n admin off\n}\n" + source.replace(
                        "backend:8080", f"127.0.0.1:{upstream.server_port}"), encoding="utf-8")
                    environment = dict(os.environ, APP_DOMAIN=f"http://127.0.0.1:{proxy_port}")
                    with tempfile.TemporaryFile() as output:
                        process = subprocess.Popen([executable, "run", "--config", str(config),
                                                    "--adapter", "caddyfile"], env=environment,
                                                   stdout=output, stderr=output)
                        try:
                            deadline = time.monotonic() + 15
                            while True:
                                try:
                                    with socket.create_connection(("127.0.0.1", proxy_port), timeout=0.2):
                                        break
                                except OSError:
                                    if process.poll() is not None or time.monotonic() > deadline:
                                        output.seek(0)
                                        self.fail("Caddy did not start: " + output.read().decode(errors="replace"))
                                    time.sleep(0.1)
                            for spoofed in ({}, {
                                "Forwarded": "for=198.51.100.44;proto=https;host=untrusted.example",
                                "X-Forwarded-For": "198.51.100.44",
                                "X-Forwarded-Proto": "https",
                                "X-Forwarded-Host": "untrusted.example",
                                "X-Forwarded-Prefix": "/untrusted",
                                "X-Forwarded-Port": "4444",
                            }):
                                with self.subTest(spoofed=bool(spoofed)):
                                    connection = http.client.HTTPConnection("127.0.0.1", proxy_port, timeout=5)
                                    try:
                                        connection.request("GET", "/probe", headers=spoofed)
                                        response = connection.getresponse()
                                        self.assertEqual(response.status, 200)
                                        headers = json.loads(response.read())
                                    finally:
                                        connection.close()
                                    for name in ("forwarded", "x-forwarded-prefix", "x-forwarded-port"):
                                        self.assertNotIn(name, headers)
                                    self.assertEqual(headers["x-forwarded-for"], "127.0.0.1")
                                    self.assertEqual(headers["x-forwarded-proto"], "http")
                                    self.assertEqual(headers["x-forwarded-host"], f"127.0.0.1:{proxy_port}")
                        finally:
                            process.terminate()
                            try:
                                process.wait(timeout=10)
                            except subprocess.TimeoutExpired:
                                process.kill()
                                process.wait(timeout=5)
            finally:
                upstream.shutdown()
                worker.join(timeout=5)


if __name__ == "__main__":
    unittest.main()
