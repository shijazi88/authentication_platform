"""Stand-in for the MOI verify API on :8089 (dev only): MATCH, unless the
fingerprint image is base64("BAD") = "QkFE"."""
import json, sys, uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        body = self.rfile.read(int(self.headers.get("Content-Length", 0)) or 0)
        try:
            req = json.loads(body or b"{}")
        except Exception:
            req = {}
        verdict = "NO_MATCH" if b"QkFE" in body else "MATCH"
        resp = {
            "transaction": {"timestamp": "2026-12-09T12:00:00", "id": str(uuid.uuid4())},
            "verification": {"status": verdict, "biometric": {"status": verdict == "MATCH", "score": 92 if verdict == "MATCH" else 12}},
            "person": None if verdict != "MATCH" else {
                "nationalNumber": req.get("nationalNumber"),
                "demographics": {"names": {"arabic": {"full": "محمد علي الحسني"}, "latin": {"full": "MOHAMMED ALI AL-HUSNI"}},
                                 "dateOfBirth": "1990-01-01", "gender": "M"},
            },
        }
        out = json.dumps(resp).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(out)))
        self.end_headers()
        self.wfile.write(out)

    def log_message(self, fmt, *args):
        sys.stderr.write("moi-stub %s\n" % (fmt % args))

ThreadingHTTPServer(("127.0.0.1", 8089), Handler).serve_forever()
