#!/usr/bin/env python3
"""LV1 (owner 2026-12-25): "it begins to load the last page I went to before the home page ... It should immediately load the new page" and "Any time I press back, go to a new page or the home page ... it should immediately
stop loading the prior page. No cpu or internet"; an app switch lets the page in front finish, closing stops everything. The release before (alpha171, from 02:00Z on 2026-12-26 alpha172) and this code, one after the other on one emulator, real engine.

  python3 -I tools/emu/lv1lab.py --patch --repo-root DIR           on the runner, before each debug APK is built: a debug-only broadcast presses Home / opens an address / Back the way the buttons do (never committed)
  python3 -u -I tools/emu/lv1lab.py --old A.apk --new B.apk --pkg app.kestrel.browser.gecko.debug --part frames|leave|away|back|speed|eyes --out DIR [--only text]

frames  the screen is filmed (screenrecord) from Home to the new page: how long is the old page (magenta), a cover with its picture, a blank and the new page (green) to be seen?
leave   what the old page still does after Home, Home + a new page, a new address, a tapped link, Back: requests by kind, bytes, processor time of the page process, in windows after the moment of leaving
away    app switch, screen off, swiped away: does a page that is still loading get done, does it go quiet then, is anything left after the swipe
back    does everything still work: Back from Home, Back from the new page (the same live document?), typed text, pages cut while they loaded, downloads, empty answers, errors, uploads, a running answer
speed   Home to a new page: the request, the first content, the first frame; Back from Home (medians)
Printed between ==LV1 markers. x86 emulator: only the differences inside one run count. Standard library only.
"""
import argparse, base64, hashlib, http.server, json, os, random, re, socketserver, statistics, struct, subprocess, sys, threading, time, urllib.parse, zlib

PORT = 8088
HOST = "http://localhost:%d" % PORT
LOGPORT = 8089                          # the pages report here: a browser opens six connections to one address at most, and a page whose pictures use all six could not speak until they are done
EV, REQ, BYTES = [], [], []             # (host time, dict) from the pages; (host time, page id, kind, path) of every request; (host time, page id, kind, n) of every piece of a body that was written or read
LOCK = threading.Lock()
FONT = [b""]                          # a real font file, read from the emulated phone


def png(w, h, rgb, level=6):
    """A real PNG of w x h from raw RGB bytes."""
    def part(k, d):
        return struct.pack(">I", len(d)) + k + d + struct.pack(">I", zlib.crc32(k + d))
    return b"\x89PNG\r\n\x1a\n" + part(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)) + part(b"IDAT", zlib.compress(b"".join(b"\0" + rgb[y * w * 3:(y + 1) * w * 3] for y in range(h)), level)) + part(b"IEND", b"")


NOISE = png(320, 256, random.Random(1).randbytes(320 * 256 * 3))   # 240 KB that no decoder can finish early (the engine ends a small picture with padding after its first bytes)

# ------------------------------------------------------------------ the pages
HEAD = """<!doctype html><html><head><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1"><title>%(n)s</title>
<style>html,body{margin:0;background:%(c)s;color:%(t)s;font:700 40px sans-serif}p{margin:0;padding:24px}a{color:inherit;display:block;height:220px;line-height:200px;padding-left:24px}input{font-size:30px;width:80%%;margin:20px}</style></head><body>
<a href="%(next)s">%(n)s link</a><input id=i><div id=x></div>
<script>
var P=%(pj)s,ID=%(ij)s,TOK=Math.random().toString(36).slice(2,9),ticks=0,W={};
function L(k,o){o=o||{};o.k=k;o.p=P;o.id=ID;o.tok=TOK;o.t=Date.now();o.v=document.visibilityState;try{navigator.sendBeacon('http://localhost:8089/log',JSON.stringify(o))}catch(e){}}
function U(p){return p+(p.indexOf('?')<0?'?':'&')+'p='+ID+'-'+P+'&r='+Math.random().toString(36).slice(2)}
addEventListener('pageshow',function(e){var a=ticks;L('show',{ps:e.persisted?1:0});setTimeout(function(){L('alive',{d:ticks-a,ps:e.persisted?1:0,text:document.getElementById('i').value,im:imgs(),w:JSON.stringify(W)})},900)});
addEventListener('pagehide',function(e){L('hide',{ps:e.persisted?1:0})});
if(location.search.indexOf('q=1')<0)document.addEventListener('visibilitychange',function(){L('vis',{text:document.getElementById('i').value,im:imgs(),half:half(),w:JSON.stringify(W),ticks:ticks})});
document.addEventListener('load',function(e){if(e.target.localName==='img')e.target.whole=1},true);document.addEventListener('error',function(e){if(e.target.localName==='img')e.target.whole=0},true);
function imgs(){var a=document.images,g=0;for(var i=0;i<a.length;i++)if(a[i].complete&&a[i].naturalWidth&&a[i].whole&&a[i].currentSrc.slice(0,5)!=='data:')g++;return g+'/'+a.length}
function half(){var a=document.images,g=0;for(var i=0;i<a.length;i++)if(a[i].complete&&a[i].naturalWidth&&!a[i].whole)g++;return g}
setInterval(function(){ticks++},100);
try{new PerformanceObserver(function(l){l.getEntries().forEach(function(e){if(e.name==='first-contentful-paint')L('fcp',{at:Math.round(performance.timeOrigin+e.startTime)})})}).observe({type:'paint',buffered:true})}catch(e){}
addEventListener('load',function(){L('load',{im:imgs()})});document.addEventListener('DOMContentLoaded',function(){L('dcl')});
if(location.search.indexOf('bt=1')>0)setInterval(function(){L('beat',{text:document.getElementById('i').value,im:imgs(),w:JSON.stringify(W),ticks:ticks})},700);
L('start');
</script>
"""
TAIL = "".join("<p>%s line %d</p>" % ("%(n)s", i) for i in range(14))
KINDS = {
    "static": "",
    # finished, but busy in every ordinary way: a timer poll, a poll that starts the next one from the answer, a socket and live messages with data all the time, a worker that polls, a canvas and a style that move, a script that burns 40 %
    "busy": """<canvas id=cv width=300 height=60></canvas><style>@keyframes m{to{transform:translateX(200px)}}#mv{width:60px;height:30px;background:#ff50ff;animation:m 1s infinite alternate}</style><div id=mv></div><script>
addEventListener('load',function(){setTimeout(function(){
setInterval(function(){fetch(U('/tick?k=timer')).catch(function(){})},300);
(async function(){for(;;){try{await fetch(U('/tick?k=chain&ms=300'))}catch(e){await new Promise(function(r){setTimeout(r,500)})}}})();
(function ws(){var s=new WebSocket('ws://'+location.host+U('/ws'));s.onclose=function(){setTimeout(ws,500)};W.ws=0;s.onmessage=function(){W.ws++}})();
var es=new EventSource(U('/sse'));es.onmessage=function(){};
new Worker(URL.createObjectURL(new Blob(['setInterval(function(){fetch("'+location.origin+U('/tick?k=worker')+'").catch(function(){})},400)'])));
var c=document.getElementById('cv').getContext('2d'),q=0;(function f(){q=(q+3)%300;c.fillStyle='#ff00ff';c.fillRect(0,0,300,60);c.fillStyle='#ff80ff';c.fillRect(q,0,20,60);requestAnimationFrame(f)})();
setInterval(function(){var e=performance.now()+40;while(performance.now()<e);},100);
},300)});</script>""",
    # finished and quiet, only timers: what most pages are
    "timers": "<script>addEventListener('load',function(){setInterval(function(){fetch(U('/tick?k=timer')).catch(function(){})},500)});</script>",
    # the page is there, 24 pictures and a script are still on their way (6 at a time, about 60 KB/s each)
    "pics": "<script>for(var i=0;i<24;i++){var m=new Image();m.width=20;m.src=U('/slow?k=pic&kb=240');document.getElementById('x').appendChild(m)}var s=document.createElement('script');s.src=U('/slow?k=js&kb=60');document.head.appendChild(s);window.late=function(){W.late=1}</script>",
    "pics4": "<script>W.late=1;addEventListener('load',function(){W.ld=(W.ld||0)+1});function N(){return U('/slow?k=pic&kb=240')}for(var i=0;i<6;i++){var m=new Image();m.width=20;m.srcset=N()+' 1x';m.src=N();var n=new Image();n.width=20;n.sizes='100px';n.srcset=N()+' 200w, '+N()+' 400w';n.src=N();var q=document.createElement('picture'),s=document.createElement('source'),o=new Image();o.width=20;s.srcset=N();q.appendChild(s);q.appendChild(o);o.src=N();var x=document.getElementById('x');x.appendChild(m);x.appendChild(n);x.appendChild(q)}</script>",
    "late": "<script>window.late=function(){W.late=1;W.whole=1};var s=document.createElement('script');s.src=U('/slow?k=js&kb=240');document.head.appendChild(s)</script>",
    "font": "<p style='font-family:LF'>letters</p><script>W.late=1;document.head.appendChild(document.createElement('style')).textContent=\"@font-face{font-family:LF;src:url('\"+U('/font')+\"')}\";function F(){document.fonts.forEach(function(f){W.font=f.status})}setInterval(F,300);addEventListener('visibilitychange',F,true);for(var i=0;i<4;i++){var m=new Image();m.width=20;m.src=U('/slow?k=pic&kb=240');document.getElementById('x').appendChild(m)}</script>",
    "pics3": "<script>W.late=1;addEventListener('load',function(){W.ld=(W.ld||0)+1});function A(top){var m=new Image();m.width=20;if(top){m.style.cssText='display:block;margin-top:900px'}document.getElementById('x').appendChild(m);return m}for(var i=0;i<12;i++)(function(m){m.onload=function(){m.onload=null;m.src=U('/slow?k=pic&kb=240')};m.src='data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7'})(A(0));for(i=0;i<6;i++)A(1).src=U('/slow?k=pic&kb=240')</script>",
    "pics2": "<script>W.late=1;addEventListener('load',function(){W.ld=(W.ld||0)+1});for(var i=0;i<24;i++){var m=new Image();m.width=20;m.src=U('/slow?k=pic&kb=240');document.getElementById('x').appendChild(m)}</script>",
    # loads itself again every 4 seconds, the way news and score pages do
    "refresh": "<script>addEventListener('load',function(){setTimeout(function(){location.reload()},4000)});</script>",
    # a page that has settled except for one advert that never comes
    "ad": "<script>var f=document.createElement('iframe');f.src=U('/hang?k=ad');f.width=10;f.height=10;document.getElementById('x').appendChild(f);</script>",
    # an app page: load is over at once, then it fetches its content step by step (with timers and a worker in between), the way a chat page or a video site does
    "app": """<script>addEventListener('load',function(){(async function(){for(var n=1;n<=8;n++){await new Promise(function(r){setTimeout(r,150)});await (await fetch(U('/slow?k=step&kb=30&n='+n))).text();
if(n===4)await new Promise(function(r){var w=new Worker(URL.createObjectURL(new Blob(['setTimeout(function(){postMessage(1)},200)'])));w.onmessage=r});
var d=document.createElement('p');d.textContent='step '+n;document.getElementById('x').appendChild(d);W.step=n}L('done',{step:n-1})})()});</script>""",
    # an upload that the person started, and an answer that is being written (POST, event stream), like a chat
    "work": """<script>addEventListener('load',function(){var b=new Uint8Array(3000000);
fetch(U('/up'),{method:'POST',body:b}).then(function(r){return r.text()}).then(function(t){W.up=t;L('up',{r:t})},function(e){W.up='FAILED';L('up',{r:'FAILED '+e})});
fetch(U('/answer'),{method:'POST',body:'q'}).then(async function(r){var rd=r.body.getReader(),n=0;for(;;){var x=await rd.read();if(x.done)break;n+=x.value.length;W.ans=n}W.ans='whole '+n;L('answer',{r:W.ans})}).catch(function(e){W.ans='FAILED';L('answer',{r:'FAILED '+e})})});</script>""",
    # asks for something whenever it becomes visible again
    # a form that the person sends; the answer comes slowly
    "form": "<form method=post action='/old?id=0&k=doc&d=1'><input type=hidden name=a value=1><button style='width:300px;height:120px'>send</button></form><script>document.forms[0].action='/old?id='+ID+'&k=doc&d=1&bt=1'</script>",
    "vis": "<script>document.addEventListener('visibilitychange',function(){if(!document.hidden)fetch(U('/tick?k=visible')).catch(function(){})});</script>",
}
COLORS = {"old": ("#ff00ff", "#300030"), "older": ("#0000ff", "#c0c0ff"), "new": ("#00e000", "#003000"), "newer": ("#00e000", "#003000")}


class H(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *a):
        pass

    def _send(self, d, ct="text/html; charset=utf-8", code=200, cache="no-store", more=()):
        self.send_response(code); self.send_header("Content-Type", ct); self.send_header("Content-Length", str(len(d))); self.send_header("Cache-Control", cache)
        for k, v in more:
            self.send_header(k, v)
        self.end_headers(); self.wfile.write(d)

    def _note(self, q, kind):
        with LOCK:
            REQ.append((time.time(), q.get("p", ""), kind, self.path[:90]))

    def _b(self, q, kind, n):
        with LOCK:
            BYTES.append((time.time(), q.get("p", ""), kind, n))

    def _chunks(self, it, ct, q, kind):
        self.send_response(200); self.send_header("Content-Type", ct); self.send_header("Transfer-Encoding", "chunked"); self.send_header("Cache-Control", "no-store"); self.end_headers()
        for d in it:
            self.wfile.write(b"%x\r\n" % len(d) + d + b"\r\n"); self.wfile.flush(); self._b(q, kind, len(d))
        self.wfile.write(b"0\r\n\r\n"); self.wfile.flush()

    def do_POST(self):
        u = urllib.parse.urlparse(self.path); q = dict(urllib.parse.parse_qsl(u.query)); n = int(self.headers.get("Content-Length") or 0)
        try:
            if u.path == "/up":
                self._note(q, "up"); left = n
                while left > 0:
                    d = self.rfile.read(min(32768, left)); left -= len(d)
                    if not d:
                        raise ConnectionResetError
                    self._b(q, "up", len(d)); time.sleep(0.08)
                return self._send(b"whole", "text/plain")
            raw = self.rfile.read(n)
            if u.path == "/old":                                                     # the page that answers a form
                self._note(q, "form"); q["p"] = q.get("id", "0") + "-old"; time.sleep(float(q.get("d", "0"))); return self._page("old", q)
            if u.path == "/answer":
                self._note(q, "answer")

                def it():
                    for k in range(60):
                        time.sleep(0.15); yield b"data: word %02d\n\n" % k
                return self._chunks(it(), "text/event-stream", q, "answer")
            m = json.loads(raw.decode("utf-8", "replace"))
            with LOCK:
                EV.append((time.time(), m))
            self._send(b"", "text/plain")
        except (OSError, ValueError):
            self.close_connection = True

    def do_GET(self):
        u = urllib.parse.urlparse(self.path); q = dict(urllib.parse.parse_qsl(u.query)); p = u.path
        try:
            if p in ("/old", "/older", "/new", "/newer"):
                q["p"] = q.get("id", "0") + "-" + p[1:]; self._note(q, "page"); time.sleep(float(q.get("d", "0")))
                return self._page(p[1:], q)
            if p == "/tick":
                self._note(q, q.get("k", "tick")); time.sleep(float(q.get("ms", "0")) / 1000.0); return self._send(b"{}", "application/json", more=[("Access-Control-Allow-Origin", "*")])
            if p == "/slow":                                                         # a file that comes at about 60 KB/s
                self._note(q, q.get("k")); kb = int(q.get("kb", "60")); js = q.get("k") == "js"
                body = (b"window.late();/*" + b"x" * (kb * 1024 - 18) + b"*/") if js else NOISE if q.get("k") == "pic" else b"y" * (kb * 1024)
                self.send_response(200); self.send_header("Content-Type", "text/javascript" if js else "image/png" if q.get("k") == "pic" else "text/plain"); self.send_header("Content-Length", str(len(body))); self.send_header("Cache-Control", "max-age=600"); self.end_headers()
                for o in range(0, len(body), 6144):
                    self.wfile.write(body[o:o + 6144]); self.wfile.flush(); self._b(q, q.get("k"), len(body[o:o + 6144])); time.sleep(0.1)
                return
            if p == "/font":                                                         # a web font that comes slowly
                body = FONT[0]
                self.send_response(200); self.send_header("Content-Type", "font/ttf"); self.send_header("Content-Length", str(len(body))); self.send_header("Cache-Control", "max-age=600"); self.end_headers()
                for o in range(0, len(body), len(body) // 40 + 1):
                    self.wfile.write(body[o:o + len(body) // 40 + 1]); self.wfile.flush(); time.sleep(0.1)
                return
            if p == "/hang":
                self._note(q, q.get("k", "hang")); time.sleep(90); return self._send(b"", "text/plain")
            if p == "/sse":
                self._note(q, "sse"); return self._chunks((time.sleep(0.2) or b"data: %s\n\n" % (b"m" * 200) for _ in range(900)), "text/event-stream", q, "sse")
            if p == "/ws":
                return self._ws(q)
            if p == "/file":
                self._note(q, "file"); time.sleep(0.4); return self._send(b"z" * 3000, "application/octet-stream", more=[("Content-Disposition", "attachment; filename=lv1.bin")])
            if p == "/empty":
                self._note(q, "empty"); time.sleep(0.4); self.send_response(204); self.send_header("Content-Length", "0"); self.end_headers(); return
            if p == "/jump":
                self._note(q, "jump"); time.sleep(0.3); self.send_response(302); self.send_header("Location", "/new?id=%s&d=0.5" % q.get("id", "0")); self.send_header("Content-Length", "0"); self.end_headers(); return
            return self._send(b"no", "text/plain", 404)
        except OSError:
            self.close_connection = True

    def _page(self, name, q):
        c, t = COLORS[name]; i = q.get("id", "0"); nxt = {"older": "/old", "old": "/new", "new": "/newer"}.get(name, "/new") + "?id=" + i + "&" + q.get("nx", "")
        f = dict(n=name.upper(), c=c, t=t, next=nxt, pj=json.dumps(name), ij=json.dumps(i)); body = HEAD % f + KINDS.get(q.get("k", "static"), "") + TAIL % f
        cache = "no-store" if q.get("cc") == "no" else "max-age=600"
        if q.get("k") == "doc":                                                       # the page's own html comes for 15 s: a third at once, then line by line
            d = [body.encode()] + [("<p>%s more %d</p>" % (f["n"], k)).encode() for k in range(75)] + [b"<script>W.whole=1;L('done')</script>"]
            return self._chunks((x for k, x in enumerate(d) if not k or not time.sleep(0.2)), "text/html; charset=utf-8", q, "html")
        d = body.encode(); self._send(d, cache=cache); self._b(q, "html", len(d))

    def _ws(self, q):
        self._note(q, "ws"); acc = base64.b64encode(hashlib.sha1((self.headers.get("Sec-WebSocket-Key", "") + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").encode()).digest()).decode()
        self.send_response(101); self.send_header("Upgrade", "websocket"); self.send_header("Connection", "Upgrade"); self.send_header("Sec-WebSocket-Accept", acc); self.end_headers(); self.close_connection = True; gone = threading.Event()

        def rd():
            try:
                while True:
                    h = self.rfile.read(2)
                    if len(h) < 2:
                        break
                    ln = h[1] & 127; mask = self.rfile.read(4); b = bytes(x ^ mask[k % 4] for k, x in enumerate(self.rfile.read(ln)))
                    if h[0] & 15 == 8:
                        self.wfile.write(struct.pack("BB", 0x88, len(b)) + b); self.wfile.flush(); break
            except OSError:
                pass
            gone.set()
        threading.Thread(target=rd, daemon=True).start(); m = b"w" * 120
        while not gone.wait(0.2):
            self.wfile.write(struct.pack("BB", 0x81, len(m)) + m); self.wfile.flush(); self._b(q, "ws", len(m))


class S(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True; allow_reuse_address = True; request_queue_size = 128

    def handle_error(self, request, client_address):
        pass


# ------------------------------------------------------------------ the lab-only patch (both builds get the same)
CMD = '''
        run {                                                                      // LV1 lab only: am broadcast does not pause the screen, am start does
            val r = object : android.content.BroadcastReceiver() {
                override fun onReceive(c: android.content.Context, i: Intent) {
                    val arg = i.getStringExtra("arg") ?: ""; val what = i.getStringExtra("cmd") ?: ""; val t = current
                    Health.log("lab", what, "id=" + (i.getStringExtra("n") ?: ""))
                    when (what) {
                        "home" -> onHome(); "submit" -> onSubmit(arg); "back" -> onBack(); "forward" -> onForward(); "reload" -> onReloadOrStop()
                        "priv" -> { val p = newTabInternal(null, privateTab = true); show(p); navigateTo(p, arg) }
                        "norm" -> { val p = newTabInternal(null, privateTab = false); show(p); navigateTo(p, arg) }
                        "close" -> { for (x in tabs.toList()) doCloseTab(x) }
                        "switch" -> tabs.getOrNull(arg.toIntOrNull() ?: 0)?.let { show(it) }
                        "soft" -> { prefs.labSoft = true; prefs.drawTrial = 0; prefs.drawTrialStart = 0L }
                    }
                    Health.log("lab", "state", "home=${t?.showHome} new=${t?.isNewTab} loading=${t?.loading} session=${t?.session != null} error=${t?.error != null} canBack=${t?.canGoBack} curtain=${curtainTab != null} cover=${restoringTab != null} tabs=${tabs.size} url=${t?.url?.substringAfter("//")?.substringAfter('/')?.take(40)}")
                }
            }
            registerReceiver(r, android.content.IntentFilter("app.kestrel.browser.LV1"))
        }
'''


def patch(root):
    b = os.path.join(root, "geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt"); t = open(b).read(); k = "        debugTouch = app.kestrel.browser.web.DebugTouch.attach(this)"
    assert t.count(k) == 1, "the debug touch line moved"
    e = t.index("\n", t.index(k)); open(b, "w").write(t[:e] + CMD + t[e:])
    g = os.path.join(root, "geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt"); t = open(g).read()
    old = '"env:\\n  MOZ_LOG: \\"$it\\"\\n  MOZ_LOG_FILE: \\"" + File(ctx.filesDir, "gecko-moz.log").path + "\\"\\n"'                                                # (as in ib2lab: the engine's log goes to logcat, part back+log reads it there)
    assert t.count(old) == 1, "the MOZ_LOG line moved"
    open(g, "w").write(t.replace(old, '"env:\\n  MOZ_LOG: \\"$it\\"\\n"')); print("LV1 lab patch applied in " + root)


# ------------------------------------------------------------------ the driver
def adb(*a, t=60, raw=False):
    try:
        r = subprocess.run(["adb", *a], capture_output=True, timeout=t); return r.stdout if raw else (r.stdout + r.stderr).decode("utf-8", "replace")
    except subprocess.TimeoutExpired:
        return b"" if raw else "TIMEOUT"


def med(v):
    return round(statistics.median(v)) if v else None


class Lab:
    def __init__(self, a):
        self.a = a; self.pkg = a.pkg; self.n = 0; self.build = ""; self.rows = []; self.skew = 0.0; FONT[0] = adb("exec-out", "cat", "/system/fonts/Roboto-Regular.ttf", raw=True)
        self.say("font file: %d KB" % (len(FONT[0]) // 1024))

    def say(self, *x):
        print("==LV1", *x, flush=True)

    def sh(self, c, t=60):
        return adb("shell", c, t=t)

    def clock(self):
        """Device clock minus host clock, from the quickest of eight questions."""
        best = None
        for _ in range(8):
            a = time.time(); s = self.sh("echo $EPOCHREALTIME").strip(); b = time.time()
            if not re.match(r"^\d+\.\d+$", s):
                a = time.time(); s = self.sh("date +%s.%N").strip(); b = time.time()
            try:
                d = float(s) - (a + b) / 2
            except ValueError:
                continue
            if best is None or b - a < best[0]:
                best = (b - a, d)
        self.skew = best[1] if best else 0.0; return best

    def cmd(self, what, arg=""):
        """Presses a button of the app. Returns the host time at which the app got it."""
        self.n += 1; tag = "c%d" % self.n
        self.sh("am broadcast -a app.kestrel.browser.LV1 -p %s --es cmd %s --es n %s --es arg '%s' >/dev/null" % (self.pkg, what, tag, arg), 30)
        for _ in range(20):
            for ln in self.health():
                if ln[1] == "lab" and ln[2] == what and "id=" + tag in ln[3]:
                    return ln[0]
            time.sleep(0.05)
        self.say("  the app did not take the command", what); return time.time()

    def health(self):
        """(host time, layer, event, rest) of the app's own log since the last clear."""
        out = []
        for ln in adb("logcat", "-d", "-v", "epoch", "-s", "KestrelHealth:D").splitlines():
            m = re.match(r"\s*(\d+\.\d+)\s.*KestrelHealth\s*:\s*\+[\d.]+s (\S+) (\S+)(?: (.*))?$", ln)
            if m:
                out.append((float(m.group(1)) - self.skew, m.group(2), m.group(3), m.group(4) or ""))
        return out

    def clear(self):
        adb("logcat", "-c")

    def state(self):
        s = [x[3] for x in self.health() if x[1] == "lab" and x[2] == "state"]; return s[-1] if s else "?"

    def skip(self, name):
        """--only: parts of case names, "a/b" = a or b."""
        return bool(self.a.only) and not any(x and x in name for x in self.a.only.split("/"))

    def view(self, u):
        self.sh("am start -a android.intent.action.VIEW -d '%s' -p %s >/dev/null" % (u, self.pkg), 60)

    def front(self):
        self.sh("am start -n %s/app.kestrel.browser.MainActivity >/dev/null" % self.pkg)

    def wait(self, f, secs, step=0.05):
        end = time.time() + secs
        while time.time() < end:
            v = f()
            if v:
                return v
            time.sleep(step)
        return None

    def grab(self, W=60, H=102):
        """The screen now, W x H, as raw RGB."""
        raw = adb("exec-out", "screencap", raw=True, t=30)
        if len(raw) < 16:
            return b"\0" * (W * H * 3)
        w, h = struct.unpack("<II", raw[:8]); o = len(raw) - w * h * 4; b = bytearray()
        for y in range(H):
            for x in range(W):
                s = o + ((y * h // H) * w + x * w // W) * 4; b += raw[s:s + 3]
        return bytes(b)

    def peek(self, name):
        """Prints a small picture of the screen into the log (artifacts cannot be read from everywhere)."""
        print("==PIC %s %s" % (name.replace(" ", "_"), base64.b64encode(png(150, 256, self.grab(150, 256), 9)).decode()), flush=True)

    def ev(self, m, k=None, p=None, i=None):
        with LOCK:
            return [(t, e) for t, e in EV[m:] if (k is None or e.get("k") == k) and (p is None or e.get("p") == p) and (i is None or e.get("id") == i)]

    def pids(self):
        return {l.split()[-1]: int(l.split()[1]) for l in self.sh("ps -A").splitlines() if len(l.split()) > 8 and l.split()[-1].startswith(self.pkg) and l.split()[1].isdigit()}

    def ticks(self):
        """Processor time (ms) of the page process and of the browser process so far."""
        o = {"tab": 0, "app": 0}
        for name, pid in self.pids().items():
            f = self.sh("cat /proc/%d/stat" % pid).rsplit(")", 1)
            if len(f) == 2 and len(f[1].split()) > 13:
                v = f[1].split(); o["tab" if "tab" in name else "app"] += (int(v[11]) + int(v[12])) * 10
        return o

    def fresh(self, url, name="old", private=False, settle=1.5, need="show"):
        """All tabs closed, one tab with [url]; waits until the page says [need]."""
        self.n += 1; i = str(self.n); u = HOST + url.replace("ID", i) + ("&bt=1" if self.a.part == "back" else ""); self.cmd("close"); time.sleep(0.5); self.clear(); m = len(EV); self.cmd("priv" if private else "norm", u)
        ok = self.wait(lambda: self.ev(m, need, name, i), 25) if need else True
        if not ok:
            self.say("  page never came:", url, self.state())
        time.sleep(settle); return i, m

    def reboot(self):
        """Starts Android's own part of the emulated phone again (not the machine) and sets up what is lost with it."""
        self.sh("setprop sys.boot_completed 0; stop; sleep 3; start"); self.wait(lambda: self.sh("getprop sys.boot_completed").strip() == "1", 240, 2); time.sleep(12); self.ready()

    def ready(self):
        [adb("reverse", "tcp:%d" % n, "tcp:%d" % n) for n in (PORT, LOGPORT)]
        for s in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
            self.sh("settings put global %s 0" % s)
        self.sh("svc power stayon true"); self.sh("input keyevent KEYCODE_WAKEUP"); self.sh("wm dismiss-keyguard"); self.sh("logcat -G 4M")

    def install(self, name):
        apk = {"old": self.a.old, "new": self.a.new}[name]; out = adb("install", "-r", "-d", "-t", apk, t=300); assert "Success" in out, out[-300:]
        self.build = name
        for k in range(4):                                                             # some boots of the emulated phone give every app a 16 MB memory limit (the app then dies again and again, whatever it does): Android's own part is started again until the limit is right
            m = len(EV); self.view(HOST + "/new?id=first"); lim = self.wait(lambda: [int(v) for x in self.health() if x[1] == "start" and x[2] == "heap" for v in re.findall(r"limit (\d+) MB", x[3])], 60) or [0]; self.say("memory limit of the app: %d MB" % lim[-1])
            if lim[-1] >= 64 or k == 3:
                break
            self.reboot()
        assert self.wait(lambda: self.ev(m, "load", "new", "first"), 90), "the app did not start"; time.sleep(9); self.clock()      # (the Back helper starts 3 s after the first page)
        for k in range(3):                                                             # the first start of a fresh install has once ended on the launcher: say why, and bring the app back
            top = self.sh("dumpsys activity activities | grep mResumedActivity"); self.say("in front:", top.strip()[:120])
            if self.pkg in top:
                break
            self.say("  crash:", " | ".join(x.strip()[-200:] for x in adb("logcat", "-d", "-b", "crash").splitlines()[:16])[:1800])
            self.say("  why:", " | ".join(x.strip()[-160:] for x in adb("logcat", "-d", "-b", "events,main,system").splitlines() if re.search(r"am_(kill|proc_died|crash|finish|stop_act|task_to)|Process .*died|Force finishing|FATAL", x) and self.pkg.split(".gecko")[0] in x)[-900:])
            self.front(); time.sleep(6)
        if self.a.part in ("frames", "back"):                                          # drawn by the graphics chip the page area stays black in this emulator's screen capture (part eyes): the processor draws here, for both builds
            self.cmd("soft"); time.sleep(2.5); self.sh("am force-stop %s" % self.pkg); time.sleep(1); m = len(EV); self.view(HOST + "/new?id=second"); assert self.wait(lambda: self.ev(m, "load", "new", "second"), 90), "the app did not start again"; time.sleep(9); self.clock()
        self.peek(name + "-started")

    # ---------------------------------------------------------- frames
    def film(self, secs, act):
        """Films the screen while act() runs; returns act()'s host time and [(seconds, colour word)] of the page area."""
        self.sh("rm -f /sdcard/f.mp4"); p = subprocess.Popen(["adb", "shell", "screenrecord --bit-rate 6000000 --time-limit %d /sdcard/f.mp4" % secs], stdout=subprocess.PIPE, stderr=subprocess.STDOUT); time.sleep(1.4); t = act()
        try:
            out = p.communicate(timeout=secs + 30)[0]
        except subprocess.TimeoutExpired:
            p.kill(); out = b"timeout"
        f = os.path.join(self.a.out, "f.mp4"); adb("pull", "/sdcard/f.mp4", f, t=60)
        if not os.path.exists(f) or os.path.getsize(f) < 1000:
            self.say("  no film:", out[:200]); return t, []
        r = subprocess.run(["ffmpeg", "-hide_banner", "-i", f, "-vf", "scale=60:102:flags=area,showinfo", "-vsync", "0", "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], capture_output=True, timeout=120); os.remove(f)
        pts = [float(x) for x in re.findall(r"pts_time:\s*([\d.]+)", r.stderr.decode("utf-8", "replace"))]; n = 60 * 102 * 3; fr = []
        for k in range(min(len(pts), len(r.stdout) // n)):
            fr.append((pts[k], self.word(r.stdout[k * n:(k + 1) * n])))
        return t, fr

    @staticmethod
    def word(b):
        """What the page area shows: the old page, its dimmed picture, the page before it, the new page, a dark or a light plain area."""
        c = {}
        for y in range(16, 78, 4):
            for x in (8, 22, 38, 52):
                o = (y * 60 + x) * 3; r, g, bl = b[o], b[o + 1], b[o + 2]; hi = max(r, g, bl)
                if r > 150 and bl > 150 and g < 0.55 * min(r, bl):
                    w = "OLD"
                elif r > 26 and bl > 26 and g < 0.6 * min(r, bl) and abs(r - bl) < 0.35 * hi:
                    w = "OLDPICTURE"
                elif bl > 90 and r < 0.5 * bl and g < 0.5 * bl:
                    w = "OLDER"
                elif g > 90 and r < 0.6 * g and bl < 0.6 * g:
                    w = "NEW"
                else:
                    w = "light" if hi > 190 else "dark"
                c[w] = c.get(w, 0) + 1
        for w in ("OLD", "OLDPICTURE", "OLDER"):                                      # a strip of the old page is the old page
            if c.get(w, 0) >= 6:
                return w
        return max(c, key=c.get)

    @staticmethod
    def spans(fr):
        """[(word, ms from the first frame that is not Home any more)]: how long each thing stood on the screen."""
        out = []
        for k, (t, w) in enumerate(fr):
            if out and out[-1][0] == w:
                continue
            out.append([w, t])
        end = fr[-1][0] if fr else 0
        return [(w, round(((out[k + 1][1] if k + 1 < len(out) else end) - t) * 1000)) for k, (w, t) in enumerate(out)]

    def frames(self):
        cases = [("finished page, new page after 1.5 s", dict(url="/old?id=ID", go="/new?id=ID&d=1.5")), ("finished page, new page at once", dict(url="/old?id=ID", go="/new?id=ID&d=0.05")), ("busy page, new page after 1.5 s", dict(url="/old?id=ID&k=busy", go="/new?id=ID&d=1.5")),
                 ("page still loading pictures, 1.5 s", dict(url="/old?id=ID&k=pics", go="/new?id=ID&d=1.5", need="dcl")), ("html still coming, 1.5 s", dict(url="/old?id=ID&k=doc", go="/new?id=ID&d=1.5", need="start")), ("private tab, 1.5 s", dict(url="/old?id=ID", go="/new?id=ID&d=1.5", private=True)),
                 ("new page's own script is slow (blank at first)", dict(url="/old?id=ID", go="/new?id=ID&d=0.8&k=doc")), ("page process died behind Home, 1.5 s", dict(url="/old?id=ID", go="/new?id=ID&d=1.5", kill=True)), ("redirect", dict(url="/old?id=ID", go="/jump?id=ID")),
                 ("Back from Home", dict(url="/old?id=ID", go=None)), ("Back from Home, busy page", dict(url="/old?id=ID&k=busy", go=None)), ("Back from Home after 14 s", dict(url="/old?id=ID", go=None, rest=14)),
                 ("Back while the new page is on its way, 1.5 s", dict(url="/old?id=ID", go="/new?id=ID&d=4", then="back")), ("Forward from Home, 1.5 s", dict(url="/older?id=ID", go="FORWARD", page="older")),
                 ("page behind Home refreshes itself, 1.5 s", dict(url="/old?id=ID&k=refresh", go="/new?id=ID&d=1.5", rest=5.0)),
                 ("new address without Home (not part of the change)", dict(url="/old?id=ID", go="/new?id=ID&d=1.5", nohome=True)),
                 ("an empty answer from Home, 1.5 s", dict(url="/old?id=ID", go="/empty?id=ID")), ("a download from Home, 1.5 s", dict(url="/old?id=ID", go="/file?id=ID"))]      # (last: its question stays on the screen and darkens what follows)
        for name, c in cases:
            if self.skip(name):
                continue
            for rep in range(2):
                i, m = self.fresh(c["url"], c.get("page", "old"), private=c.get("private", False), need=c.get("need", "show"), settle=2.0 if c.get("need", "show") == "show" else 0.8)
                if c["go"] == "FORWARD":                                              # older > new, Back to older: Forward from Home must bring the new page and never show the older one
                    self.cmd("submit", HOST + "/new?id=%s" % i); self.wait(lambda: self.ev(m, "load", "new", i), 20); time.sleep(1.2); self.cmd("back"); time.sleep(1.5)
                if not c.get("nohome"):
                    self.cmd("home"); time.sleep(c.get("rest", 2.0))
                if c.get("kill"):
                    pid = [v for k, v in self.pids().items() if "tab" in k]; self.sh("kill -9 %s" % " ".join(map(str, pid))); time.sleep(2.5)
                def act():
                    if c["go"] is None:
                        return self.cmd("back")
                    t1 = self.cmd("forward") if c["go"] == "FORWARD" else self.cmd("submit", HOST + c["go"].replace("ID", i))
                    if c.get("then"):
                        time.sleep(1.0); self.cmd(c["then"])
                    return t1
                if not rep:
                    self.peek("%s-%s-before" % (self.build, name[:24]))
                t, fr = self.film(7, act); sp = self.spans(fr)
                if not rep:
                    self.peek("%s-%s-after" % (self.build, name[:24]))
                self.rows.append(dict(build=self.build, case=name, spans=sp)); old = sum(ms for w, ms in sp[0 if c.get("nohome") else 1:] if w in ("OLD", "OLDPICTURE") or w == "OLDER" and c["go"] == "FORWARD") if c["go"] else 0
                h = self.health(); cur = [x[3] for x in h if x[1] == "tabs" and x[2].startswith("curtain") and x[0] > t - 0.2]
                if not rep:
                    self.say("%s   log around the press: %s" % (self.build, "; ".join("%d %s %s" % ((x[0] - t) * 1000, x[2], x[3][:36]) for x in h if -0.1 < x[0] - t < 5 and x[1] in ("gecko", "tabs", "nav", "page") and x[2] != "state")[:1400]))
                self.say("%s %-50s old page seen %4d ms | %s | %s" % (self.build, name, old, " > ".join("%s %d" % s for s in sp), "; ".join(cur)[-150:]))

    # ---------------------------------------------------------- leave
    def after(self, i, name, t0, marks=(1, 3, 8)):
        """What the page [name] of case [i] does in the windows after t0."""
        me = "%s-%s" % (i, name); c = [self.ticks()]; w = [t0]
        for s in marks:
            time.sleep(max(0, t0 + s - time.time())); c.append(self.ticks()); w.append(time.time())
        time.sleep(0.2); out = []
        with LOCK:
            rq = [(t, k) for t, p, k, _ in REQ if p == me and t >= t0]; by = [(t, k, n) for t, p, k, n in BYTES if p == me and t >= t0]
        for k in range(len(marks)):
            a, b = w[k], w[k + 1]; kinds = {}
            for t, x in rq:
                if a <= t < b:
                    kinds[x] = kinds.get(x, 0) + 1
            kb = sum(n for t, x, n in by if a <= t < b) / 1024.0; out.append("%g-%gs: %s req, %.1f KB, page cpu %d%%" % (0 if not k else marks[k - 1], marks[k], "+".join("%d %s" % (v, x) for x, v in sorted(kinds.items())) or "0", kb, 100 * (c[k + 1]["tab"] - c[k]["tab"]) / max(1.0, (b - a) * 1000)))
        return out

    def leave(self):
        kinds = [("busy", "show", 2.5), ("pics", "dcl", 1.0), ("pics2", "dcl", 1.0), ("doc", "start", 1.2), ("app", "load", 0.4)]
        ways = {"home": None, "home then a new page": "/new?id=ID&d=1.5", "home, other app and back to Kestrel": None, "home, screen off and on": None, "new address": "/new?id=ID&d=1.5", "tapped link": None, "Back": None, "Back twice quickly": None}
        for kind, need, settle in kinds:
            for way in ways:
                name = "%s: %s" % (kind, way)
                if self.skip(name) or way.startswith("home, other app") and kind != "busy":
                    continue
                if way.startswith("Back"):                                            # older > old (busy), then Back
                    i, m = self.fresh("/older?id=ID", "older", settle=1.0)
                    if way == "Back twice quickly":                                   # older > new > old: the first Back brings the middle page, the second within 10 s must stop as well: here the page that is left the second time is the busy one
                        self.cmd("submit", HOST + "/new?id=%s" % i); self.wait(lambda: self.ev(m, "load", "new", i), 20); time.sleep(0.8); self.cmd("submit", HOST + "/newer?id=%s" % i); self.wait(lambda: self.ev(m, "load", "newer", i), 20); time.sleep(0.6)
                        self.cmd("back"); time.sleep(1.2)
                    self.cmd("submit", HOST + "/old?id=%s&k=%s" % (i, kind)); self.wait(lambda: self.ev(m, need, "old", i), 20); time.sleep(settle); t0 = self.cmd("back")
                else:
                    i, m = self.fresh("/old?id=ID&k=%s&nx=d%%3D1.5" % kind, need=need, settle=settle)
                    if way == "home":
                        t0 = self.cmd("home")
                    elif way in ("home, other app and back to Kestrel", "home, screen off and on"):
                        how = "screen off" if "screen" in way else ""; self.cmd("home"); time.sleep(1.5); self.switched(how, 0); time.sleep(4); self.returned(how); time.sleep(2.5); t0 = time.time()
                    elif way == "home then a new page":
                        self.cmd("home"); time.sleep(2); t0 = self.cmd("submit", HOST + ways[way].replace("ID", i))
                    elif way == "new address":
                        t0 = self.cmd("submit", HOST + ways[way].replace("ID", i))
                    else:
                        self.sh("input tap 200 160"); t0 = time.time()
                r = self.after(i, "old", t0); hid = self.ev(m, "hide", "old", i); self.rows.append(dict(build=self.build, case=name, windows=r))
                self.say("%s %-34s %s | kept for Back: %s" % (self.build, name, " | ".join(r), hid[-1][1]["ps"] if hid else "-"))

    # ---------------------------------------------------------- away
    def switched(self, how, secs):
        if how == "screen off":
            self.sh("input keyevent 223")
        else:
            self.sh("input keyevent KEYCODE_HOME")
        return time.time()

    def returned(self, how):
        if how == "screen off":
            self.sh("input keyevent 224"); self.sh("wm dismiss-keyguard")
        else:
            self.front()

    def done(self, m, end, i):
        """The page said that it is complete (for the pictures: its load event, with every picture there)."""
        return [x for x in (self.ev(m, end, "old", i) if end else []) if end != "load" or x[1].get("im", "").startswith("24/")]

    def away(self):
        for kind, need, settle, end in [("app", "load", 0.3, "done"), ("doc", "start", 0.8, "done"), ("pics", "dcl", 0.6, "load"), ("busy", "show", 2.5, None), ("work", "load", 0.5, "answer")]:
            for how in ("stay in front", "other app", "screen off"):
                name = "%s: %s" % (kind, how)
                if self.skip(name):
                    continue
                if how == "stay in front" and not end:
                    continue
                self.clock(); i, m = self.fresh("/old?id=ID&k=%s" % kind, need=need, settle=settle)
                if how == "stay in front":
                    t0 = time.time(); r = self.wait(lambda: self.done(m, end, i), 45); self.say("%s %-26s done after %s s" % (self.build, name, "%.1f" % (r[0][0] - t0) if r else "NEVER")); continue
                t0 = self.switched(how, 30); r = self.after(i, "old", t0, (2, 10, 20, 32)); dn = self.done(m, end, i); alive = [k.split(":")[-1] for k in self.pids()]
                m2 = len(EV); tb = time.time(); self.returned(how); time.sleep(3.5); back = self.ev(m2, None, "old", i); again = [e for t, e in back if e["k"] == "start"]; v = [e for t, e in back if e["k"] == "vis"]
                late = self.wait(lambda: self.done(m, end, i), 20) if end and not dn else None
                self.rows.append(dict(build=self.build, case=name, windows=r, done=dn[0][0] - t0 if dn else None))
                self.say("%s %-26s %s | %s | processes %s | on return: %s%s" % (self.build, name, ("done while away after %.1f s" % (dn[0][0] - t0) if dn else "NOT done while away; done %s s after the return" % ("%.1f" % (late[0][0] - tb) if late else "NEVER")) if end else "-", " | ".join(r), ",".join(alive),
                                                                          "LOADED AGAIN" if again else "the same page", " " + json.dumps({k: v[-1][k] for k in ("im", "w") if k in v[-1]}) if v else ""))
        for kind, need, settle, how in [(k, n, s, h) for k, n, s in (("doc", "start", 0.8), ("busy", "show", 2.5), ("pics", "dcl", 0.6)) for h in ("swiped away", "app switch for 6 s, then swiped away")] + [("pics", "dcl", 0.6, "%s, try %d" % (h, t)) for t in (2, 3, 4) for h in ("swiped away", "app switch for 6 s, then swiped away")]:
            if True:
                name = "%s: %s" % (kind, how)
                if self.skip(name):
                    continue
                i, m = self.fresh("/old?id=ID&k=%s" % kind, need=need, settle=settle)
                if "switch" in how:
                    self.switched("", 0); time.sleep(6)
                sid = [x.split("id=")[1].split()[0] for x in self.sh("am stack list").splitlines() if x.startswith("Stack id=")]; st = self.sh("am stack list"); mine = None
                for b in re.split(r"(?=Stack id=)", st):
                    if self.pkg in b:
                        mine = re.search(r"Stack id=(\d+)", b).group(1)
                self.sh("am stack remove %s" % mine); t0 = time.time(); r = self.after(i, "old", t0, (1, 3, 8)); left = [k.split(":")[-1] for k in self.pids()]
                self.say("%s %-46s %s | processes left after 8 s: %s" % (self.build, name, " | ".join(r), ",".join(left) or "none")); self.rows.append(dict(build=self.build, case=name, windows=r, left=left))
                m = len(EV); self.view(HOST + "/new?id=again%s" % i); self.wait(lambda: self.ev(m, "load", "new", "again" + i), 60); time.sleep(6); self.clock()

    # ---------------------------------------------------------- rest
    def rest(self):
        """Does Android itself die when the app is left after heavy pages (the emulated phone's system did in some `daily` runs, in "leave the app and return")? The same steps again and again, with Android's own reason. --only = just a number that keeps parallel runs apart."""
        act = "%s/app.kestrel.browser.MainActivity" % self.pkg; dbg = lambda w, x="": self.sh("am start -n %s --es kestrel_debug %s%s >/dev/null" % (act, w, " --es kestrel_arg '%s'" % x if x else ""), 40)
        ask = lambda: self.sh("pidof system_server || echo none", 15).strip()
        self.sh("logcat -G 16M; settings put system screen_off_timeout 600000; svc power stayon false"); dbg("nolook"); time.sleep(2); dead = ok = 0; t00 = time.time()
        for i in range(1, 13):
            if time.time() - t00 > 32 * 60:
                break
            p0 = ask(); t0 = time.time(); seen = []
            def look(where):
                v = ask()
                if (v.isdigit() or v == "none") and v != p0 and not seen:      # (no answer from the phone in time is no death)
                    seen.append("%s, %.0f s into the round" % (where, time.time() - t0))
            for mode in ("on", "off"):
                dbg("shields", "%s|www.theguardian.com,theguardian.com" % mode); time.sleep(1); dbg("clearcache"); dbg("closetabs"); time.sleep(3); self.view("https://www.theguardian.com/international"); time.sleep(14); [self.sh("input swipe 300 700 300 200 150", 20) for _ in range(2)]; time.sleep(1); look("heavy page, shields " + mode)
            dbg("shields", "on|www.theguardian.com,theguardian.com"); dbg("closetabs"); time.sleep(2); self.view("https://www.google.com/search?q=weather+in+london+today"); time.sleep(6); dbg("closetabs"); time.sleep(2); look("search page")
            self.sh("input keyevent KEYCODE_HOME", 20); time.sleep(20); look("app left for 20 s"); self.front(); time.sleep(4); look("back in the app"); self.sh("input keyevent 26", 20); time.sleep(15); look("screen off for 15 s"); self.sh("input keyevent KEYCODE_WAKEUP", 20); self.sh("wm dismiss-keyguard", 20); time.sleep(4); look("screen on")
            alive = bool(self.pids()); secs = time.time() - t0
            if not seen and secs > 150:
                time.sleep(75); look("a wait of 75 s more")                              # (Android's own watchdog takes a minute to act)
            if not seen:
                ok += 1; self.say("%s round %2d fine, %.0f s, app alive: %s" % (self.build, i, secs, alive)); continue
            dead += 1; self.say("%s round %2d THE EMULATED ANDROID DIED: %s" % (self.build, i, seen[0]))
            lines = [l.strip() for l in adb("logcat", "-d", "-v", "time", "-b", "system,main,crash,events", t=90).splitlines()]
            for l in [l for l in lines if re.search(r"WATCHDOG|Watchdog|Blocked in|watchdog|surfaceflinger.*(died|exit|killed)|Fatal signal|Zygote.*(Exit|exit)|FATAL EXCEPTION IN SYSTEM|am_anr|lowmemorykiller|DeadSystem", l)][:45]:
                self.say("    why:", l[:260])
            back = self.wait(lambda: self.sh("getprop sys.boot_completed", 10).strip() == "1" and "package:" in self.sh("pm path android", 20), 200, 5); time.sleep(20)
            if not back or ask() == "none":
                self.say("  the emulated phone did not come back"); break
            self.ready(); self.sh("svc power stayon false; logcat -G 16M"); self.front(); time.sleep(12); adb("logcat", "-c")
            if not self.pids():
                self.say("  the app does not start any more on this emulated phone"); break
        self.say("%s REST: %d rounds fine, %d with a dead Android" % (self.build, ok, dead)); self.rows.append(dict(build=self.build, ok=ok, dead=dead))

    # ---------------------------------------------------------- back
    def tok(self, m, p, i):
        s = self.ev(m, "start", p, i); return s[-1][1]["tok"] if s else None

    @staticmethod
    def whole(e):
        """Is the page complete, by its own word (all pictures, the late script, the last step, the end of its html)?"""
        w = json.loads(e.get("w") or "{}"); im = e.get("im", "0/0").split("/"); return im[0] == im[1] and w.get("font", "loaded") == "loaded" and (im[1] == "0" or w.get("late") == 1) and (im[1] != "0" or w.get("whole") == 1 or w.get("step") == 8)

    def back(self):
        def case(name, f):
            if self.skip(name):
                return
            try:
                r = f()
            except Exception as e:                                                    # one broken case must not end the run
                r = "ERROR %r" % (e,)
            self.rows.append(dict(build=self.build, case=name, result=r)); self.say("%s %-52s %s" % (self.build, name, r))

        def shot():
            """The colour word of the screen now."""
            return self.word(self.grab())

        def live(p, i, tok, m2, t0):
            """After the press at t0: is the same document there, does it go on (its clock), what does it say?"""
            time.sleep(2.6); now = self.tok(0, p, i)
            if now != tok:                                                            # why was it not kept? what the page said when it was left, and what the app wrote down about memory and Back
                hid = self.ev(0, "hide", p, i); self.say("    not live: kept when left: %s | %s" % (hid[0][1]["ps"] if hid else "?", " | ".join("%.1f %s %s %s" % (x[0] - t0, x[1], x[2], x[3][:110]) for x in self.health() if x[1] in ("mem", "back") or "kill" in x[2] or "trim" in x[2])[-1400:]))
                for ln in [l for l in adb("logcat", "-d", "-v", "epoch").splitlines() if "SHIPBFCache" in l or "PageCache" in l][-40:]:      # (only with part back+log)
                    self.say("      engine:", re.sub(r"\s+", " ", ln)[:230])
            a = self.ev(m2, None, p, i); b = [e for t, e in a if e["k"] == "beat"]; sh = [(t, e) for t, e in a if e["k"] == "show"]
            return "%s%s, %s%s, screen %s" % ("LIVE" if now == tok else "LOADED AGAIN", " (from the kept pages, %d ms)" % round((sh[0][0] - t0) * 1000) if sh and sh[0][1]["ps"] else "", "its script runs" if len(b) > 1 and b[-1]["ticks"] > b[0]["ticks"] else "ITS SCRIPT IS SILENT",
                                              " " + json.dumps({k: b[-1][k] for k in ("text", "im", "w") if b[-1].get(k) not in (None, "", "{}", "0/0")}) if b else "", shot())

        def from_home(url, need="show", settle=1.5, rest=2.5, typed=None, private=False):
            def f():
                i, m = self.fresh(url, need=need, settle=settle, private=private); tok = self.tok(m, "old", i)
                if typed:
                    self.sh("input tap 200 304"); time.sleep(1.2); self.sh("input text %s" % typed); time.sleep(1.0); self.sh("input keyevent 111"); time.sleep(0.8)
                self.cmd("home"); time.sleep(rest); m2 = len(EV); t0 = self.cmd("back"); return live("old", i, tok, m2, t0)
            return f

        def via_new(url, go="/new?id=ID&d=0.6", need="show", settle=1.5, private=False, early=None, home=True, typed=None):
            def f():
                i, m = self.fresh(url, need=need, settle=settle, private=private); tok = self.tok(m, "old", i)
                if typed:
                    self.sh("input tap 200 304"); time.sleep(1.2); self.sh("input text %s" % typed); time.sleep(1.0); self.sh("input keyevent 111"); time.sleep(0.8)
                if home:
                    self.cmd("home"); time.sleep(2.0)
                self.cmd("submit", HOST + go.replace("ID", i))
                if early is None:
                    if not self.wait(lambda: self.ev(m, "load", "new", i), 20):
                        return "the new page never came; " + self.state()
                    time.sleep(1.5)
                else:
                    time.sleep(early)
                m2 = len(EV); t0 = self.cmd("back"); return live("old", i, tok, m2, t0) + (" | " + self.state() if early is not None else "")
            return f

        def cut(url, need, settle, rest=2.0, away=None, home=True, typed=None):
            """A page that is still loading is left by Home (or by Home and a new page, or by a new page), then the person comes back: is it whole in the end?"""
            def f():
                i, m = self.fresh(url, need=need, settle=settle); tok = self.tok(m, "old", i)
                if typed:
                    self.sh("input tap 200 304"); time.sleep(1.2); self.sh("input text %s" % typed); time.sleep(1.0); self.sh("input keyevent 111"); time.sleep(0.8)
                if home:
                    self.cmd("home"); time.sleep(rest)
                if away:
                    self.cmd("submit", HOST + "/new?id=%s&d=0.5" % i); self.wait(lambda: self.ev(m, "load", "new", i), 20); time.sleep(1.5)
                m2 = len(EV); t0 = self.cmd("back"); r = self.wait(lambda: [x for x in self.ev(m2, "beat", "old", i) if self.whole(x[1])], 45, 0.2); v = self.ev(m2, "beat", "old", i)
                if not r or "html half" in url or "k=doc" in url:                     # what the page saw, what the app wrote down, what was asked for
                    with LOCK:
                        q = ["%.1f %s" % (x[0] - t0, x[2]) for x in REQ if x[1] == i + "-old" and x[0] > t0 - 12]
                    self.say("    page: %s | asked: %s" % (" ; ".join("%.1f %s %s" % (x[0] - t0, x[1]["k"], " ".join(str(x[1].get(k)) for k in ("ps", "rs") if k in x[1])) for x in self.ev(m, None, "old", i) if x[1]["k"] != "beat" and x[0] > t0 - 12)[:700], ", ".join(q)[:200]))
                    self.say("    app: " + " | ".join("%.1f %s %s %s" % (x[0] - t0, x[1], x[2], x[3][:80]) for x in self.health() if x[0] > t0 - 9 and x[1] in ("tabs", "page", "back", "nav", "load", "lab") and x[0] < t0 + 6)[-1900:])
                ff = [json.loads(x[1].get("w") or "{}").get("font") for x in self.ev(m2, "vis", "old", i)][:1] if "k=font" in url else None
                return "%s%s, %s after Back; %s, screen %s" % ("the font when it was back: %s; " % ff if ff else "", "the same page" if self.tok(0, "old", i) == tok else "loaded again", "whole %.1f s" % (r[0][0] - t0) if r else "NEVER WHOLE", json.dumps({k: v[-1][1].get(k) for k in ("im", "w", "text") if v[-1][1].get(k)}) if v else "no word", shot())
            return f

        def twice(away):
            """Only pictures are missing: Home, Back (they are asked for again), Home again while they come, then Back, or a new page and Back: does the page still get them?"""
            i, m = self.fresh("/old?id=ID&k=pics2", need="dcl", settle=1.0); tok = self.tok(m, "old", i); self.cmd("home"); time.sleep(2.0); self.cmd("back"); time.sleep(1.5); self.cmd("home"); time.sleep(0.4)
            with LOCK:
                r0 = len(REQ)
            time.sleep(4.5)                                                               # (longer than one picture takes: the next six would be asked for in this time)
            with LOCK:
                n = len([1 for x in REQ[r0:] if x[1] == i + "-old"])
            if away:
                self.cmd("submit", HOST + "/new?id=%s&d=0.5" % i); self.wait(lambda: self.ev(m, "load", "new", i), 20); time.sleep(1.5)
            m2 = len(EV); t0 = self.cmd("back"); r = self.wait(lambda: [x for x in self.ev(m2, "beat", "old", i) if self.whole(x[1])], 45, 0.2); v = self.ev(m2, "beat", "old", i); hv = [x[1].get("half") for x in self.ev(m2, "vis", "old", i)]
            return "%s, %s after Back; %s, cut with a size when it was back: %s; requests behind the second Home: %d; screen %s" % ("the same page" if self.tok(0, "old", i) == tok else "loaded again", "whole %.1f s" % (r[0][0] - t0) if r else "NEVER WHOLE", v[-1][1].get("im") if v else "no word", hv[:2], n, shot())

        def pushes():
            """Does the page the person asked for come, although the page behind Home wants to load itself again at that moment?"""
            i, m = self.fresh("/old?id=ID&k=refresh"); self.cmd("home"); time.sleep(5.5); m2 = len(EV); t0 = self.cmd("submit", HOST + "/new?id=%s&d=1.5" % i); g = self.wait(lambda: self.ev(m2, "load", "new", i), 12); time.sleep(5); o = self.ev(m2, "start", "old", i)
            with LOCK:
                n = len([1 for t, p, k, _ in REQ if p == i + "-new" and k == "page" and t >= t0])
            return "the new page %s, asked for %d time(s); the old page began again %d time(s); %s" % ("came after %.1f s" % (g[0][0] - t0) if g else "NEVER CAME", n, len(o), self.state())

        def nowhere(go, what):
            def f():
                i, m = self.fresh("/old?id=ID"); tok = self.tok(m, "old", i); self.cmd("home"); time.sleep(1.5); self.cmd("submit", go.replace("ID", i) if "://" in go else HOST + go.replace("ID", i)); time.sleep(4); s1 = shot(); st = self.state()
                self.clear(); self.sh("input keyevent KEYCODE_BACK"); time.sleep(1.0); self.sh("input keyevent KEYCODE_BACK") if what == "question" else None; time.sleep(1.5); self.cmd("state"); return "after 4 s: screen %s; after Back: %s, screen %s, %s" % (s1, "the old page is alive" if self.tok(0, "old", i) == tok else "old page loaded again", shot(), self.state()[:140])
            return f

        def work():
            i, m = self.fresh("/old?id=ID&k=work", need="load", settle=0.6); self.cmd("home"); u = self.wait(lambda: self.ev(m, "up", "old", i), 25); a = self.wait(lambda: self.ev(m, "answer", "old", i), 25); return "behind Home: upload %s, answer %s" % (u[0][1]["r"] if u else "NOT DONE", a[0][1]["r"] if a else "NOT DONE")

        def uncommitted():
            """A link was tapped, the next page has not answered yet, Home, then Back: does the page that was asked for come?"""
            i, m = self.fresh("/older?id=ID&nx=d%%3D4".replace("%%", "%"), "older"); self.sh("input tap 200 160"); time.sleep(1.0); self.cmd("home"); time.sleep(2.0); self.cmd("back"); r = self.wait(lambda: self.ev(m, "show", "old", i), 15); time.sleep(1); return "%s, screen %s, %s" % ("the page came" if r else "THE PAGE NEVER CAME", shot(), self.state())

        def form():
            """A form was sent and its answer is still coming: Home, Back. Sent once, and is the answer whole?"""
            i, m = self.fresh("/older?id=ID&k=form", "older"); self.sh("input tap 200 420"); r = self.wait(lambda: self.ev(m, "start", "old", i), 12)
            if not r:
                return "the form was not sent; " + self.state()
            time.sleep(1.0); self.cmd("home"); time.sleep(3.0); self.cmd("back"); w = self.wait(lambda: [x for x in self.ev(m, "beat", "old", i) if self.whole(x[1])], 30, 0.2); time.sleep(0.5)
            with LOCK:
                n = len([x for x in REQ if x[1] == i + "-old" and x[2] == "form"]) or len([x for x in REQ if x[2] == "form" and "id=%s&" % i in x[3]])
            self.peek(self.build + "-form"); return "the form was sent %d time(s), the answer is %s" % (n, "whole" if w else "NOT WHOLE")

        def again():
            """The address of the page behind Home is typed again with a place in it (#): no new page loads."""
            i, m = self.fresh("/old?id=ID"); tok = self.tok(m, "old", i); self.cmd("home"); time.sleep(1.5); self.cmd("submit", HOST + "/old?id=%s&bt=1#x" % i); time.sleep(3); b = self.ev(m, "beat", "old", i); return "%s, %s, screen %s, %s" % ("the same page" if self.tok(0, "old", i) == tok else "loaded again", "its script runs" if b and time.time() - b[-1][0] < 1.5 else "ITS SCRIPT IS SILENT", shot(), self.state()[:110])

        def visible():
            i, m = self.fresh("/old?id=ID&k=vis"); self.cmd("home"); time.sleep(3); r0 = len(REQ); self.cmd("submit", HOST + "/new?id=%s&d=1.5" % i); self.wait(lambda: self.ev(m, "load", "new", i), 20); time.sleep(1)
            with LOCK:
                k = [x for x in REQ[r0:] if x[1] == i + "-old"]
            return "requests of the old page after the new address: %d" % len(k)

        def first():
            """The app has just started and its Back helper is not there yet: Home and a new page within the first seconds."""
            self.cmd("close"); time.sleep(0.5); self.sh("am force-stop %s" % self.pkg); time.sleep(1.5); self.n += 1; i = "s%d" % self.n; m = len(EV); self.view(HOST + "/old?id=%s&bt=1" % i); g = self.wait(lambda: self.ev(m, "show", "old", i), 60, 0.02)
            if not g:
                return "the first page never came"
            tok = self.tok(m, "old", i); time.sleep(0.4); h = self.cmd("home"); time.sleep(0.5); s = self.cmd("submit", HOST + "/new?id=%s&d=0.6" % i); n = self.wait(lambda: self.ev(m, "load", "new", i), 20); time.sleep(4); m2 = len(EV); t0 = self.cmd("back")
            return "Home %.1f s and the new address %.1f s after the first page, it came %s; %s" % (h - g[0][0], s - g[0][0], "after %.1f s" % (n[0][0] - s) if n else "NEVER", live("old", i, tok, m2, t0))

        def forward(host=HOST):
            """old > new, Back to old, Home, Forward from Home to new, Back to old. [host]: the new page on another site (the engine kills a running script of the page that is left only then)."""
            i, m = self.fresh("/old?id=ID"); tok = self.tok(m, "old", i); self.cmd("submit", host + "/new?id=%s&bt=1" % i); self.wait(lambda: self.ev(m, "load", "new", i), 20); time.sleep(1.2); tn = self.tok(m, "new", i); self.cmd("back"); time.sleep(1.5); self.cmd("home"); time.sleep(1.5)
            m1 = len(EV); t1 = self.cmd("forward"); a = live("new", i, tn, m1, t1); m2 = len(EV); t0 = self.cmd("back"); return "Forward: %s || Back: %s" % (a, live("old", i, tok, m2, t0))

        def slow(d, wait):
            """An address is on its way over the old page, Home, Back (it is asked for again): Back before it has come (wait False), or after."""
            i, m = self.fresh("/old?id=ID"); tok = self.tok(m, "old", i); self.cmd("submit", HOST + "/new?id=%s&d=%s" % (i, d)); time.sleep(0.6); self.cmd("home"); time.sleep(1.2); m1 = len(EV); self.cmd("back"); s = ""
            if wait:
                g = self.wait(lambda: self.ev(m1, "load", "new", i), 20); s = "the page %s; " % ("came" if g else "NEVER CAME"); time.sleep(1.5)
            else:
                time.sleep(1.0); self.cmd("back"); time.sleep(1.5); s = "Back again: screen %s, %s; " % (shot(), self.state()[:60])
            m2 = len(EV); t0 = self.cmd("back"); return s + live("old", i, tok, m2, t0)

        for k in range(2):
            case("first seconds %d: Home, new page, Back" % (k + 1), first)
        case("Forward from Home, then Back", forward); [case("Forward from Home to another site %d, then Back" % (k + 1), lambda: forward("http://127.0.0.1:%d" % PORT)) for k in range(4)]; case("slow address, Home, Back, it comes, Back", lambda: slow(2, True)); case("slow address, Home, Back, Back, Back", lambda: slow(8, False))
        for k in range(6):
            case("asks when visible %d: Home, new page" % (k + 1), visible); case("asks when visible %d: Home, new page, Back" % (k + 1), via_new("/old?id=ID&k=vis"))
        long = "&long=" + "x" * 1500
        case("cut: long address, only pictures missing, Home, Back", cut("/old?id=ID&k=pics2" + long, "dcl", 1.0)); case("cut: long address, half the html, new page, Back", cut("/old?id=ID&k=doc" + long, "start", 1.2, away=True, home=False))
        case("Back from Home, finished page", from_home("/old?id=ID")); case("Back from Home, typed text", from_home("/old?id=ID", typed="hello")); case("Back from Home after 14 s, typed text", from_home("/old?id=ID", typed="hello", rest=14)); case("Back from Home, busy page", from_home("/old?id=ID&k=busy", settle=2.5))
        for k in range(8):
            case("typed again %d: Home, new page, Back" % (k + 1), via_new("/old?id=ID", typed="hello"))
        for k in range(4):
            case("refresh %d: the page behind Home refreshes itself, new page" % (k + 1), pushes)
        case("cut: only pictures missing, Home, Back", cut("/old?id=ID&k=pics2", "dcl", 1.0)); case("cut: only pictures missing, Home, new page, Back", cut("/old?id=ID&k=pics2", "dcl", 1.0, away=True)); case("cut: only pictures missing, new page, Back", cut("/old?id=ID&k=pics2", "dcl", 1.0, away=True, home=False))
        case("cut: pictures over placeholders and far below, Home, Back", cut("/old?id=ID&k=pics3", "dcl", 1.5)); case("cut: pictures over placeholders and far below, Home, new page, Back", cut("/old?id=ID&k=pics3", "dcl", 1.5, away=True)); case("cut: pictures over placeholders and far below, new page, Back", cut("/old?id=ID&k=pics3", "dcl", 1.5, away=True, home=False))
        for k in range(6):
            case("cut: a script missing %d, Home, new page, Back" % (k + 1), cut("/old?id=ID&k=late", "dcl", 1.0, away=True))
        case("a web font: the page is left alone", cut("/old?id=ID&k=font", "load", 1.0))
        for what, k in (("pictures with srcset", "pics4"), ("a web font", "font")):
            case("cut: %s missing, Home, Back" % what, cut("/old?id=ID&k=" + k, "dcl", 1.0)); case("cut: %s missing, Home, new page, Back" % what, cut("/old?id=ID&k=" + k, "dcl", 1.0, away=True)); case("cut: %s missing, new page, Back" % what, cut("/old?id=ID&k=" + k, "dcl", 1.0, away=True, home=False))
        for k in range(4):
            case("cut twice %d: only pictures missing, Home, Back, Home, Back" % (k + 1), lambda: twice(False)); case("cut twice %d: only pictures missing, Home, Back, Home, new page, Back" % (k + 1), lambda: twice(True))
        case("Back from Home, an advert is missing, nothing typed", from_home("/old?id=ID&k=ad", need="dcl", settle=2.5))
        case("Back from Home, private tab", from_home("/old?id=ID", private=True)); case("Back from Home, only an advert is missing", from_home("/old?id=ID&k=ad", need="dcl", settle=2.5, typed="hello"))
        case("Home, new page, Back: finished page", via_new("/old?id=ID")); case("Home, new page, Back: typed text", via_new("/old?id=ID", typed="hello")); case("Home, new page, Back: timers", via_new("/old?id=ID&k=timers")); case("Home, new page, Back: private tab", via_new("/old?id=ID", private=True))
        case("Home, new page, Back: an advert is missing", via_new("/old?id=ID&k=ad", need="dcl", settle=2.5)); case("no Home, new page, Back: finished page", via_new("/old?id=ID", home=False)); case("Home, new page (3 s), Back after 1 s", via_new("/old?id=ID", go="/new?id=ID&d=3", early=1.0))
        case("cut: pictures missing, Home, Back", cut("/old?id=ID&k=pics", "dcl", 1.0)); case("cut: html half there, Home, Back", cut("/old?id=ID&k=doc", "start", 1.2)); case("cut: app page fetching, Home, Back", cut("/old?id=ID&k=app", "load", 0.5))
        case("cut: pictures missing, Home, new page, Back", cut("/old?id=ID&k=pics", "dcl", 1.0, away=True)); case("cut: html half there, Home, new page, Back", cut("/old?id=ID&k=doc", "start", 1.2, away=True)); case("cut: app page fetching, Home, new page, Back", cut("/old?id=ID&k=app", "load", 0.5, away=True))
        case("cut: html half there, new page, Back", cut("/old?id=ID&k=doc", "start", 1.2, away=True, home=False)); case("cut: app page fetching, new page, Back", cut("/old?id=ID&k=app", "load", 0.5, away=True, home=False)); case("cut: pictures missing, new page, Back", cut("/old?id=ID&k=pics", "dcl", 1.0, away=True, home=False))
        case("cut: typed while the pictures come, Home, Back", cut("/old?id=ID&k=pics", "dcl", 0.5, typed="hello")); case("a form's answer is coming, Home, Back", form); case("Home, the same address with a place in it", again)
        case("link tapped, no answer yet, Home, Back", uncommitted); case("upload and answer behind Home", work)
        case("Home, an address with the normal port closed, Back", nowhere("http://localhost/x", "")); case("Home, a download, Back", nowhere("/file?id=ID", "question")); case("Home, an empty answer, Back", nowhere("/empty?id=ID", "")); case("Home, an address that does not answer, Back", nowhere("http://localhost:9/x", ""))

    # ---------------------------------------------------------- eyes
    def eyes(self):
        """The film showed a black page area although the page was there: which way of drawing can this emulator's screen capture see?"""
        for v in ("", "gfx.webrender.software=false", "gfx.webrender.software=true", "gfx.webrender.software.opengl=true", "layers.acceleration.disabled=true", "gfx.webrender.compositor=false", "secure"):
            self.sh("am force-stop %s" % self.pkg); self.sh("setprop debug.kestrel.pref1 '%s'" % (v if "=" in v else "")); time.sleep(1); self.n += 1; i = "e%d" % self.n; m = len(EV)
            if v == "secure":
                self.sh("setprop debug.kestrel.nosecure 0")
            self.view(HOST + "/old?id=%s" % i); ok = self.wait(lambda: self.ev(m, "load", "old", i), 60); time.sleep(5); self.say("eyes %-40s page came: %s, screen %s" % (v or "as shipped", bool(ok), self.word(self.grab()))); self.peek("%s-eyes%d" % (self.build, self.n))
            if not v:
                self.say("  layers:", " | ".join(x.strip() for x in self.sh("dumpsys SurfaceFlinger --list").splitlines() if "kestrel" in x or "Surface" in x)[:900])
                d = self.sh("dumpsys SurfaceFlinger"); k = d.find("SurfaceView - "); self.say("  surface:", re.sub(r"\s+", " ", d[k:k + 900])); self.say("  gles:", " | ".join(x.strip() for x in d.splitlines() if "GLES" in x)[:300])
            self.say("  engine:", " | ".join(x.strip()[-200:] for x in adb("logcat", "-d", "-t", "4000").splitlines() if re.search(r"WebRender|SWGL|swgl|EGL_BAD|eglCreate|Compositor", x))[-900:])

    # ---------------------------------------------------------- speed
    def speed(self):
        got = {}
        for kind in ("static", "busy", "timers"):
            for d in ("0.05", "0.6"):
                if self.skip(kind):
                    continue
                for _ in range(8):
                    i, m = self.fresh("/old?id=ID&q=1&k=%s" % kind, settle=1.2 if kind == "static" else 2.0); self.cmd("home"); time.sleep(1.6); self.clear(); t0 = self.cmd("submit", HOST + "/new?id=%s&d=%s" % (i, d)); f = self.wait(lambda: self.ev(m, "fcp", "new", i), 20); time.sleep(0.7)
                    with LOCK:
                        rq = [t for t, p, k, _ in REQ if p == i + "-new" and k == "page"]
                    h = self.health(); comp = [x[0] for x in h if x[1] == "gecko" and x[2] == "first-composite" and x[0] > t0]; cd = [x[0] for x in h if x[1] == "tabs" and x[2] == "curtain-down" and x[0] > t0]; k = (kind, d)
                    for what, v in (("request", rq[0] if rq else None), ("first content", f[0][1]["at"] / 1000.0 - self.skew if f else None), ("first frame", comp[0] if comp else None), ("curtain down", cd[-1] if cd else None)):
                        if v is not None:
                            got.setdefault(k + (what,), []).append((v - t0) * 1000)
        for k, v in sorted(got.items()):
            v = sorted(v); self.say("%s speed %-7s server %-4s s: %-14s median %5d ms (middle half %d-%d, n=%d)" % (self.build, k[0], k[1], k[2], med(v), v[len(v) // 4], v[(3 * len(v)) // 4], len(v)))
        self.rows.append(dict(build=self.build, speed={"/".join(k): v for k, v in got.items()}))


def main():
    p = argparse.ArgumentParser()
    for x in ("old", "new", "out", "only"):
        p.add_argument("--" + x, default="")
    p.add_argument("--patch", action="store_true"); p.add_argument("--repo-root", default="."); p.add_argument("--pkg", default="app.kestrel.browser.gecko.debug"); p.add_argument("--part", default="frames"); p.add_argument("--builds", default="old,new"); a = p.parse_args()
    if a.patch:
        patch(os.path.abspath(a.repo_root)); return 0
    a.out = a.out or "."; os.makedirs(a.out, exist_ok=True); [threading.Thread(target=S(("0.0.0.0", n), H).serve_forever, daemon=True).start() for n in (PORT, LOGPORT)]
    adb("root"); time.sleep(3); adb("wait-for-device"); lab = Lab(a); lab.ready(); lab.sh("setprop debug.kestrel.nosecure 1")
    if a.part.endswith("+log"):
        a.part = a.part[:-4]; lab.sh("setprop debug.kestrel.moz_log 'SHIPBFCache:5,PageCache:5'")
    adb("uninstall", a.pkg)
    try:
        for b in a.builds.split(","):
            lab.say("---- %s: %s" % (a.part, {"old": "alpha172", "new": "this code"}[b])); lab.install(b); lab.say("clock:", "%.3f s apart (asked in %.0f ms)" % (lab.skew, (lab.clock() or (0, 0))[0] * 1000)); getattr(lab, a.part)()
    finally:
        json.dump(lab.rows, open(os.path.join(a.out, "lv1-%s.json" % a.part), "w"), indent=1)
        k = adb("logcat", "-d", "-b", "crash").splitlines(); c = [l for l in k if a.pkg in l or "FATAL" in l]; lab.say("crashes in the log: %d %s" % (len(c), " | ".join(c[:3])[:300]))
        for l in k[:14] if c else []:                                                 # (an emulated Android that boots with a 16 MB memory limit per app kills any app at its start: the first lines say so)
            lab.say("    crash:", l[:220])
    return 0


if __name__ == "__main__":
    sys.exit(main())
