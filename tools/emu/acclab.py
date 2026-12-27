#!/usr/bin/env python3
"""ACC1 (owner 2026-12-27): several accounts of one website signed in at the same time, with a switcher; "Switching accounts should not log out of any account". Real engine, made-up site, made-up accounts.

  python3 -I tools/emu/acclab.py --patch --repo-root DIR           on the runner, before the debug APK is built: a debug-only broadcast opens pages in an account, fetches a file the way a download does ... (never committed)
  python3 -u -I tools/emu/acclab.py --new B.apk --pkg app.kestrel.browser.gecko.debug --part proof --out DIR

proof   the engine facts everything else stands on: separate logins (lasting cookie, session cookie, localStorage, sessionStorage, IndexedDB, Cache + service worker), a page process of its own that ends with the account's
        last tab, a download that carries the account's login (whole, range, redirect, wrong mark), a log-out (Clear-Site-Data) and a wiped account that touch nobody else, everything still there after the app is killed
Every page is told by its address who it should be and says who it is; the server writes down the login of every request. Printed between ==ACC markers. x86 emulator. Standard library only.
"""
import argparse, http.server, json, os, re, socketserver, subprocess, sys, threading, time, urllib.parse

PORT = 8090
HOST = "http://localhost:%d" % PORT
EV, REQ, LOCK = [], [], threading.Lock()          # what the pages said; (time, path, who the address says, login of the request, session login)
IDS = {"first": "-", "red": "a11111111111", "green": "b22222222222", "blue": "c33333333333"}

PAGE = r"""<!doctype html><html><head><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1"><title>%(as)s page</title><style>body{font:700 34px sans-serif;background:%(c)s}</style></head><body><p>%(as)s %(what)s</p><script>
var AS=%(asj)s,N=%(nj)s,WHAT=%(whatj)s;
function rep(o){o.as=AS;o.n=N;o.what=WHAT;return fetch('/report?as='+AS,{method:'POST',body:JSON.stringify(o)})}
function idb(put){return new Promise(function(ok){var r=indexedDB.open('acc',1);r.onupgradeneeded=function(){r.result.createObjectStore('s')};r.onerror=function(){ok('ERR')};r.onsuccess=function(){var t=r.result.transaction('s',put?'readwrite':'readonly'),q=put?t.objectStore('s').put(put,'me'):t.objectStore('s').get('me');t.oncomplete=function(){r.result.close();ok(put||q.result||'')};t.onerror=function(){ok('ERR')}}})}
function late(p,ms){return Promise.race([p,new Promise(function(r){setTimeout(function(){r('LATE')},ms)})])}
async function who(){var o={};
try{o.cookie=await (await fetch('/me?as='+AS,{cache:'no-store'})).json()}catch(e){o.cookie='ERR '+e}
o.ls=localStorage.getItem('me')||'';o.ss=sessionStorage.getItem('me')||'';o.idb=await late(idb(),4000);
try{var m=await caches.match('/marker');o.cache=m?await m.text():''}catch(e){o.cache='ERR'}
try{o.sw=navigator.serviceWorker.controller?await late(fetch('/swme').then(function(r){return r.text()}),4000):'none'}catch(e){o.sw='ERR'}
return o}
(async function(){
if(WHAT==='login'){localStorage.setItem('me',AS);sessionStorage.setItem('me',AS);await idb(AS);var c=await caches.open('acc');await c.put('/marker',new Response(AS));await navigator.serviceWorker.register('/sw.js');await navigator.serviceWorker.ready;}
if(WHAT==='logout'){await fetch('/api/logout?as='+AS,{method:'POST'});}
rep(await who())})().catch(function(e){rep({err:''+e})});
</script></body></html>"""
SW = "addEventListener('install',function(e){skipWaiting()});addEventListener('activate',function(e){e.waitUntil(clients.claim())});addEventListener('fetch',function(e){if(new URL(e.request.url).pathname==='/swme')e.respondWith(caches.match('/marker').then(function(m){return m||new Response('')}))});"
COLORS = {"first": "#ddd", "red": "#f88", "green": "#8f8", "blue": "#88f"}
FILE = bytes(range(256)) * 512                      # 128 KB


class H(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *a):
        pass

    def cookies(self):
        return dict(x.strip().split("=", 1) for x in (self.headers.get("Cookie") or "").split(";") if "=" in x)

    def note(self, q):
        c = self.cookies()
        with LOCK:
            REQ.append((time.time(), self.path[:120], q.get("as", ""), c.get("tok", ""), c.get("ses", ""), self.headers.get("X-Kestrel-Jar", "")))
        return c

    def _send(self, d, ct="text/html; charset=utf-8", code=200, more=()):
        self.send_response(code); self.send_header("Content-Type", ct); self.send_header("Content-Length", str(len(d))); self.send_header("Cache-Control", "no-store")
        for k, v in more:
            self.send_header(k, v)
        self.end_headers(); self.wfile.write(d)

    def do_POST(self):
        u = urllib.parse.urlparse(self.path); q = dict(urllib.parse.parse_qsl(u.query)); raw = self.rfile.read(int(self.headers.get("Content-Length") or 0))
        try:
            self.note(q)
            if u.path == "/report":
                with LOCK:
                    EV.append((time.time(), json.loads(raw.decode("utf-8", "replace"))))
                return self._send(b"", "text/plain")
            if u.path == "/api/logout":
                return self._send(b"{}", "application/json", more=[("Clear-Site-Data", '"cookies", "storage"')])
            self._send(b"no", "text/plain", 404)
        except (OSError, ValueError):
            self.close_connection = True

    def do_GET(self):
        u = urllib.parse.urlparse(self.path); q = dict(urllib.parse.parse_qsl(u.query)); p = u.path; c = self.note(q); me = c.get("tok", "").split(".")[0]
        try:
            if p in ("/login", "/who", "/logout"):
                a = q.get("as", "?"); f = {"as": a, "asj": json.dumps(a), "nj": json.dumps(q.get("n", "")), "whatj": json.dumps(p[1:]), "what": p[1:], "c": COLORS.get(a, "#fff")}
                more = [("Set-Cookie", "tok=%s.%d; Max-Age=31536000; Path=/; HttpOnly; SameSite=Lax" % (a, int(time.time() * 1000))), ("Set-Cookie", "ses=%s; Path=/; HttpOnly" % a)] if p == "/login" else []
                return self._send((PAGE % f).encode(), more=more)
            if p == "/me":
                return self._send(json.dumps({"tok": me, "ses": c.get("ses", "")}).encode(), "application/json")
            if p == "/sw.js":
                return self._send(SW.encode(), "text/javascript")
            if p == "/swme":
                return self._send(b"NOT-SW", "text/plain")
            if p == "/jump":
                return self._send(b"", "text/plain", 302, more=[("Location", "/file?as=%s&t=%s" % (q.get("as", ""), q.get("t", "")))])
            if p == "/file":                                                        # only somebody who is signed in gets it, and the first bytes say who asked
                if not me:
                    return self._send(b"sign in first", "text/plain", 403)
                d = ("[%s]" % me).ljust(16).encode() + FILE; m = re.match(r"bytes=(\d+)-(\d*)$", self.headers.get("Range") or ""); more = [("Accept-Ranges", "bytes"), ("ETag", '"acc-%s"' % me), ("Content-Disposition", "attachment; filename=acc.bin")]
                if m:
                    a = int(m.group(1)); b = min(int(m.group(2) or len(d) - 1), len(d) - 1); return self._send(d[a:b + 1], "application/octet-stream", 206, more + [("Content-Range", "bytes %d-%d/%d" % (a, b, len(d)))])
                return self._send(d, "application/octet-stream", more=more)
            if p == "/store":                                                       # lab-only line of the built-in extension: what it knows about a tab's account
                with LOCK:
                    EV.append((time.time(), {"what": "store", "store": q.get("s", ""), "u": q.get("u", "")}))
                return self._send(b"", "text/plain")
            return self._send(b"no", "text/plain", 404)
        except OSError:
            self.close_connection = True


class S(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True; allow_reuse_address = True; request_queue_size = 128

    def handle_error(self, request, client_address):
        pass


# ------------------------------------------------------------------ the lab-only patch
CMD = '''
        run {                                                                      // ACC1 lab only
            val r = object : android.content.BroadcastReceiver() {
                override fun onReceive(c: android.content.Context, i: Intent) {
                    val a = (i.getStringExtra("arg") ?: "").split("|"); val what = i.getStringExtra("cmd") ?: ""
                    Health.log("lab", what, "id=" + (i.getStringExtra("n") ?: ""))
                    val acc = a[0].takeIf { it != "-" && it.isNotEmpty() }
                    when (what) {
                        "acct" -> { val p = newTabInternal(null, privateTab = false); p.account = acc; show(p); navigateTo(p, a[1]) }
                        "priv" -> { val p = newTabInternal(null, privateTab = true); show(p); navigateTo(p, a[1]) }
                        "go" -> current?.let { navigateTo(it, a[1]) }
                        "closeacct" -> { for (x in tabs.toList()) if (x.account == acc) doCloseTab(x) }
                        "close" -> { for (x in tabs.toList()) doCloseTab(x) }
                        "wipe" -> GeckoEngine.runtime(this@BrowserActivity).storageController.clearDataForSessionContext(acc!!)
                        "fetch" -> kotlin.concurrent.thread {
                            val line = try {
                                val f = app.kestrel.browser.net.GeckoFetcher(app.kestrel.browser.download.UrlConnectionFetcher())
                                val x = f.open(app.kestrel.core.download.FetchRequest(a[1], a[2].toLong(), a[3].toLong(), null, emptyMap(), 15000, 20000, false, acc))
                                val b = x.body?.readBytes() ?: ByteArray(0); "status=${x.status} n=${b.size} head=" + String(b, 0, minOf(16, b.size), Charsets.ISO_8859_1).filter { it in ' '..'~' }.replace(' ', '_')
                            } catch (e: Throwable) { "failed=" + e.toString().replace(' ', '_').take(120) }
                            Health.log("lab", "fetched", "tag=${a[4]} $line")
                        }
                    }
                }
            }
            registerReceiver(r, android.content.IntentFilter("app.kestrel.browser.ACC1"))
        }
'''


def patch(root):
    b = os.path.join(root, "geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt"); t = open(b).read(); k = "        debugTouch = app.kestrel.browser.web.DebugTouch.attach(this)"
    assert t.count(k) == 1, "the debug touch line moved"
    e = t.index("\n", t.index(k)); open(b, "w").write(t[:e] + CMD + t[e:])
    m = os.path.join(root, "geckoapp/src/main/assets/kestrel-shields/manifest.json"); t = open(m).read()
    if '"cookies"' not in t:
        assert t.count('    "webRequest",\n') == 1; open(m, "w").write(t.replace('    "webRequest",\n', '    "cookies",\n    "webRequest",\n'))
    g = os.path.join(root, "geckoapp/src/main/assets/kestrel-shields/background.js"); open(g, "a").write(
        "\nbrowser.tabs.onUpdated.addListener(function (id, ch, tab) { if (/^http:\\/\\/localhost:8090\\/(?:login|who)/.test(tab.url || '') && ch.status === 'complete') fetch('http://localhost:8090/store?s=' + encodeURIComponent(tab.cookieStoreId || 'none') + '&u=' + encodeURIComponent(tab.url)).catch(function () {}); });\n")
    print("ACC1 lab patch applied in " + root)


# ------------------------------------------------------------------ the driver
def adb(*a, t=60, raw=False):
    try:
        r = subprocess.run(["adb", *a], capture_output=True, timeout=t); return r.stdout if raw else (r.stdout + r.stderr).decode("utf-8", "replace")
    except subprocess.TimeoutExpired:
        return b"" if raw else "TIMEOUT"


class Lab:
    def __init__(self, a):
        self.a = a; self.pkg = a.pkg; self.n = 0; self.bad = []; self.good = 0

    def say(self, *x):
        print("==ACC", *x, flush=True)

    def sh(self, c, t=60):
        return adb("shell", c, t=t)

    def check(self, name, ok, seen=""):
        self.say(("PASS " if ok else "FAIL ") + name, seen)
        if ok:
            self.good += 1
        else:
            self.bad.append(name)
        return ok

    def wait(self, f, secs, step=0.05):
        end = time.time() + secs
        while time.time() < end:
            v = f()
            if v:
                return v
            time.sleep(step)
        return None

    def health(self):
        out = []
        for ln in adb("logcat", "-d", "-v", "epoch", "-s", "KestrelHealth:D").splitlines():
            m = re.match(r"\s*(\d+\.\d+)\s.*KestrelHealth\s*:\s*\+[\d.]+s (\S+) (\S+)(?: (.*))?$", ln)
            if m:
                out.append((float(m.group(1)), m.group(2), m.group(3), m.group(4) or ""))
        return out

    def cmd(self, what, arg=""):
        self.n += 1; tag = "c%d" % self.n
        self.sh("am broadcast -a app.kestrel.browser.ACC1 -p %s --es cmd %s --es n %s --es arg '%s' >/dev/null" % (self.pkg, what, tag, arg), 30)
        if not self.wait(lambda: [1 for x in self.health() if x[1] == "lab" and x[2] == what and "id=" + tag in x[3]], 8):
            self.say("  the app did not take the command", what, arg)

    def ev(self, m, **k):
        with LOCK:
            return [e for _, e in EV[m:] if all(e.get(x) == y for x, y in k.items())]

    def page(self, what, who, how="acct", acc=None, secs=40):
        """Opens /login, /who or /logout in the account and returns what the page says about itself."""
        self.n += 1; n = str(self.n); m = len(EV); self.cmd(how, "%s|%s/%s?as=%s&n=%s" % (acc or IDS[who], HOST, what, who, n))
        r = self.wait(lambda: self.ev(m, n=n), secs); return r[0] if r else {"none": self.sh("dumpsys activity activities | grep mResumedActivity").strip()[:100]}

    def is_all(self, r, who, ss=True, ses=True, sw=True):
        c = r.get("cookie") or {}
        return isinstance(c, dict) and c.get("tok") == who and (not ses or c.get("ses") == who) and r.get("ls") == who and r.get("idb") == who and r.get("cache") == who and (not ss or r.get("ss") == who) and (not sw or r.get("sw") == who)

    def is_none(self, r):
        c = r.get("cookie") or {}
        return isinstance(c, dict) and not c.get("tok") and not c.get("ses") and not r.get("ls") and not r.get("idb") and not r.get("cache") and r.get("sw") in ("none", "")

    def procs(self):
        """name -> (pid, PSS in MB) of every process of the app."""
        o = {}
        for l in self.sh("ps -A -o PID,NAME").splitlines():
            v = l.split()
            if len(v) == 2 and v[0].isdigit() and v[1].startswith(self.pkg):
                m = re.search(r"TOTAL:?\s+(\d+)", self.sh("dumpsys meminfo %s" % v[0])); o[v[1][len(self.pkg):] or "main"] = (int(v[0]), round(int(m.group(1)) / 1024) if m else -1)
        return o

    def tabs(self):
        return {k: v for k, v in self.procs().items() if "tab" in k}

    def fetch(self, who, path, a=-1, b=-1, acc=None):
        self.n += 1; tag = "f%d" % self.n; self.cmd("fetch", "%s|%s%s|%d|%d|%s" % (acc or IDS[who], HOST, path, a, b, tag))
        r = self.wait(lambda: [x[3] for x in self.health() if x[2] == "fetched" and "tag=%s " % tag in x[3]], 45); return r[0].split(" ", 1)[1] if r else "no answer"

    def ready(self):
        adb("reverse", "tcp:%d" % PORT, "tcp:%d" % PORT)
        for s in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
            self.sh("settings put global %s 0" % s)
        self.sh("svc power stayon true"); self.sh("input keyevent KEYCODE_WAKEUP"); self.sh("wm dismiss-keyguard"); self.sh("logcat -G 8M")

    def start(self):
        self.sh("am start -n %s/app.kestrel.browser.MainActivity >/dev/null" % self.pkg); time.sleep(8)

    def install(self, apk):
        out = adb("install", "-r", "-d", "-t", apk, t=300); assert "Success" in out, out[-300:]

    # ---------------------------------------------------------- proof
    def proof(self):
        self.install(self.a.new); self.start(); order = ["first", "red", "green", "blue"]
        self.say("processes at the start", self.procs())
        for w in order:
            r = self.page("login", w); self.check("sign in as " + w, self.is_all(r, w, sw=False), json.dumps(r))
        for w in order:
            r = self.page("who", w); self.check("still " + w + " in a new tab", self.is_all(r, w, ss=False), json.dumps(r))
        self.say("extension's view of the tabs", json.dumps(self.ev(0, what="store")))
        t4 = self.tabs(); self.say("page processes with four accounts open", t4)
        self.check("every account has its own page process", len(t4) >= 4, len(t4))
        # downloads the way Kestrel fetches them
        for w in order:
            f = "/file?as=%s&t=whole" % w; r = self.fetch(w, f); self.check("whole file as " + w, "status=200" in r and "head=[%s]" % w in r and "n=%d" % (len(FILE) + 16) in r, r)
            r = self.fetch(w, "/file?as=%s&t=range" % w, 0, 999); self.check("first 1000 bytes as " + w, "status=206" in r and "n=1000 " in r + " " and "head=[%s]" % w in r, r)
            r = self.fetch(w, "/jump?as=%s&t=redirect" % w); self.check("redirect as " + w, "status=200" in r and "head=[%s]" % w in r, r)
        r = self.fetch("red", "/file?as=nobody&t=unknown", acc="d44444444444"); self.check("an account that never signed in gets nothing", "status=403" in r, r)
        with LOCK:
            f = [x for x in REQ if x[1].startswith(("/file", "/jump"))]
        self.check("the mark never reached the site", not [x for x in f if x[5]], len(f))
        self.check("no file request carried another login", all((x[3].split(".")[0] or "nobody") == x[2] for x in f), [(x[1], x[3].split(".")[0]) for x in f if (x[3].split(".")[0] or "nobody") != x[2]])
        th = [threading.Thread(target=lambda w=w: self.fetch(w, "/file?as=%s&t=race" % w)) for w in order * 5]
        [x.start() for x in th]; [x.join() for x in th]
        with LOCK:
            f = [x for x in REQ if "t=race" in x[1]]
        self.check("20 at once: each with its own login", len(f) == 20 and all(x[3].split(".")[0] == x[2] and not x[5] for x in f), len(f))
        self.say("helper", [x for x in self.health() if x[1] == "accounts"])
        # the processes go with the tabs
        for w in order[1:]:
            self.cmd("closeacct", IDS[w])
        t0 = time.time(); gone = self.wait(lambda: len(self.tabs()) <= len(t4) - 3, 90, 3); self.check("closed accounts have no process any more", bool(gone), "after %d s: %s, before: %s" % (time.time() - t0, self.procs(), t4))
        # a log-out touches one account only
        r = self.page("logout", "green"); self.check("green signed out by the site", self.is_none(r), json.dumps(r))
        for w in ("first", "red", "blue"):
            r = self.page("who", w); self.check("green's log-out left alone " + w, self.is_all(r, w, ss=False), json.dumps(r))
        r = self.page("login", "green"); self.check("green signs in again", self.is_all(r, "green", sw=False), json.dumps(r))
        # the app is killed
        time.sleep(9); self.sh("am force-stop %s" % self.pkg); time.sleep(2); self.start()      # (the engine writes localStorage to disk with a delay, for every tab)
        for w in order:
            r = self.page("who", w); self.check("after the app was killed: " + w, self.is_all(r, w, ss=False, ses=False), json.dumps(r))
        # one account is deleted
        self.cmd("closeacct", IDS["red"]); time.sleep(2); self.cmd("wipe", IDS["red"]); time.sleep(4)
        r = self.page("who", "red"); self.check("red is wiped", self.is_none(r), json.dumps(r))
        for w in ("first", "green", "blue"):
            r = self.page("who", w); self.check("wiping red left alone " + w, self.is_all(r, w, ss=False, ses=False), json.dumps(r))
        # private tabs and accounts do not meet
        r = self.page("who", "private", how="priv", acc="-"); self.check("a private tab knows nobody", self.is_none(r), json.dumps(r))
        with LOCK:
            wrong = [(x[1], x[3].split(".")[0]) for x in REQ if x[2] in order and x[3] and x[3].split(".")[0] != x[2] and not x[1].startswith("/login")]
        self.check("no request of any kind carried another account's login", not wrong, [len(REQ), wrong[:6]])
        self.say("crashes", [l[-160:] for l in adb("logcat", "-d", "-b", "crash").splitlines()[:8]])


def main():
    p = argparse.ArgumentParser(); p.add_argument("--patch", action="store_true"); p.add_argument("--repo-root", default="."); p.add_argument("--old", default=""); p.add_argument("--new", default="")
    p.add_argument("--pkg", default="app.kestrel.browser.gecko.debug"); p.add_argument("--part", default="proof"); p.add_argument("--out", default="."); a = p.parse_args()
    if a.patch:
        return patch(a.repo_root)
    os.makedirs(a.out, exist_ok=True); s = S(("127.0.0.1", PORT), H); threading.Thread(target=s.serve_forever, daemon=True).start()
    lab = Lab(a); lab.ready()
    try:
        getattr(lab, a.part)()
    except Exception as e:                                                          # what was found so far still counts
        import traceback
        traceback.print_exc(); lab.bad.append("the lab stopped: %r" % e)
    lab.say("RESULT part=%s passed=%d failed=%d %s" % (a.part, lab.good, len(lab.bad), lab.bad)); sys.exit(1 if lab.bad else 0)


if __name__ == "__main__":
    main()
