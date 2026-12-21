#!/usr/bin/env python3
"""Late-state lab (LDR1-4, research/LDR1_DIAG_REVIEW_2026-12-21.md): python3 latestate_srv.py <port> <logfile>

A chain of plain pages /p/a -> /p/b -> /p/c ..., each one big link to the next, for the question "the app was left (or ended) moments after a page was opened: does the tab come back with its Back history?".
Every page tells <logfile> what it sees: `shown <name> persisted=<bool> nav=<type> len=<history.length>`. The server also writes every page request (`GET /p/<name>`). Ground truth that does not depend on the app.
The driver is Soak.late_state_round in tools/emu/soak.py (suite `back`). Nothing here is part of the app.
"""
import http.server, sys, time, urllib.parse

PAGE = """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>late %(n)s</title>
<style>body{font:22px sans-serif;margin:0} a{display:block;height:1600px;padding:40px 16px;color:#124;background:#eef;text-decoration:none}</style></head>
<body><a href="/p/%(next)s">page %(n)s: tap anywhere for %(next)s</a>
<script>
var nav = (performance.getEntriesByType('navigation')[0] || {}).type;
addEventListener('pageshow', function (e) { try { var x = new XMLHttpRequest(); x.open('GET', '/log?v=' + encodeURIComponent('shown %(n)s persisted=' + e.persisted + ' nav=' + nav + ' len=' + history.length) + '&t=' + Date.now()); x.send(); } catch (z) {} });
</script></body></html>"""


def nxt(name):
    return chr(ord(name[-1]) + 1) if len(name) == 1 and "a" <= name < "z" else "a"


class H(http.server.BaseHTTPRequestHandler):
    log_path = None

    def write(self, line):
        with open(self.log_path, "a") as f:
            f.write("%.2f %s\n" % (time.time(), line))

    def do_GET(self):
        u = urllib.parse.urlsplit(self.path)
        if u.path == "/log":
            self.write(urllib.parse.parse_qs(u.query).get("v", ["?"])[0][:200])
            body, ctype = b"ok", "text/plain"
        elif u.path.startswith("/p/") and u.path[3:].isalnum():
            self.write("GET " + u.path)
            n = u.path[3:]
            body, ctype = (PAGE % {"n": n, "next": nxt(n)}).encode(), "text/html; charset=utf-8"
        else:
            self.send_response(404); self.send_header("Content-Length", "0"); self.end_headers(); return
        self.send_response(200)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store" if u.path == "/log" else "max-age=600")
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *a):
        pass


if __name__ == "__main__":
    H.log_path = sys.argv[2]
    open(H.log_path, "a").close()
    http.server.ThreadingHTTPServer(("127.0.0.1", int(sys.argv[1])), H).serve_forever()
