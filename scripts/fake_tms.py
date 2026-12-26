"""Local stand-in for the TMS while the sandbox is down. Response shapes are assumed."""
import json
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

REASONS = ["CUSTOMER_NOT_REACHABLE", "ADDRESS_ISSUE", "FUTURE_DELIVERY_REQUESTED", "CUSTOMER_REFUSED", "COD_NOT_READY"]
NDRS = [{"awb": f"FAKE{i:04}", "ndr_id": f"N{i:04}", "brand": "Plum", "reason_code": REASONS[(i - 1) % 5],
         "attempt_no": 1, "attempted_at": "2026-12-26T05:00:00Z", "payment_mode": "COD",
         "customer": {"name": "Test User", "phone": f"90000{i:05}"},
         "address": {"line1": "1 Test Road", "city": "Pune", "pincode": "411021"}} for i in range(1, 121)]

class Handler(BaseHTTPRequestHandler):
    def reply(self, data, status=200):
        body = json.dumps(data).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        url = urlparse(self.path)
        q = parse_qs(url.query)
        if url.path.startswith("/v1/pincodes/"):
            return self.reply({"serviceable": not url.path.endswith("999999")})
        if url.path != "/v1/ndr":
            return self.reply({}, 404)
        if "awb" in q:
            return self.reply({"data": [n for n in NDRS if n["awb"] == q["awb"][0]], "next_page": None})
        page = int(q.get("page", ["1"])[0])
        size = int(q.get("per_page", ["50"])[0])
        rows = NDRS[(page - 1) * size:page * size]
        self.reply({"data": rows, "next_page": page + 1 if page * size < len(NDRS) else None})

    def do_POST(self):
        body = self.rfile.read(int(self.headers.get("Content-Length", 0))).decode()
        print("WRITE", self.path, body, "key", self.headers.get("Idempotency-Key", "")[:8], flush=True)
        self.reply({"ok": True})

ThreadingHTTPServer(("127.0.0.1", 9090), Handler).serve_forever()
