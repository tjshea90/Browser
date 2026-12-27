#!/usr/bin/env python3
"""ACC1 (owner 2026-12-27): several accounts of one website signed in at the same time, with a switcher; "Switching accounts should not log out of any account". Real engine, made-up site, made-up accounts.

  python3 -I tools/emu/acclab.py --patch --repo-root DIR           on the runner, before the debug APK is built: a debug-only broadcast that presses the app's own functions (never in a release)
  python3 -u -I tools/emu/acclab.py --new B.apk [--old A.apk --newer C.apk] --pkg app.kestrel.browser.gecko.debug --part PART --out DIR

proof    the engine facts everything else stands on: separate logins (lasting cookie, session cookie, localStorage, sessionStorage, IndexedDB, Cache + service worker), a page process of its own that ends with its
         last tab, a download that carries the account's login (whole, range, redirect, wrong mark), a log-out (Clear-Site-Data) and a wiped account that touch nobody else, everything still there after a kill
switch   the firm rule: 150 switches in random order and 30 as fast as they go between four accounts in ONE tab: nobody is signed out, the page comes back as it was left; sleeping pages, a killed page
         process, the app killed, the device started again
control  the same first steps in a build without the separation: the lab MUST see the logins mix, or it proves nothing
links    a new tab, a popup, a sign-in popup that closes itself, a form, another website, a private tab, files and a video saved from an account's page (also with the app killed half way)
clear    one account signs out by itself; clear data keeping the site, clear data without it; removing an account; room for cookies; backup of names
ui       the real screens, by finger: add, switch, rename, remove, with pictures for 1, 2, 3 and 20 accounts
update   the release before with a login -> this version (the login is the first account) -> two more accounts -> the next version
extra    what the review of 2026-12-27 found: a sign-in page of another site comes back after a switch, a jump that was stopped and opened by its icon stays in the account, Home over an account's page, an error page and Back,
         a private tab in front when the app ends, a slow server (the old account's page never shows under the new name), blocked requests counted for the right account, the claude.ai log-out fix for one account only
release  the build as the owner gets it (shrunk by R8, not one line patched), only by finger: add an account, sign in, a file for signed-in people, the app killed, switch
cost     memory and processes: no accounts, three accounts closed (must be the same), three open
Every page says who it is; the server writes down the login of every request. Printed between ==ACC markers. x86 emulator. Standard library only.
"""
import argparse, base64, http.server, json, os, random, re, socketserver, subprocess, sys, threading, time, urllib.parse

PORT = 8090
HOST = "http://localhost:%d" % PORT
SLOW, DOWN, REL = [0], [False], [False]                           # the made-up site: seconds before its start page answers; no answer at all
EV, REQ, LOCK = [], [], threading.Lock()          # what the pages said; (time, path, who the address says, login of the request, session login)
IDS = {"first": "-", "red": "a11111111111", "green": "b22222222222", "blue": "c33333333333"}

PAGE = r"""<!doctype html><html><head><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1"><title>%(as)s page</title><style>body{font:700 34px sans-serif;background:%(c)s}</style></head><body><p>%(as)s %(what)s</p><input id=t style="font-size:24px;width:80%%"><script>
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
var PID=Math.random().toString(36).slice(2,10);
async function brief(ev){try{var c=await (await fetch('/me?as='+AS,{cache:'no-store'})).json();var o={ev:ev,pid:PID,cookie:c,ls:localStorage.getItem('me')||'',ss:sessionStorage.getItem('me')||'',path:location.pathname,typed:document.getElementById('t').value,op:!!window.opener};o.as=AS;o.n=N;o.what='seen';await fetch('/report?as='+AS,{method:'POST',body:JSON.stringify(o)})}catch(e){}}
document.addEventListener('visibilitychange',function(){if(document.visibilityState==='visible')brief('back')});brief('new');
</script></body></html>"""
SW = "addEventListener('install',function(e){skipWaiting()});addEventListener('activate',function(e){e.waitUntil(clients.claim())});addEventListener('fetch',function(e){if(new URL(e.request.url).pathname==='/swme')e.respondWith(caches.match('/marker').then(function(m){return m||new Response('')}))});"
FILM = "/tmp/accfilm"; os.makedirs(FILM, exist_ok=True)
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
            if u.path == "/posted":
                return self.do_GET()
            if u.path == "/api/logout":
                return self._send(b"{}", "application/json", more=[("Clear-Site-Data", '"cookies", "storage"')])
            self._send(b"no", "text/plain", 404)
        except (OSError, ValueError):
            self.close_connection = True

    def do_GET(self):
        u = urllib.parse.urlparse(self.path); q = dict(urllib.parse.parse_qsl(u.query)); p = u.path; c = self.note(q); me = c.get("tok", "").split(".")[0]
        if DOWN[0]:
            self.close_connection = True; self.connection.close(); return None
        if REL[0] and p == "/" and not me:                                           # part release has no commands: the pages lead on by themselves or by a tap
            return self._send(b"<!doctype html><title>start</title><a href='/login?as=work&n=r2' style='position:fixed;inset:0;font-size:90px;background:#ffd'>sign in</a><script>fetch('/report',{method:'POST',body:JSON.stringify({what:'relstart'})})</script>")
        if p == "/" and SLOW[0]:
            time.sleep(SLOW[0])
        try:
            if p in ("/", "/login", "/who", "/logout", "/posted"):
                a = q.get("as") or me or "nobody"; f = {"as": a, "asj": json.dumps(a), "nj": json.dumps(q.get("n", "")), "whatj": json.dumps(p[1:] or "start"), "what": p[1:] or "start", "c": COLORS.get(a, "#fff")}
                more = [("Set-Cookie", "tok=%s.%d; Max-Age=31536000; Path=/; HttpOnly; SameSite=Lax" % (a, int(time.time() * 1000))), ("Set-Cookie", "ses=%s; Path=/; HttpOnly" % a)] if p == "/login" else []
                return self._send((PAGE % f).encode() + (b"<script>setTimeout(function(){location.href='/act?do=file&as=work&n=r3'},9000)</script>" if REL[0] and p == "/login" and a == "work" else b""), more=more)
            if p == "/act":                                                         # the whole page is one button: a tap anywhere does it
                a = q.get("as", "?"); n = q.get("n", ""); w = "/who?as=%s&n=%s" % (a, n); do = q.get("do")
                body = {"blank": "<a target=_blank href='%s'>x</a>" % w, "open": "<a href='javascript:void 0' onclick=\"window.open('%s')\">x</a>" % w,
                        "popup": "<a href='javascript:void 0' onclick=\"window.open('/pop?as=%s&n=%s','p','width=300,height=300')\">x</a>" % (a, n),
                        "form": "<form method=post action='/posted?as=%s&n=%s'><button>x</button></form>" % (a, n), "away": "<a href='http://127.0.0.1:%d/who?as=%s&n=%s'>x</a>" % (PORT, a, n),
                        "jump": "<button onclick=\"location.href='http://127.0.0.1:%d/who?as=%s&n=%s'\">x</button>" % (PORT, a, n),
                        "file": "<a href='/file?as=%s&t=tap%s&name=%s'>x</a>" % (a, n, a), "big": "<a href='/big?as=%s&t=big%s'>x</a>" % (a, n),
                        "film": "<a href='#'>x</a><script>fetch('/v/index.m3u8?as=%s').then(function(r){return r.text()})</script>" % a}[do]
                return self._send(("<!doctype html><html><head><meta name=viewport content='width=device-width'><title>act %s</title><style>a,button{position:fixed;inset:0;font-size:90px;background:%s;border:0;width:100%%;height:100%%}</style></head><body>%s<script>fetch('/report?as=%s',{method:'POST',body:JSON.stringify({what:'act',n:'%s'})});window.addEventListener('message',function(e){fetch('/report?as=%s',{method:'POST',body:JSON.stringify({what:'told',n:'%s',d:e.data})})})</script></body></html>" % (do, COLORS.get(a, "#fff"), body, a, n, a, n)).encode())
            if p == "/pop":                                                         # a sign-in popup: signs in, tells the page that opened it, closes itself
                a = q.get("as", "?")
                return self._send(("<!doctype html><script>opener.postMessage('popup sees %s','*');setTimeout(function(){window.close()},700)</script>" % (me or "nobody")).encode())
            if p == "/v/index.m3u8" or p.startswith("/v/s") or p == "/v/key":       # a film for signed-in people only; every part says whose request it was
                if not me:
                    return self._send(b"sign in first", "text/plain", 403)
                f = os.path.join(FILM, os.path.basename(p))
                return self._send(open(f, "rb").read() if os.path.isfile(f) else b"no", "application/vnd.apple.mpegurl" if p.endswith("m3u8") else "video/mp2t", 200 if os.path.isfile(f) else 404)
            if p == "/big":                                                         # 6 MB for signed-in people, slowly: the app is killed in the middle
                if not me:
                    return self._send(b"sign in first", "text/plain", 403)
                d = ("[%s]" % me).ljust(16).encode() * (6 * 65536); m = re.match(r"bytes=(\d+)-(\d*)$", self.headers.get("Range") or ""); a = int(m.group(1)) if m else 0; b = min(int(m.group(2) or len(d) - 1), len(d) - 1) if m else len(d) - 1
                self.send_response(206 if m else 200); self.send_header("Content-Type", "application/octet-stream"); self.send_header("Content-Length", str(b - a + 1)); self.send_header("Accept-Ranges", "bytes"); self.send_header("ETag", '"big"'); self.send_header("Content-Disposition", 'attachment; filename="big-%s.bin"' % q.get("as", "x"))
                if m:
                    self.send_header("Content-Range", "bytes %d-%d/%d" % (a, b, len(d)))
                self.end_headers()
                while a <= b:
                    self.wfile.write(d[a:min(a + 32768, b + 1)]); a += 32768; time.sleep(0.06)
                return None
            if p == "/ads":                                                         # five files of advertising companies (blocked in the app: nothing leaves the device)
                return self._send(("<!doctype html><title>ads</title><body style='background:%s'>ads" % COLORS.get(q.get("as"), "#fff") + "".join("<script src='https://%s'></script>" % x for x in ("securepubads.g.doubleclick.net/tag/js/gpt.js", "pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", "static.criteo.net/js/ld/publishertag.js", "c.amazon-adsystem.com/aax2/apstag.js", "cdn.taboola.com/libtrc/loader.js")) + "<script>fetch('/report?as=x',{method:'POST',body:JSON.stringify({what:'ads',as:'%s'})})</script>" % q.get("as")).encode())
            if p == "/jar":                                                         # fifty hosts' worth of cookies
                return self._send(("<!doctype html><title>jar</title>" + "".join("<img src='http://h%d.localhost:%d/set?n=%d'>" % (i, PORT, i) for i in range(30))).encode())
            if p == "/set":
                return self._send(b"", "image/gif", more=[("Set-Cookie", "c%d=1; Max-Age=31536000; Path=/" % i) for i in range(150)])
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
                        "names" -> { var l = app.kestrel.core.account.SiteAccounts.NONE; for (x in i.getStringExtra("arg")!!.split(";")) l = l.add(x.substringBefore("="), "localhost", x.substringAfter("="), "First").list; Accounts.set(this@BrowserActivity, l); AccountEngine.cookieRoom(applicationContext); updateUi() }
                        "switch" -> switchAccount(acc)
                        "fast" -> a.forEachIndexed { n, x -> Io.main.postDelayed({ switchAccount(x.takeIf { it != "-" }) }, n * 45L) }
                        "typed" -> { val t = current!!; navigate(t, a[0]) }
                        "back2" -> { current?.let { if (it.isPrivateTab) doCloseTab(it) } }
                        "soft" -> { prefs.labSoft = true; prefs.drawTrial = 0; prefs.drawTrialStart = 0L }
                        "chip" -> { Health.log("lab", "chipped", "showing=${blockedChip.showing}"); blockedChip.performClick() }
                        "sleep" -> for (x in tabs) if (x !== current && x.session != null) hibernate(x)
                        "state" -> { val c = current; Health.log("lab", "state", "tag=${a[0]} tabs=${frontTabs().size} pages=${tabs.size} live=${tabs.count { it.session != null }} behind=${tabs.count { it.behind }} cur=${c?.account ?: "-"} new=${c?.isNewTab} home=${c?.let { homeShown(it) }} err=${c?.error != null} ads=${c?.let { x -> (0..3).sumOf { x.blocked.get(it) } }} added=${Accounts.get(this@BrowserActivity).added.size} wiping=${Accounts.get(this@BrowserActivity).wiping.size} shown=${c?.let { Accounts.shownName(this@BrowserActivity, it.url, it.account) }} path=${c?.url?.substringAfter(":8090")?.replace(' ', '_')}") }
                        "remove" -> { Accounts.set(this@BrowserActivity, Accounts.get(this@BrowserActivity).remove(acc!!)); accountRemoved(acc) }
                        "clear" -> { clearFlow.perform(app.kestrel.core.clear.KeepSites.Request(false, true, true, true, a[0].split(",").filter { it.length > 1 }.toCollection(LinkedHashSet()), LinkedHashSet())) { m -> Health.log("lab", "cleared", m) } }
                        "prefval" -> org.mozilla.geckoview.GeckoPreferenceController.getGeckoPref(a[0]).accept({ v -> Health.log("lab", "prefval", "${a[0]}=${v?.value}") }, { e -> Health.log("lab", "prefval", "${a[0]}=ERR $e") })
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


def patch(root, part=""):
    if part == "extra":                                                            # the claude.ai log-out fix (CPF2) also for the lab's own site
        e = os.path.join(root, "geckoapp/src/main/assets/kestrel-shields/"); t = open(e + "background.js").read()
        for old, new in (("QW_OUT = ['https://claude.ai/api/auth/logout*'];", "QW_OUT = ['https://claude.ai/api/auth/logout*', 'http://localhost/api/logout*'];"), (r"var QW_TOP = /^https:\/\/claude\.ai\//", r"var QW_TOP = /^(?:https:\/\/claude\.ai|http:\/\/localhost:\d+)\//")):
            assert t.count(old) == 1, "moved: " + old
            t = t.replace(old, new)
        open(e + "background.js", "w").write(t); t = open(e + "manifest.json").read(); old = '"https://claude.ai/*"\n'; assert t.count(old) == 2, "the two claude.ai entries moved"
        open(e + "manifest.json", "w").write(t.replace(old, '"https://claude.ai/*",\n        "http://localhost/*"\n'))
    b = os.path.join(root, "geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt"); t = open(b).read(); k = "        debugTouch = app.kestrel.browser.web.DebugTouch.attach(this)"
    assert t.count(k) == 1, "the debug touch line moved"
    e = t.index("\n", t.index(k)); open(b, "w").write(t[:e] + CMD + t[e:])
    m = os.path.join(root, "geckoapp/src/main/assets/kestrel-shields/manifest.json"); t = open(m).read()
    if '"cookies"' not in t:
        assert t.count('    "webRequest",\n') == 1; open(m, "w").write(t.replace('    "webRequest",\n', '    "cookies",\n    "webRequest",\n'))
    k = ".apply { tab.account?.let { contextId(it) } }"; t = open(b).read(); assert t.count(k) == 1; open(b, "w").write(t.replace(k, '.apply { if (!java.io.File(filesDir, "acc-control").exists()) tab.account?.let { contextId(it) } }'))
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
        self.n += 1; n = str(self.n); m = len(EV); self.cmd(how, "%s|%s/%s?as=%s&n=%s" % (acc or IDS.get(who, "-"), HOST, what, who, n))
        r = self.wait(lambda: self.ev(m, n=n, what=what), secs); return r[0] if r else {"none": self.sh("dumpsys activity activities | grep mResumedActivity").strip()[:100]}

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

    def fresh(self):
        """Now and then the emulated tablet's Java starts before it is told its memory size and gives every app 16 MB: its system is started once more, now that the size is known."""
        adb("root"); time.sleep(3); adb("wait-for-device"); self.sh("stop; sleep 2; start"); time.sleep(20)
        self.wait(lambda: "found" in self.sh("service check activity").replace("not found", ""), 120, 2); time.sleep(25); self.ready(); self.sh("logcat -b all -c")

    def drawn(self):
        """Drawn by the graphics chip the page area stays black in this emulator's screen capture (LV1): from the next start on the processor draws."""
        self.cmd("soft"); time.sleep(2.5); self.sh("am force-stop %s" % self.pkg); time.sleep(1); self.start()

    def install(self, apk):
        out = adb("install", "-r", "-d", "-t", apk, t=300); assert "Success" in out, out[-300:]

    # ---------------------------------------------------------- proof
    def proof(self):
        self.install(self.a.new); self.start(); order = ["first", "red", "green", "blue"]
        self.say("processes at the start", self.procs())
        self.cmd("names", ";".join("%s=%s" % x for x in ((IDS["red"], "Red"), (IDS["green"], "Green"), (IDS["blue"], "Blue"), ("d44444444444", "Nobody"))))      # (a download of an account that is not on the list is refused)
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
        r = self.fetch("red", "/file?as=nobody&t=gone", acc="e55555555555"); self.check("an account that was removed: refused without asking the site", "the_account_was_removed" in r, r)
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
        self.crashes()

    # ---------------------------------------------------------- one tab, four accounts
    def crashes(self):
        c = [l[-160:] for l in adb("logcat", "-d", "-b", "crash").splitlines() if "KILLED_BY_LAB" not in l and not l.startswith("---")][:8]; self.check("no crash of the app", not [l for l in c if "FATAL" in l or "Fatal" in l], c)

    def state(self):
        self.n += 1; t = "s%d" % self.n; self.cmd("state", t); r = self.wait(lambda: [x[3] for x in self.health() if x[2] == "state" and "tag=%s " % t in x[3]], 8)
        return dict(x.split("=", 1) for x in r[0].split(" ") if "=" in x) if r else {}

    def seen(self, m, secs=25):
        """What the page in front said when the person saw it (again): {ev, pid, cookie, ls, ss, path, typed}."""
        r = self.wait(lambda: self.ev(m, what="seen"), secs); return r[-1] if r else {}

    def to(self, who, secs=25):
        m = len(EV); self.cmd("switch", IDS[who]); r = self.seen(m, secs); return r

    def me(self, r, who):
        return isinstance(r.get("cookie"), dict) and r["cookie"].get("tok") == who and r.get("ls") == who

    def setup(self, names=("red", "green", "blue")):
        """Signs in as "first" in one tab, then once in each added account, always by switching in that same tab."""
        r = self.page("login", "first", how="go"); self.check("sign in as first", self.is_all(r, "first", sw=False), json.dumps(r))
        self.cmd("names", ";".join("%s=%s" % (IDS[w], w.capitalize()) for w in names))
        for w in names:
            m = len(EV); self.cmd("switch", IDS[w]); r = self.wait(lambda: self.ev(m, what="start"), 40)
            self.check("a new account starts signed out on the site's own start page: " + w, bool(r) and self.is_none(r[0]), json.dumps(r[:1] if r else r))
            r = self.page("login", w, how="go"); self.check("sign in as " + w, self.is_all(r, w, sw=False), json.dumps(r))
        st = self.state(); self.check("one tab with four pages", st.get("tabs") == "1" and st.get("pages") == str(len(names) + 1), st); return ["first"] + list(names)

    def everybody(self, why, order, ses=True):
        """Every account in turn, by switching: nobody was signed out."""
        for w in order:
            m = len(EV); self.cmd("switch", IDS[w]); time.sleep(0.4); st = self.state()
            if st.get("cur") != IDS[w]:
                self.check("%s: %s comes to the front" % (why, w), False, st); continue
            r = self.page("who", w, how="go"); self.check("%s: %s is signed in" % (why, w), self.is_all(r, w, ss=False, ses=ses), json.dumps(r))

    def switch(self, count=150):
        self.install(self.a.new); self.start(); order = self.setup(); rnd = random.Random(20261227); cur = order[-1]; bad, fresh, slow, pids, times = [], 0, [], {}, []
        t0 = self.tabs(); self.say("page processes with four accounts", t0); mem0 = sum(v[1] for v in self.procs().values())
        for w in order:                                                               # something half written in every page
            self.to(w)
        for i in range(count):
            w = rnd.choice([x for x in order if x != cur]); t = time.time(); r = self.to(w); took = time.time() - t; times.append(took)
            if not self.me(r, w) or r.get("ss") != w:
                bad.append((i, cur, w, json.dumps(r)[:200]))
            if r.get("ev") == "new":
                fresh += 1
            if took > 8:
                slow.append((i, round(took, 1)))
            cur = w
        self.check("%d switches in random order: always the right login" % count, not bad, [len(bad), bad[:4]])
        times.sort(); self.say("time to see the other page (with the lab's own delay)", "median %.2f s, worst %.2f s, loaded again %d of %d, slow %s" % (times[len(times) // 2], times[-1], fresh, count, slow[:5]))
        with LOCK:
            n = len([x for x in REQ if x[1].startswith(("/logout", "/api/logout"))]); wrong = [(x[1], x[3].split(".")[0]) for x in REQ if x[2] in order and x[3] and x[3].split(".")[0] != x[2] and not x[1].startswith("/login")]
        self.check("nobody asked the site to sign anyone out", n == 0, n); self.check("no request carried another account's login", not wrong, wrong[:5])
        st = self.state(); self.check("still one tab with four pages", st.get("tabs") == "1" and st.get("pages") == "4", st)
        self.say("memory after the switches", sum(v[1] for v in self.procs().values()), "before", mem0, self.tabs())
        # as fast as it goes
        seq = [IDS[rnd.choice(order)] for _ in range(29)] + [IDS["green"]]; self.cmd("fast", "|".join(seq)); time.sleep(6)
        st = self.state(); self.check("30 switches in 1.4 s: the last one counts", st.get("cur") == IDS["green"] and st.get("pages") == "4", st); self.everybody("after the fast ones", order)
        # asleep
        self.to("first"); self.cmd("sleep"); time.sleep(4); st = self.state(); self.check("the pages behind are asleep", st.get("live") == "1", st)
        t0 = time.time(); self.wait(lambda: len(self.tabs()) <= 2, 90, 3); self.say("page processes when the others sleep, after %d s" % (time.time() - t0), self.tabs())
        for w in ("red", "green", "blue"):
            r = self.to(w, 40); self.check("%s wakes up signed in, on the page that was left" % w, self.me(r, w) and r.get("path") == "/who", json.dumps(r))
        # the page's process dies
        adb("root"); time.sleep(3); adb("wait-for-device"); adb("reverse", "tcp:%d" % PORT, "tcp:%d" % PORT)
        for name, (pid, _) in self.tabs().items():
            self.sh("kill -9 %d" % pid)
        time.sleep(4); self.everybody("after every page process was killed", order)
        # the app dies, the device starts again
        self.to("red"); time.sleep(9); self.sh("am force-stop %s" % self.pkg); time.sleep(2); m = len(EV); self.start(); r = self.seen(m, 40)
        self.check("after the app was killed the tab comes back as red", self.me(r, "red"), json.dumps(r)); st = self.state(); self.check("... still one tab with four pages", st.get("tabs") == "1" and st.get("pages") == "4" and st.get("cur") == IDS["red"], st)
        self.everybody("after the app was killed", order, ses=False)
        self.crashes(); self.to("blue"); time.sleep(9); self.sh("sync"); adb("reboot"); time.sleep(25); adb("wait-for-device", t=300); self.wait(lambda: self.sh("getprop sys.boot_completed").strip() == "1", 300, 3); time.sleep(20); self.ready(); m = len(EV); self.start(); r = self.seen(m, 60)
        self.check("after the device started again the tab comes back as blue", self.me(r, "blue"), json.dumps(r)); self.everybody("after the device started again", order, ses=False); self.crashes()

    def control(self):
        self.install(self.a.new); self.start(); self.sh("run-as %s touch files/acc-control" % self.pkg); r = self.page("login", "first", how="go"); self.cmd("names", "%s=Red" % IDS["red"]); m = len(EV); self.cmd("switch", IDS["red"])
        r = self.wait(lambda: self.ev(m, what="start"), 40); self.check("without the separation the lab sees the first login in the second account", bool(r) and (r[0].get("cookie") or {}).get("tok") == "first", json.dumps(r[:1] if r else r))
        self.page("login", "red", how="go"); r = self.to("first"); self.check("... and the first account's login overwritten", bool(r) and (r.get("cookie") or {}).get("tok") == "red", json.dumps(r))

    # ---------------------------------------------------------- what opens from an account's page
    def tap(self, x=300, y=400):
        self.sh("input tap %d %d" % (x, y))

    def act(self, do, who):
        self.n += 1; n = str(self.n); m = len(EV); self.cmd("go", "-|%s/act?do=%s&as=%s&n=%s" % (HOST, do, who, n)); self.wait(lambda: self.ev(m, what="act", n=n), 30); time.sleep(1.2); self.tap(); return m, n

    def answer(self, yes=True):
        self.sh("am start -n %s/app.kestrel.browser.MainActivity --es kestrel_debug answer --es kestrel_arg %s >/dev/null" % (self.pkg, "yes" if yes else "no")); time.sleep(1)

    def saved(self, name, who, size, secs=90):
        def ok():
            o = self.sh("ls -l /sdcard/Download/ | grep '%s'" % name); f = re.findall(r"\s(\d+) \d{4}-\d\d-\d\d \d\d:\d\d (.+)$", o, re.M); g = [x for x in f if int(x[0]) == size or size == 0 and int(x[0]) > 0]
            return g and self.sh("head -c 16 '/sdcard/Download/%s'" % g[-1][1].strip()).strip()
        r = self.wait(ok, secs, 1.5); return r == "[%s]" % who, r or self.sh("ls -l /sdcard/Download/")

    def links(self):
        adb("root"); time.sleep(3); adb("wait-for-device"); self.ready(); self.install(self.a.new); self.start(); order = self.setup()
        for w in ("red", "first", "blue"):
            self.cmd("switch", IDS[w]); time.sleep(1)
            for do, what in (("blank", "a link that opens a new tab"), ("open", "a window opened by the page")):
                before = self.state(); m, n = self.act(do, w); r = self.wait(lambda: self.ev(m, what="who", n=n), 30); st = self.state()
                self.check("%s from %s's page is signed in as %s" % (what, w, w), bool(r) and self.is_all(r[0], w, ss=False) and st.get("cur") == IDS[w] and int(st.get("tabs", 0)) == int(before.get("tabs", 0)) + 1, [json.dumps(r[:1] if r else r), st]); self.sh("input keyevent KEYCODE_BACK"); time.sleep(1.5)
                self.cmd("switch", IDS[w]); time.sleep(0.5)
            m, n = self.act("popup", w); r = self.wait(lambda: self.ev(m, what="told", n=n), 30); time.sleep(3); st = self.state()
            self.check("a sign-in popup of %s's page sees %s, answers and closes; its page is in front again" % (w, w), bool(r) and r[0].get("d") == "popup sees " + w and st.get("cur") == IDS[w] and st.get("path", "").startswith("/act"), [r, st])
            m, n = self.act("form", w); r = self.wait(lambda: self.ev(m, what="posted", n=n), 30); self.check("a form sent from %s's page" % w, bool(r) and self.is_all(r[0], w, ss=False), json.dumps(r[:1] if r else r))
            m, n = self.act("file", w); time.sleep(2.5); self.answer(); self.check("a file saved from %s's page is %s's" % (w, w), *self.saved("acc", w, len(FILE) + 16)); self.sh("rm -f /sdcard/Download/*")
        # a link inside the page to another website stays in the account (that is how signing in with another website works); an address the person types goes to the ordinary login
        self.cmd("switch", IDS["red"]); time.sleep(1); m, n = self.act("away", "red"); r = self.wait(lambda: self.ev(m, what="who", n=n), 30); st = self.state(); self.check("a link to another website: still red's page, and that site knows nobody", bool(r) and self.is_none(r[0]) and st.get("cur") == IDS["red"], [json.dumps(r[:1] if r else r), st])
        self.page("who", "red", how="go"); before = self.state(); m = len(EV); self.cmd("typed", "http://127.0.0.1:%d/who?as=typed&n=t1" % PORT); r = self.wait(lambda: self.ev(m, what="who", n="t1"), 30); st = self.state()
        self.check("another website typed into red's tab opens with the ordinary login, in a tab of its own", bool(r) and st.get("cur") == "-" and st.get("path", "").startswith("/who?as=typed") and int(st.get("tabs", 0)) == int(before.get("tabs", 0)) + 1, [st, json.dumps(r[:1] if r else r)])
        self.sh("input keyevent KEYCODE_BACK"); time.sleep(2); st = self.state(); self.check("Back closes it and returns to red's page as it was", st.get("cur") == IDS["red"] and st.get("path") == before.get("path") and st.get("tabs") == before.get("tabs"), st)
        m = len(EV); self.cmd("typed", "%s/who?as=red&n=t2" % HOST); r = self.wait(lambda: self.ev(m, what="who", n="t2"), 30); self.check("the site itself typed into red's tab stays red", bool(r) and self.is_all(r[0], "red", ss=False), json.dumps(r[:1] if r else r))
        r = self.page("who", "private", how="priv", acc="-"); self.check("a private tab knows nobody", self.is_none(r), json.dumps(r)); self.check("... and has no account button", not self.find("Switch account", False), self.state()); self.cmd("back2"); time.sleep(1); self.check("... red's page has it", bool(self.find("Account Red on localhost. Switch account")), self.state())
        # a film for signed-in people only
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "testsrc=s=640x360:r=24:d=36", "-f", "lavfi", "-i", "sine=440:d=36", "-c:v", "libx264", "-preset", "ultrafast", "-g", "72", "-c:a", "aac", "-shortest", "-hls_time", "3", "-hls_playlist_type", "vod", "-hls_segment_filename", FILM + "/s%d.ts", FILM + "/index.m3u8"], check=True, timeout=120); parts = len([x for x in os.listdir(FILM) if x.endswith(".ts")])
        self.cmd("switch", IDS["blue"]); time.sleep(1); m, n = self.act("film", "blue"); time.sleep(4); self.sh("am start -n %s/app.kestrel.browser.MainActivity --es kestrel_debug videodl >/dev/null" % self.pkg); self.wait(lambda: [1 for x in self.health() if x[1] == "dialog"], 40, 1); time.sleep(1); self.answer()
        r = self.wait(lambda: [x for x in self.sh("ls -l /sdcard/Download/").splitlines() if ".mp4" in x and "pending" not in x], 90, 2)
        with LOCK:
            f = [x for x in REQ if x[1].startswith("/v/")]
        self.check("a video saved from blue's page: every part asked for with blue's login", bool(r) and len({x[1].split("?")[0] for x in f if "/v/s" in x[1]}) == parts and all(x[3].split(".")[0] == "blue" and not x[5] for x in f), [r, parts, len(f), sorted({x[3].split(".")[0] for x in f}), [x[3] for x in self.health() if x[2].startswith("videodl")]]); self.sh("rm -f /sdcard/Download/*")
        # the app dies in the middle of a download
        with LOCK:
            k = len(REQ)
        self.cmd("switch", IDS["red"]); time.sleep(1); m, n = self.act("big", "red"); time.sleep(2.5); self.answer(); time.sleep(3.5); self.sh("am force-stop %s" % self.pkg); time.sleep(2); self.start(); ok, r = self.saved("big", "red", 16 * 6 * 65536, 120)
        with LOCK:
            f = [x for x in REQ[k:] if x[1].startswith("/big")]
        self.check("a download of red's, the app killed in the middle: it goes on with red's login and the file is whole", ok and len(f) >= 2 and all(x[3].split(".")[0] == "red" and not x[5] for x in f), [r, [(x[1], x[3].split(".")[0]) for x in f][:8]])
        self.crashes()

    # ---------------------------------------------------------- what the review found
    def pixel(self, x=300, y=600):
        """The colour on the screen now."""
        d = adb("exec-out", "screencap", raw=True); w, h = int.from_bytes(d[0:4], "little"), int.from_bytes(d[4:8], "little"); o = len(d) - w * h * 4 + (y * w + x) * 4; return "#%02x%02x%02x" % tuple(d[o:o + 3])

    def extra(self):
        back = lambda: (self.sh("input keyevent KEYCODE_BACK"), time.sleep(1.8))
        self.install(self.a.new); self.start(); self.drawn(); r = self.page("login", "first", how="go"); time.sleep(3); grey = self.pixel(); self.check("the lab sees the page", grey not in ("#000000", self.pixel(300, 990)), grey); self.shot("page"); self.cmd("names", ";".join("%s=%s" % (IDS[w], w.capitalize()) for w in ("red", "green", "blue")))
        # a slow server: the page of the account that was left must not show under the other name
        SLOW[0] = 32; m = len(EV); t0 = time.time(); self.cmd("switch", IDS["red"]); seen = []
        for t in (3, 6, 10, 14, 17, 20, 25, 29):
            time.sleep(max(0.0, t0 + t - time.time())); seen.append((round(time.time() - t0, 1), self.pixel()))
            if t == 20:
                self.shot("slow-20s")
        SLOW[0] = 0; self.check("a slow new account: the page that was left never shows under its name", grey not in [x[1] for x in seen], [grey, seen]); r = self.wait(lambda: self.ev(m, what="start"), 60); self.check("... and its page comes", bool(r) and self.is_none(r[0]), json.dumps(r[:1] if r else r))
        r = self.page("login", "red", how="go"); self.check("sign in as red", self.is_all(r, "red", sw=False), json.dumps(r))
        # an account's page that stands on another site (in the middle of a sign-in there) comes back as it was
        m, n = self.act("away", "red"); self.wait(lambda: self.ev(m, what="who", n=n), 30); a = self.state(); self.to("first"); m = len(EV); self.cmd("switch", IDS["red"]); r = self.seen(m); st = self.state()
        self.check("red's page on another site comes back after a switch, not loaded again", r.get("ev") == "back" and r.get("n") == n and st.get("path") == a.get("path") and st.get("cur") == IDS["red"], [json.dumps(r), a.get("path"), st.get("path")]); back()
        # a jump that was stopped, opened with the small icon
        before = self.state(); m, n = self.act("jump", "red"); self.wait(lambda: [1 for x in self.health() if x[2] == "chip-show"], 10); self.cmd("chip"); r = self.wait(lambda: self.ev(m, what="who", n=n), 30); st = self.state()
        self.check("a stopped jump opened with the icon: still red, one more tab", bool(r) and st.get("cur") == IDS["red"] and int(st.get("tabs", 0)) == int(before.get("tabs", 0)) + 1, [st, before, [x[3] for x in self.health() if x[1] == "guard" or x[2] == "chipped"][-4:]]); back()
        # Home over an account's page
        self.cmd("switch", IDS["red"]); self.page("who", "red", how="go"); self.press("Home"); a = self.state(); self.cmd("switch", "-"); time.sleep(1.5); b = self.state(); self.cmd("switch", IDS["red"]); time.sleep(2); c = self.state()
        self.check("Home over red's page, first, then red again: red's page shows, not Home", a.get("home") == "true" and b.get("cur") == "-" and b.get("home") == "false" and c.get("cur") == IDS["red"] and c.get("home") == "false" and "/who" in c.get("path", ""), [a, b, c])
        self.press("Home"); self.press("Menu"); self.press("Accounts on this site"); self.press("Red, Using now"); time.sleep(1.5); st = self.state(); self.check("the account in use chosen on Home: its page shows", st.get("home") == "false" and st.get("cur") == IDS["red"], st)
        # no answer from the site: the error page, Back, and the error page again
        self.to("first"); DOWN[0] = True; self.cmd("switch", IDS["green"]); time.sleep(6); a = self.state(); self.shot("no-answer"); back(); b = self.state(); DOWN[0] = False
        self.cmd("switch", IDS["green"]); time.sleep(1.5); c = self.state(); self.check("no answer: an error page for green; Back returns to first; chosen again the message is still there", a.get("err") == "true" and a.get("cur") == IDS["green"] and b.get("cur") == "-" and b.get("err") == "false" and c.get("err") == "true" and c.get("cur") == IDS["green"], [a, b, c])
        m = len(EV); self.press("Try again"); r = self.wait(lambda: self.ev(m, what="start"), 40); st = self.state(); self.check("Try again opens the site as green", bool(r) and self.is_none(r[0]) and st.get("cur") == IDS["green"], [json.dumps(r[:1] if r else r), st]); r = self.page("login", "green", how="go"); self.check("sign in as green", self.is_all(r, "green", sw=False), json.dumps(r))
        # blocked requests
        self.to("first"); m = len(EV); self.cmd("go", "-|%s/ads?as=first" % HOST); self.wait(lambda: self.ev(m, what="ads"), 30); time.sleep(3); a = self.state(); self.cmd("switch", IDS["red"]); time.sleep(1); m = len(EV); self.cmd("go", "-|%s/ads?as=red" % HOST); self.wait(lambda: self.ev(m, what="ads"), 30); time.sleep(3); b = self.state(); self.cmd("switch", "-"); time.sleep(1.5); c = self.state()
        self.check("blocked requests count for the account whose page asked", int(a.get("ads", 0)) >= 3 and int(b.get("ads", 0)) >= 3 and c.get("ads") == a.get("ads"), [a.get("ads"), b.get("ads"), c.get("ads")])
        # the log-out fix of claude.ai: only the pages of the account that logs out are told
        self.page("who", "first", how="go"); self.cmd("close"); self.page("who", "first", how="go"); self.page("who", "red"); self.page("who", "red"); r = self.page("logout", "red", how="go"); time.sleep(3); w = [x[3] for x in self.health() if x[2].startswith("site-wipe")]
        self.check("red logs out with two of its pages open: both are told, first's page is not", self.is_none(r) and any("quiet-tabs=2" in x for x in w), [w, json.dumps(r)])
        r = self.page("who", "first", acc="-"); self.check("first is signed in as before", self.is_all(r, "first", ss=False), json.dumps(r)); r = self.page("who", "green"); self.check("green too", self.is_all(r, "green", ss=False), json.dumps(r))
        # the app ends with a private tab in front
        self.cmd("close"); time.sleep(1); self.page("who", "first", how="go"); self.cmd("switch", IDS["green"]); time.sleep(4); self.to("first"); self.page("who", "private", how="priv", acc="-"); time.sleep(9); self.sh("am force-stop %s" % self.pkg); time.sleep(2); self.start(); st = self.state()
        self.check("ended with a private tab in front: the tab comes back with the account that was in front", st.get("cur") == "-" and st.get("tabs") == "1" and st.get("pages") == "2" and st.get("shown") == "First", st); self.crashes()

    # ---------------------------------------------------------- the build the owner gets
    def release(self):
        self.pkg = self.pkg.replace(".debug", ""); REL[0] = True; go = "%s/app.kestrel.browser.MainActivity" % self.pkg; self.install(self.a.new); m = len(EV)
        self.sh("am start -n %s -a android.intent.action.VIEW -d '%s/login?as=first&n=r1' >/dev/null" % (go, HOST)); r = self.wait(lambda: self.ev(m, what="login", n="r1"), 60); self.check("sign in as first", bool(r) and self.is_all(r[0], "first", sw=False), json.dumps(r[:1] if r else r)); time.sleep(3)
        self.press("Menu"); self.press("Accounts on this site"); self.press("Add account"); time.sleep(1); m = len(EV); self.press("ADD"); r = self.wait(lambda: self.ev(m, what="relstart"), 40); self.check("the new account starts signed out", bool(r), r); time.sleep(2)
        m = len(EV); self.tap(); r = self.wait(lambda: self.ev(m, what="login", n="r2"), 40); self.check("sign in as work", bool(r) and self.is_all(r[0], "work", sw=False), json.dumps(r[:1] if r else r)); self.wait(lambda: self.ev(m, what="act", n="r3"), 40); time.sleep(3)
        with LOCK:
            k = len(REQ)
        self.tap(); time.sleep(3); self.press("DOWNLOAD") if self.find("DOWNLOAD") else None; ok, r = self.saved("acc", "work", len(FILE) + 16, 40)
        with LOCK:
            f = [(x[1], x[3].split(".")[0], x[5]) for x in REQ[k:] if x[1].startswith("/file")]
        self.check("a file for signed-in people saved from the new account's page is that account's, and the mark never reached the site", ok and bool(f) and all(x[1] == "work" and not x[2] for x in f), [r, f]); self.shot("release-download")
        time.sleep(9); self.sh("am force-stop %s" % self.pkg); time.sleep(2); m = len(EV); self.sh("am start -n %s >/dev/null" % go); time.sleep(12); p = self.find("Account Account 2 on localhost. Switch account"); self.check("after the app was killed the tab is still the new account's", bool(p), p)
        m = len(EV); self.press("Account Account 2 on localhost. Switch account"); self.press("Account 1", False); r = self.seen(m, 40); self.check("two taps: the first account, signed in", self.me(r, "first"), json.dumps(r)); self.crashes()

    # ---------------------------------------------------------- clearing
    def clear(self):
        self.install(self.a.new); self.start(); order = self.setup()
        self.page("logout", "green", how="go") if self.state().get("cur") == IDS["green"] else (self.to("green"), self.page("logout", "green", how="go"))
        r = self.page("who", "green", how="go"); self.check("green signed out by the site", self.is_none(r), json.dumps(r)); self.everybody("after green signed out", ["first", "red", "blue"])
        self.to("green"); self.page("login", "green", how="go"); self.everybody("after green signed in again", order)
        self.cmd("prefval", "network.cookie.maxNumber"); time.sleep(1.5); v = [x[3] for x in self.health() if x[2] == "prefval"]; self.check("room for the cookies of three more accounts", bool(v) and v[-1].endswith("=6000"), v[-1:])
        self.to("blue"); self.cmd("go", "-|%s/jar" % HOST); time.sleep(20); self.everybody("after 4500 more cookies in blue", order)
        # clear data, the site kept
        self.cmd("clear", "localhost"); self.wait(lambda: [1 for x in self.health() if x[2] == "cleared"], 90, 1); time.sleep(3); self.say("cleared", [x[3] for x in self.health() if x[2] == "cleared"])
        self.everybody("clear data, this site kept", order)
        # one account removed
        self.to("green"); m = len(EV); self.cmd("remove", IDS["green"]); time.sleep(5); st = self.state(); self.check("green is off the list and its page is gone", st.get("added") == "2" and st.get("cur") != IDS["green"] and st.get("tabs") == "1" and st.get("pages") == "3" and st.get("wiping") == "1", st)
        self.everybody("after green was removed", ["first", "red", "blue"]); r = self.page("who", "green"); self.check("nothing of green is left in the engine", self.is_none(r), json.dumps(r)); self.cmd("closeacct", IDS["green"])
        self.sh("am force-stop %s" % self.pkg); time.sleep(2); self.start(); time.sleep(32); st = self.state(); self.check("the next start finishes the removal", st.get("wiping") == "0", st); self.everybody("after the next start", ["first", "red", "blue"], ses=False)
        # clear data without keeping it
        self.cmd("clear", ""); time.sleep(8)
        for w in ("first", "red", "blue"):
            r = self.page("who", w); self.check("clear data, nothing kept: %s is signed out" % w, self.is_none(r), json.dumps(r))
        st = self.state(); self.check("the names are still there", st.get("added") == "2", st); self.crashes()

    # ---------------------------------------------------------- the screens, by finger
    def dump(self):
        for _ in range(4):
            self.sh("uiautomator dump /sdcard/u.xml", 40); x = self.sh("cat /sdcard/u.xml", 20)
            if "<node" in x:
                return x
            time.sleep(1)
        return ""

    def find(self, text, exact=True):
        for n in re.findall(r"<node [^>]*>", self.dump()):
            for a in ("content-desc", "text"):
                v = re.search(a + r'="([^"]*)"', n); v = v.group(1).replace("&apos;", "'").replace("&amp;", "&") if v else ""
                if v and (v == text if exact else text in v):
                    b = [int(z) for z in re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups()]; return ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2, b)
        return None

    def press(self, text, exact=True, wait=1.2):
        p = self.find(text, exact)
        if not p:
            self.check("on the screen: " + text, False, re.findall(r'(?:content-desc|text)="([^"]+)"', self.dump())[:60]); return None
        self.tap(p[0], p[1]); time.sleep(wait); return p

    def shot(self, name):
        """A picture of the screen: a file for the run's pictures, and as text in the log (a session that can read the log only sees it too). The pages are made up."""
        d = adb("exec-out", "screencap", "-p", raw=True); o = os.path.join(self.a.out, "shots"); os.makedirs(o, exist_ok=True); open(os.path.join(o, name + ".png"), "wb").write(d); t = base64.b64encode(d).decode()
        for k in range(0, len(t), 12000):
            print("==PIC %s %d %s" % (name, k // 12000, t[k:k + 12000]), flush=True)

    def write(self, text):
        self.sh("input keyevent KEYCODE_MOVE_END"); self.sh("input keyevent " + " ".join(["67"] * 26)); self.sh("input text " + text.replace(" ", "%s")); time.sleep(0.6)

    def ui(self):
        self.install(self.a.new); self.start(); self.drawn(); r = self.page("login", "first", how="go"); time.sleep(2); self.shot("1-one-account"); st = self.state(); self.check("one account: no button", st.get("shown") == "null" and not self.find("Switch account", False), st)
        self.press("Menu"); self.shot("2-menu"); self.press("Accounts on this site"); self.shot("3-list-one"); self.press("Add account"); time.sleep(1); self.shot("4-add"); 
        p = self.find("Account 2"); self.check("the new name is filled in", bool(p), p)
        if p:
            self.tap(p[0], p[1]); self.write("Work")
        self.shot("5-add-typed"); m = len(EV); self.press("ADD"); r = self.wait(lambda: self.ev(m, what="start"), 40); self.check("the site's start page, signed out", bool(r) and self.is_none(r[0]), json.dumps(r[:1] if r else r)); time.sleep(1); self.shot("6-new-account")
        st = self.state(); self.check("the bar says Work", st.get("shown") == "Work" and bool(self.find("Account Work on localhost. Switch account")), st)
        m = len(EV); self.cmd("go", "-|%s/login?as=work&n=w1" % HOST); self.wait(lambda: self.ev(m, what="login", n="w1"), 30); time.sleep(4); self.shot("7-work-signed-in")
        m = len(EV); self.press("Account Work on localhost. Switch account"); self.shot("8-list-two"); self.press("Account 1", False); r = self.seen(m); self.check("two taps: the first account's page is back, signed in", self.me(r, "first"), json.dumps(r)); time.sleep(1); self.shot("9-back-to-first")
        m = len(EV); self.press("Account Account 1 on localhost. Switch account"); self.press("Work", False); r = self.seen(m); self.check("two taps back: Work's page as it was left", self.me(r, "work") and r.get("ev") == "back", json.dumps(r))
        # rename
        self.press("Account Work on localhost. Switch account"); self.press("Rename or remove Work"); self.shot("10-more"); self.press("Rename"); self.write("Office"); self.shot("11-rename"); self.press("SAVE"); time.sleep(1); st = self.state(); self.check("renamed", st.get("shown") == "Office", st); r = self.page("who", "work", how="go"); self.check("renaming signs nobody out", self.is_all(r, "work", ss=False), json.dumps(r))
        # tab list
        self.press("Tabs", False); time.sleep(1.5); self.shot("12-tab-list"); self.check("the tab's card names the account", bool(self.find("Office")), None); self.sh("input keyevent KEYCODE_BACK"); time.sleep(1)
        # remove
        self.press("Account Office on localhost. Switch account"); self.press("Rename or remove Office"); self.press("Remove account"); self.shot("13-remove"); m = len(EV); self.press("REMOVE"); time.sleep(4); st = self.state()
        self.check("removed: the tab is back with the first account and the button is gone", st.get("added") == "0" and st.get("cur") == "-" and st.get("shown") == "null" and st.get("tabs") == "1", st); r = self.page("who", "first", how="go"); self.check("the first account is still signed in", self.is_all(r, "first", ss=False), json.dumps(r))
        # three and twenty
        self.cmd("names", "%s=Work;%s=A rather long name here" % (IDS["red"], IDS["green"])); self.cmd("switch", IDS["green"]); time.sleep(4); self.shot("14-long-name"); self.press("Switch account", False); self.shot("15-list-three"); self.sh("input keyevent KEYCODE_BACK"); time.sleep(1)
        self.cmd("names", ";".join("%s=Account number %d" % ("a%011d" % i, i) for i in range(2, 21))); self.cmd("switch", "a00000000015"); time.sleep(4); self.press("Switch account", False); time.sleep(1); self.shot("16-list-twenty"); self.check("a long list opens where the account in use is", bool(self.find("Account number 15", False)), None); self.sh("input keyevent KEYCODE_BACK"); time.sleep(1)
        self.sh("settings put system accelerometer_rotation 0"); self.sh("settings put system user_rotation 1"); time.sleep(4); self.shot("17-wide"); self.press("Switch account", False); self.shot("18-wide-list"); self.sh("settings put system user_rotation 0"); time.sleep(2); self.crashes()

    # ---------------------------------------------------------- app updates
    def update(self):
        self.install(self.a.old); self.start(); self.n += 1; m = len(EV); self.sh("am start -n %s/app.kestrel.browser.MainActivity --es kestrel_debug normtab --es kestrel_arg '%s/login?as=first&n=u1' >/dev/null" % (self.pkg, HOST)); r = self.wait(lambda: self.ev(m, what="login", n="u1"), 40)
        self.check("the release before: signed in", bool(r) and self.is_all(r[0], "first", sw=False), json.dumps(r[:1] if r else r)); time.sleep(10); self.say("old version", self.sh("dumpsys package %s | grep versionCode" % self.pkg).strip())
        self.sh("am force-stop %s" % self.pkg); self.install(self.a.new); m = len(EV); self.start(); self.say("this version", self.sh("dumpsys package %s | grep versionCode" % self.pkg).strip()); r = self.seen(m, 40); self.check("after the update the saved tab is signed in as before", self.me(r, "first"), json.dumps(r))
        r = self.page("who", "first"); self.check("the old login is the first account", self.is_all(r, "first", ss=False, ses=False), json.dumps(r)); st = self.state(); self.check("... and nothing new is on the screen", st.get("shown") == "null" and st.get("added") == "0", st)
        self.cmd("close"); time.sleep(1); order = self.setup(("red", "green")); self.to("green"); time.sleep(10)
        self.install(self.a.newer); m = len(EV); self.start(); self.say("the next version", self.sh("dumpsys package %s | grep versionCode" % self.pkg).strip()); r = self.seen(m, 40); self.check("the next update: the tab comes back as green", self.me(r, "green"), json.dumps(r)); st = self.state(); self.check("... with all accounts", st.get("added") == "2" and st.get("shown") == "Green" and st.get("pages") == "3", st)
        self.everybody("after two updates", order, ses=False); self.crashes()

    # ---------------------------------------------------------- what it costs
    def cost(self):
        """Three starts without an added account and three with three that are not open, on the same page; the middle one of each counts (one start alone differs by 20 MB and by five times in processor time)."""
        self.install(self.a.new); self.start(); self.page("login", "first", how="go"); mb, cpu = {}, {}
        stat = lambda: {k: sum(int(x) for x in self.sh("cat /proc/%d/stat" % v[0]).split()[13:15]) for k, v in self.procs().items()}; mid = lambda v: sorted(v)[len(v) // 2]

        def rounds(name):
            t = []
            for _ in range(3):
                time.sleep(9); self.sh("am force-stop %s" % self.pkg); time.sleep(2); self.start(); time.sleep(70); a = stat(); time.sleep(60); b = stat(); p = self.procs()
                mb.setdefault(name, []).append(sum(x[1] for x in p.values())); cpu.setdefault(name, []).append(sum(b.values()) - sum(a.get(k, 0) for k in b)); t.append(len(self.tabs())); self.say(name, "%d MB, %d hundredths of a second in a minute at rest" % (mb[name][-1], cpu[name][-1]), p)
            return t
        base = rounds("no added account"); self.setup(); time.sleep(6); self.say("four accounts awake in one tab", self.procs()); self.to("first"); self.cmd("sleep"); time.sleep(30); self.say("the other three asleep", self.procs())
        for w in ("red", "green", "blue"):
            self.cmd("closeacct", IDS[w])
        time.sleep(2); t = rounds("three added accounts, none open")
        self.check("accounts that aren't open have no process", max(t) == max(base), [t, base]); x, y = ([mid(v[k]) for k in ("no added account", "three added accounts, none open")] for v in (mb, cpu))
        self.check("... use no memory (MB)", x[1] <= x[0] + 12, [x, mb]); self.check("... and no processor time", y[1] <= max(y[0] * 1.3, max(cpu["no added account"])) + 20, [y, cpu]); self.crashes()


def main():
    p = argparse.ArgumentParser(); p.add_argument("--patch", action="store_true"); p.add_argument("--repo-root", default="."); p.add_argument("--old", default=""); p.add_argument("--new", default=""); p.add_argument("--newer", default="")
    p.add_argument("--pkg", default="app.kestrel.browser.gecko.debug"); p.add_argument("--part", default="proof"); p.add_argument("--out", default="."); a = p.parse_args()
    if a.patch:
        return patch(a.repo_root, a.part)
    os.makedirs(a.out, exist_ok=True); s = S(("127.0.0.1", PORT), H); threading.Thread(target=s.serve_forever, daemon=True).start()
    lab = Lab(a); lab.ready(); lab.fresh()
    try:
        getattr(lab, a.part)()
    except Exception as e:                                                          # what was found so far still counts
        import traceback
        traceback.print_exc(); lab.bad.append("the lab stopped: %r" % e)
    lab.say("RESULT part=%s passed=%d failed=%d %s" % (a.part, lab.good, len(lab.bad), lab.bad)); sys.exit(1 if lab.bad else 0)


if __name__ == "__main__":
    main()
