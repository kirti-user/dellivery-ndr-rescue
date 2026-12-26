"""Local stand-in for the TMS while the sandbox is down. Response shapes are assumed."""
import json
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

NDRS = [{"awb": f"FAKE{i:04}", "ndr_id": f"N{i:04}", "reason_code": "FUTURE_DELIVERY"} for i in range(1, 121)]

class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        url = urlparse(self.path)
        if url.path != "/v1/ndr":
            self.send_response(404)
            self.end_headers()
            return
        q = parse_qs(url.query)
        page = int(q.get("page", ["1"])[0])
        size = int(q.get("per_page", ["50"])[0])
        rows = NDRS[(page - 1) * size:page * size]
        body = json.dumps({"data": rows, "next_page": page + 1 if page * size < len(NDRS) else None}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

ThreadingHTTPServer(("127.0.0.1", 9090), Handler).serve_forever()
