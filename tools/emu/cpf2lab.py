#!/usr/bin/env python3
"""CPF2 (owner 2026-12-25): "the browser has trouble logging out of claude.ai website. It freezes and I have to close and reopen the browser". What does a log-out like claude.ai's do to the real engine?

  python3 -I tools/emu/cpf2lab.py --patch --repo-root .            on the runner, before the debug APK is built: the engine's log goes to logcat, a debug command opens an address in the tab in front. Never committed.
  python3 -u -I tools/emu/cpf2lab.py --out DIR --repo-root . --pkg app.kestrel.browser.gecko.debug --parts base,flow

What claude.ai does (research/CPF2_CLAUDE_LOGOUT_FREEZE_2026-12-25.md section 2): the page /logout sends POST /api/auth/logout, the answer carries  Clear-Site-Data: "storage", then the page goes to /login?from=logout.
The page here holds what such an app holds (localStorage, IndexedDB, a service worker, a second tab of the site) and each of them can be left out, so the run says which one matters.
A worker in the page watches the page's main thread (it goes on reporting when that thread is stopped); a tab of another site is watched the same way. When a page stops for 4 s the native stacks of the page process and of the
browser process are written once (debuggerd), so the log says WHAT it waits for. Everything is printed to the job log between "==CPF2" markers. x86 emulator: the kinds and the differences count, not the milliseconds.
"""
import argparse, http.server, importlib.util, json, os, re, socketserver, sys, threading, time, urllib.parse

PORT = 8089
EV, REQ, LOCK = [], [], threading.Lock()

APP = r"""<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>%(name)s</title></head><body><h1>%(name)s</h1><p id="s">...</p><script>
var P=%(name_js)s, Q=%(q_js)s, ID=Q.id||'0', W=new Worker('/w.js?p='+P+'&id='+ID), stopped=0;
function L(k,o){o=o||{};o.k=k;o.p=P;o.id=ID;o.t=Date.now();W.postMessage({log:o});document.getElementById('s').textContent=k;}
setInterval(function(){W.postMessage({b:Date.now()});},50);
var W0=0,lsN=0,lsErr=0,lsMax=0;
function ls(){var t=performance.now();try{var v=localStorage.getItem('k'+(lsN%%40));localStorage.setItem('t',String(Date.now()));lsN++;}catch(e){lsErr++;}var d=performance.now()-t;if(d>lsMax)lsMax=d;if(d>300)L('lsblock',{ms:Math.round(d),err:lsErr});}
function fill(){try{for(var i=0;i<40;i++)localStorage.setItem('k'+i,new Array(4000).join('x'));}catch(e){L('fillerr',{e:String(e)});}}
var db=null,puts=0,idbErr='';
function idb(){var r=indexedDB.open('keyval-store',1);r.onupgradeneeded=function(){r.result.createObjectStore('keyval');};r.onerror=function(){idbErr='open '+(r.error&&r.error.name);setTimeout(idb,500);};
 r.onsuccess=function(){db=r.result;db.onclose=function(){L('idbclose');db=null;idb();};put();};}
function put(){if(!db)return;try{var x=db.transaction('keyval','readwrite');x.objectStore('keyval').put({a:new Array(200000).join('y'),n:puts},'c'+(puts%%20));x.oncomplete=function(){puts++;setTimeout(put,150);};x.onabort=x.onerror=function(){idbErr='tx '+(x.error&&x.error.name);if(db)setTimeout(put,500);};}catch(e){idbErr=String(e.name);if(db)setTimeout(put,500);}}
if(Q.first){var ft=performance.now(),fe='';try{localStorage.getItem('k1');}catch(e){fe=String(e);}ft=Math.round(performance.now()-ft);if(!fe)fe='left: '+Object.keys(localStorage).join(' ');L('first',{ms:ft,e:fe});}
if(Q.ls){fill();setInterval(ls,100);}
var bc=window.BroadcastChannel?new BroadcastChannel('lo'):null;
function hog(ms){L('hog',{ms:ms});var e=performance.now()+ms,x=0;while(performance.now()<e)if(Q.touch&&performance.now()-x>40){x=performance.now();ls();}}
if(Q.canvas)(function k(){var t=performance.now(),c=document.createElement('canvas');c.width=c.height=240;var g=c.getContext('2d',{willReadFrequently:false});g.fillStyle='#07c';g.font='30px serif';g.fillText('claude \\ud83d\\ude03',5,60);g.arc(90,90,60,0,6);g.fill();var n=g.getImageData(0,0,240,240).data.length+c.toDataURL().length;var d=performance.now()-t;if(d>300)L('canvas',{ms:Math.round(d)});setTimeout(k,30);})();
if(bc&&Q.hog)bc.onmessage=function(){hog(+Q.hog);};
if(Q.opfs)(window.OW=new Worker('/ow.js?ms='+Q.opfs)).onmessage=function(e){L('opfs',{e:String(e.data)});};
if(Q.held)caches.open('c2').then(function(c){return c.addAll(['/blob?h']).then(function(){return c.match('/blob?h');});}).then(function(r){window.rd=r.body.getReader();return rd.read();}).then(function(x){L('held',{e:String(x.value&&x.value.length)});},function(e){L('helderr',{e:String(e)});});
if(Q.crowd){var mc=new MessageChannel(),cn=0;mc.port1.onmessage=function(){cn++;var e=performance.now()+2;while(performance.now()<e);if(cn%%10===0)ls();mc.port2.postMessage(0);};for(var ci=0;ci<+Q.crowd;ci++)mc.port2.postMessage(0);}
if(Q.fast)(function k(){ls();setTimeout(k,0);})();
if(Q.mfs)navigator.storage.getDirectory().then(function(d){window.FD=d;return d.getFileHandle('m',{create:true});}).then(function(f){L('mfs');if(Q.mfs<2)return;(async function k(){try{var w=await f.createWritable();await w.write(new Uint8Array(200000));await w.close();}catch(e){L('mfserr',{e:String(e)});return;}setTimeout(k,10);})();},function(e){L('mfserr',{e:String(e)});});
if(Q.tx){var tr=indexedDB.open('long',1);tr.onupgradeneeded=function(){tr.result.createObjectStore('s');};tr.onsuccess=function(){var st=tr.result.transaction('s','readwrite').objectStore('s');(function k(){st.get(1).onsuccess=k;})();L('tx');};}
if(Q.idb)idb();
if(Q.sw&&navigator.serviceWorker)navigator.serviceWorker.register('/sw.js?slow='+(Q.sw>1?Q.sw:0)).then(function(){L('sw');},function(e){L('swerr',{e:String(e)});});
if(Q.busy)setInterval(function(){var e=Date.now()+400;while(Date.now()<e);},450);
if(Q.cache&&window.caches)caches.open('c1').then(function(c){return c.addAll(['/blob?1','/blob?2','/blob?3']);}).then(function(){L('cache');},function(e){L('cacheerr',{e:String(e)});});
function out(){L('logout',{ls:lsN,puts:puts,lsmax:Math.round(lsMax)});lsMax=0;var t=performance.now();
 if(bc)bc.postMessage(1);
 if(Q.w)setTimeout(function k(){try{localStorage.setItem('last',String(Date.now()));}catch(e){}if(!W0)setTimeout(k,30);},(+Q.d||0)+20);
 var fp=fetch('/api/auth/logout?d='+(Q.d||0)+'&h='+encodeURIComponent(Q.h||''),{method:'POST'}).then(function(r){W0=1;L('answered',{ms:Math.round(performance.now()-t),st:r.status});if(!Q.stay)location.href='/login?from=logout&id='+ID+(Q.ls?'&ls=1':'')+(Q.idb?'&idb=1':'')+(Q.lf?'&first=1':'');},function(e){L('refused',{ms:Math.round(performance.now()-t),e:String(e)});});if(Q.self)hog(+Q.self);}
addEventListener('pageshow',function(e){L('show',{ps:e.persisted?1:0,ls:lsN});});
if(P==='logout'||Q.auto)addEventListener('load',function(){setTimeout(out,+(Q.after||(P==='logout'?300:4000)));});
L('dom');
</script></body></html>"""

WORKER = r"""var q=new URLSearchParams(location.search),p=q.get('p'),id=q.get('id'),last=Date.now(),n=0;
function post(o){fetch('/log',{method:'POST',body:JSON.stringify(o)}).catch(function(){});}
onmessage=function(e){if(e.data.b)last=Date.now();else post(e.data.log);};
setInterval(function(){var g=Date.now()-last;n++;if(g>400||n%5===0)post({k:'hb',p:p,id:id,gap:g,t:Date.now()});},200);"""

SW = "var SLOW=+new URLSearchParams(location.search).get('slow')||0;addEventListener('install',function(e){skipWaiting();if(SLOW)e.waitUntil(new Promise(function(r){setTimeout(r,SLOW);}));});addEventListener('activate',function(e){e.waitUntil(clients.claim());});addEventListener('fetch',function(e){if(/\\/(blob)/.test(e.request.url))e.respondWith(fetch(e.request));});"

OPFSW = """var MS=+new URLSearchParams(location.search).get('ms');
(async function(){try{var d=await navigator.storage.getDirectory(),f=await d.getFileHandle('db',{create:true}),h=await f.createSyncAccessHandle();h.write(new Uint8Array(65536));h.flush();postMessage('open');
var bc=new BroadcastChannel('lo');bc.onmessage=function(){if(MS>1){var e=Date.now()+MS;while(Date.now()<e);}};}catch(e){postMessage('error '+e);}})();"""


class H(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *a):
        pass

    def _send(self, data, ctype="text/html; charset=utf-8", code=200, extra=()):
        self.send_response(code); self.send_header("Content-Type", ctype); self.send_header("Content-Length", str(len(data))); self.send_header("Cache-Control", "no-cache" if "bf=1" in self.path else "no-store")
        for k, v in extra:
            self.send_header(k, v)
        self.end_headers(); self.wfile.write(data)

    def do_POST(self):
        raw = self.rfile.read(int(self.headers.get("Content-Length") or 0)); u = urllib.parse.urlparse(self.path); q = dict(urllib.parse.parse_qsl(u.query))
        with LOCK:
            if u.path == "/log":
                try:
                    EV.append((time.time(), json.loads(raw.decode("utf-8", "replace"))))
                except ValueError:
                    pass
            else:
                REQ.append((time.time(), self.path))
        if u.path == "/api/auth/logout":
            time.sleep(int(q.get("d") or 0) / 1000.0)
            return self._send(b'{"success":true}', "application/json", 200, [("Clear-Site-Data", q["h"])] if q.get("h") else [])
        self._send(b"", "text/plain")

    def do_GET(self):
        u = urllib.parse.urlparse(self.path); q = dict(urllib.parse.parse_qsl(u.query)); n = u.path.strip("/")
        with LOCK:
            REQ.append((time.time(), self.path))
        try:
            if n in ("app", "logout", "login", "other"):
                return self._send((APP % dict(name=n, name_js=json.dumps(n), q_js=json.dumps(q))).encode())
            if n == "w.js":
                return self._send(WORKER.encode(), "text/javascript")
            if n == "sw.js":
                return self._send(SW.encode(), "text/javascript")
            if n == "ow.js":
                return self._send(OPFSW.encode(), "text/javascript")
            if n == "blob":
                return self._send(b"z" * 400000, "application/octet-stream")
            return self._send(b"not found", "text/plain", 404)
        except OSError:
            self.close_connection = True


class S(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True; allow_reuse_address = True; request_queue_size = 128

    def handle_error(self, request, client_address):
        pass


def patch(root):
    g = os.path.join(root, "geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt"); t = open(g).read()
    old = '"env:\\n  MOZ_LOG: \\"$it\\"\\n  MOZ_LOG_FILE: \\"" + File(ctx.filesDir, "gecko-moz.log").path + "\\"\\n"'
    assert t.count(old) == 1, "the MOZ_LOG line moved"
    open(g, "w").write(t.replace(old, '"env:\\n  MOZ_LOG: \\"$it\\"\\n"'))
    b = os.path.join(root, "geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt"); t = open(b).read()
    old = '            "closetabs" -> Io.main.post {'
    assert t.count(old) == 1, "the closetabs line moved"
    open(b, "w").write(t.replace(old, '            "go" -> { val u = i.getStringExtra("kestrel_arg") ?: ""; i.removeExtra("kestrel_arg"); Io.main.post { current?.let { navigateTo(it, u) }; Health.log("lab", "go", "done") } }\n' + old))
    # the fix (quietwipe) also for the lab's own pages, and a switch for a fair comparison in one build: an address with "noqw" in it gets the engine's bare behaviour (= alpha171)
    e = os.path.join(root, "geckoapp/src/main/assets/kestrel-shields/")
    t = open(e + "background.js").read()
    for old, new in (("QW_OUT = ['https://claude.ai/api/auth/logout*'];", "QW_OUT = ['https://claude.ai/api/auth/logout*', 'http://localhost/api/auth/logout*'];"), (r"var QW_TOP = /^https:\/\/claude\.ai\//", r"var QW_TOP = /^(?:https:\/\/claude\.ai|http:\/\/localhost:\d+)\//"),
                     ("    if (!/\"(?:storage|\\*)\"/.test(v)) return {};\n", "    if (!/\"(?:storage|\\*)\"/.test(v) || /noqw/.test(tabTop.get(d.tabId) || '')) { if (v) { LABT.set(d.requestId, Date.now()); send({ k: 'qw', e: 0, q: -1, t: -1 }).catch(function () {}); } return {}; }\n"),
                     # the engine alone reports when its wipe began and ended too; "cap3" = the hold ends after 3 s instead of 20
                     ("var qwOpen = new Map();", "var LABT = new Map(), qwOpen = new Map();"), ("Promise.race([first, qwAfter(QW_FRONT)])", "Promise.race([first, qwAfter(/cap3/.test(tabTop.get(d.tabId) || '') ? 3000 : QW_FRONT)])"),
                     ("  if (qwOpen.size !== 0) qwOver(d.requestId);                                        // CPF2: claude.ai's log-out has its answer", "  if (LABT.has(d.requestId)) { send({ k: 'qw', e: 1, w: Date.now() - LABT.get(d.requestId), n: -1, s: -1 }).catch(function () {}); LABT.delete(d.requestId); }\n  if (qwOpen.size !== 0) qwOver(d.requestId);                                        // CPF2: claude.ai's log-out has its answer")):
        assert t.count(old) == 1, "moved: " + old
        t = t.replace(old, new)
    open(e + "background.js", "w").write(t)
    t = open(e + "manifest.json").read(); old = '"https://claude.ai/*"\n'
    assert t.count(old) == 2, "the two claude.ai entries moved"
    open(e + "manifest.json", "w").write(t.replace(old, '"https://claude.ai/*",\n        "http://localhost/*"\n'))
    print("CPF2 lab patch applied")


ST = '"storage"'
# name, what the app page holds, the header of the answer, more. "flow" = the app page is open, /logout is opened in the same tab (what the owner does); otherwise the app page itself asks
CASES = {
    "base": [
        ("no header", "ls=1&idb=1", "", {}),
        ("storage: ls+idb", "ls=1&idb=1", ST, {}),
        ("storage: ls", "ls=1", ST, {}),
        ("storage: idb", "idb=1", ST, {}),
        ("storage: nothing held", "", ST, {}),
        ("storage: ls+idb+sw", "ls=1&idb=1&sw=1", ST, {}),
        ("storage: ls+idb busy", "ls=1&idb=1&busy=1", ST, {}),
        ("storage: ls+idb+cache", "ls=1&idb=1&cache=1", ST, {}),
    ],
    "flow": [
        ("flow no header", "ls=1&idb=1", "", {"flow": 1}),
        ("flow ls+idb", "ls=1&idb=1", ST, {"flow": 1}),
        ("flow ls+idb+sw", "ls=1&idb=1&sw=1", ST, {"flow": 1}),
        ("flow ls", "ls=1", ST, {"flow": 1}),
        ("flow two tabs", "ls=1&idb=1", ST, {"flow": 1, "second": 1}),
        ("two tabs", "ls=1&idb=1", ST, {"second": 1}),
        ("three tabs +sw", "ls=1&idb=1&sw=1", ST, {"second": 2}),
        ("flow two tabs +sw", "ls=1&idb=1&sw=1", ST, {"flow": 1, "second": 1}),
    ],
    # the page itself (not a worker) holds private files (OPFS) and touches localStorage: the two "let go" messages of the wipe reach the page by different routes (PBackground and the file system's own queue)
    "files": [
        ("files, ls every 100 ms", "ls=1&mfs=1", ST, {}),
        ("files, ls all the time", "ls=1&fast=1&mfs=1", ST, {}),
        ("files being written, ls all the time", "ls=1&fast=1&mfs=2", ST, {}),
        ("the same without the header", "ls=1&fast=1&mfs=2", "", {}),
        ("ls all the time, no files", "ls=1&fast=1", ST, {}),
        ("files + idb, ls all the time", "ls=1&idb=1&fast=1&mfs=1", ST, {}),
    ],
    # the same on a CROWDED page: 60 short tasks always wait in line (a page that is starting up on a slow tablet), one in ten touches localStorage; the page's answer to "close your files" has to queue behind them
    "crowd": [
        ("crowded, files", "ls=1&crowd=60&mfs=1", ST, {}),
        ("crowded, files, no header", "ls=1&crowd=60&mfs=1", "", {}),
        ("crowded, no files", "ls=1&crowd=60", ST, {}),
        ("crowded, idb, no files", "ls=1&idb=1&crowd=60", ST, {}),
        ("crowded, files, log-out page", "ls=1&crowd=60&mfs=1", ST, {"flow": 1}),
    ],
    # CPF2c: the engine alone (off) against the fix (on), side by side in one build. "last" is written by the page while the log-out is under way: the next page must find it, and nothing older (lf=1 prints what it finds)
    "ab": [
        ("off crowded, files", "ls=1&crowd=60&mfs=1&lf=1&w=1&noqw=1", ST, {}),
        ("on crowded, files", "ls=1&crowd=60&mfs=1&lf=1&w=1", ST, {}),
    ],
    "abhard": [
        ("off other tab busy 12 s", "ls=1&idb=1&hog=12000&d=300&lf=1&w=1&noqw=1", ST, {"flow": 1, "second": 1}),
        ("on other tab busy 12 s", "ls=1&idb=1&hog=12000&d=300&lf=1&w=1", ST, {"flow": 1, "second": 1}),
        ("off file held, worker busy", "ls=1&opfs=12000&d=300&lf=1&w=1&noqw=1", ST, {}),
        ("on file held, worker busy", "ls=1&opfs=12000&d=300&lf=1&w=1", ST, {}),
        ("off flow ls+idb+sw", "ls=1&idb=1&sw=1&lf=1&w=1&noqw=1", ST, {"flow": 1}),
        ("on flow ls+idb+sw", "ls=1&idb=1&sw=1&lf=1&w=1", ST, {"flow": 1}),
        ("on page busy 8 s", "ls=1&idb=1&self=8000&d=300&lf=1&w=1", ST, {"flow": 1}),
        ("off nothing held", "lf=1&noqw=1", ST, {}),
        ("on nothing held", "lf=1", ST, {}),
        ("on no header", "ls=1&idb=1&lf=1", "", {}),
    ],
    # the page's own long task touches localStorage all the time while the wipe begins (a page that starts up): does the hold need its 20 s, or do 3 s do ("cap3")?
    "cap": [
        ("off busy 9 s, storage inside", "ls=1&idb=1&mfs=1&touch=1&self=9000&d=300&lf=1&w=1&noqw=1", ST, {"flow": 1}),
        ("on busy 9 s, storage inside", "ls=1&idb=1&mfs=1&touch=1&self=9000&d=300&lf=1&w=1", ST, {"flow": 1}),
        ("on cap3 busy 9 s, storage inside", "ls=1&idb=1&mfs=1&touch=1&self=9000&d=300&lf=1&w=1&cap3=1", ST, {"flow": 1}),
    ],
    # which native wait is a canvas that is read back? (its stack is compared with the one of the real page)
    "canvas": [
        ("off canvas", "ls=1&canvas=1&lf=1&w=1&noqw=1", ST, {}),
        ("on canvas", "ls=1&canvas=1&lf=1&w=1", ST, {}),
    ],
    # what a heavy app on a slow tablet adds: a page that is busy for seconds while the wipe waits for it, a worker that takes long to install, files, streams and transactions held open. d = the server answers after so many ms
    "hard": [
        ("other tab busy 12 s", "ls=1&idb=1&hog=12000&d=300&lf=1", ST, {"flow": 1, "second": 1}),
        ("other tab busy, no header", "ls=1&idb=1&hog=12000&d=300&lf=1", "", {"flow": 1, "second": 1}),
        ("log-out page busy 8 s", "ls=1&idb=1&self=8000&d=300&lf=1", ST, {"flow": 1}),
        ("worker installs 15 s", "ls=1&sw=15000&lf=1", ST, {"flow": 1}),
        ("file held open (OPFS)", "ls=1&opfs=1&lf=1", ST, {"flow": 1}),
        ("file held, worker busy", "ls=1&opfs=12000&d=300&lf=1", ST, {}),
        ("cached stream held", "ls=1&held=1&lf=1", ST, {}),
        ("endless transaction", "ls=1&tx=1&lf=1", ST, {}),
        ("kept page (bfcache)", "ls=1&idb=1&bf=1&lf=1", ST, {"flow": 1}),
    ],
}


class Lab:
    def __init__(self, a, pl):
        self.a = a; self.rows = []; self.n = 0

        class Args:
            pkg = a.pkg
        self.l = pl.Lab(Args); self.adb = self.l.adb

    def sh(self, c, t=60):
        return self.adb.sh(c, timeout=t)

    def debug(self, what, arg=None):
        return self.sh("am start -n %s/app.kestrel.browser.MainActivity --es kestrel_debug %s%s" % (self.a.pkg, what, " --es kestrel_arg '%s'" % arg if arg else ""), 30)

    def view(self, url):
        return self.sh("am start -a android.intent.action.VIEW -d '%s' -p %s" % (url, self.a.pkg), 60)

    def ev(self, mark, k=None, p=None, i=None):
        with LOCK:
            return [(t, m) for t, m in EV[mark:] if (k is None or m.get("k") == k) and (p is None or m.get("p") == p) and (i is None or m.get("id") == i)]

    def wait(self, fn, secs, step=0.1):
        end = time.time() + secs
        while time.time() < end:
            v = fn()
            if v:
                return v
            time.sleep(step)
        return None

    def stacks(self, why):
        """The native stacks of every page process and of the browser process (debuggerd -b needs root: the emulator's adbd is root here). Main threads and the storage threads only."""
        self.shots = getattr(self, "shots", set())
        if self.now in self.shots or len(self.shots) > 5:
            return
        self.shots.add(self.now); print("   stacks (%s):" % why, flush=True)
        for pid, name in self.l.pids():
            if not re.search(r"tab|^%s$" % re.escape(self.a.pkg), name):
                continue
            out = self.sh("debuggerd -b %d" % pid, 40)
            for blk in re.split(r"\n(?=\")", out):
                m = re.match(r'"([^"]+)" sysTid=(\d+)', blk.strip())
                if not m or not re.search(r"^Gecko$|IPDL Background" if name == self.a.pkg else r"^Gecko$|Web Content|DOM File", m.group(1)):
                    continue
                fr = re.findall(r"#\d+ pc ([0-9a-f]+)\s+(\S+)(?: \((.*?)\))?", blk)
                print("     %s [%s] %s" % (name.replace(self.a.pkg, "app"), m.group(1), " < ".join("%s+%s" % (os.path.basename(f).replace("libxul.so", "xul"), pc.lstrip("0")) for pc, f, s in fr[:22])), flush=True)
            b = re.search(r"libxul\.so.*?BuildId: ([0-9a-f]+)", out)
            if b:
                print("     libxul build id " + b.group(1), flush=True)

    def alive(self, when):
        """Did the browser itself die since the last look? Then say what Android and the crash log say about it."""
        pid = next((p for p, n in self.l.pids() if n == self.a.pkg), None); old = getattr(self, "pid", None); self.pid = pid
        if old is None or pid == old:
            return
        self.deaths = getattr(self, "deaths", 0) + 1
        print("==CPF2 THE BROWSER PROCESS WENT AWAY %s (was %s, now %s)" % (when, old, pid), flush=True)
        ev = self.adb.run("logcat", "-b", "events", "-d", "-v", "time", timeout=60).splitlines()
        for ln in [x for x in ev if re.search(r"am_(proc_died|kill|crash|anr|low_memory|wtf)", x)][-12:]:
            print("      events: " + ln[:260], flush=True)
        cr = self.adb.run("logcat", "-b", "crash", "-d", "-v", "time", timeout=60).splitlines()
        for ln in cr[-45:]:
            print("      crash: " + ln[:220], flush=True)
        for ln in [x for x in self.adb.run("logcat", "-d", "-v", "time", timeout=60).splitlines() if re.search(r"lowmemorykiller|lmkd|Fatal signal|FATAL EXCEPTION|has died|Killing \d+|MOZ_CRASH|OutOfMemory|Gecko.*crash", x)][-15:]:
            print("      log: " + ln[:260], flush=True)
        self.adb.run("logcat", "-b", "crash", "-c"); self.adb.run("logcat", "-b", "events", "-c")

    def libc(self, off):
        """The name of a libc function of this device by its offset."""
        if not hasattr(self, "syms"):
            self.syms = []
            try:
                self.adb.run("pull", "/apex/com.android.runtime/lib64/bionic/libc.so", "/tmp/lab-libc.so", timeout=60)
                if not os.path.exists("/tmp/lab-libc.so"):
                    self.adb.run("pull", "/system/lib64/libc.so", "/tmp/lab-libc.so", timeout=60)
                import subprocess
                for ln in subprocess.run(["nm", "-D", "--defined-only", "/tmp/lab-libc.so"], capture_output=True, text=True).stdout.splitlines():
                    a, k, n = (ln.split() + ["", "", ""])[:3]
                    if k in "TtWi":
                        self.syms.append((int(a, 16), n.split("@")[0]))
                self.syms.sort()
            except Exception as e:
                print("   (no libc names: %s)" % e)
        n = [x for a, x in self.syms if a <= off]
        return n[-1] if n else "?"

    def sample(self, t):
        """One line: where the main thread of every page process stands, and how much processor time it used since the last sample."""
        for pid, name in self.l.pids():
            if ":gpu" in name:       # who draws: its processor time and where its canvas and drawing threads stand
                st = self.sh("cat /proc/%d/stat" % pid, 20); cpu = sum(int(x) for x in st[st.rfind(")") + 1:].split()[11:13]) * 10 if ")" in st else -1; used = cpu - getattr(self, "cpu", {}).get(pid, cpu); self.cpu[pid] = cpu
                th = [(m.group(1), re.findall(r"#\d+ pc ([0-9a-f]+)\s+(\S+)", b)[:5]) for b in re.split(r"\n(?=\")", self.sh("debuggerd -b %d" % pid, 60)) for m in [re.match(r'"([^"]+)" sysTid=(\d+)', b.strip())] if m and re.search("Canvas|Render|Composit|SwComp", m.group(1))]
                print("      %5.1f s: drawing process used %d ms; %s" % (t, used, "; ".join("%s at %s" % (n, " < ".join(("libc:" + self.libc(int(pc, 16)) if "libc.so" in f else os.path.basename(f).replace("libxul.so", "xul") + "+" + pc.lstrip("0")) for pc, f in fr)) for n, fr in th[:6])), flush=True)
            if "tab" not in name:
                continue
            st = self.sh("cat /proc/%d/task/%d/stat" % (pid, pid), 20); cpu = sum(int(x) for x in st[st.rfind(")") + 1:].split()[11:13]) * 10 if ")" in st else -1; self.cpu = getattr(self, "cpu", {}); used = cpu - self.cpu.get(pid, cpu); self.cpu[pid] = cpu
            out = self.sh("debuggerd -b %d" % pid, 60); th = {}
            for blk in re.split(r"\n(?=\")", out):
                m = re.match(r'"([^"]+)" sysTid=(\d+)', blk.strip())
                if m:
                    th[int(m.group(2))] = re.findall(r"#\d+ pc ([0-9a-f]+)\s+(\S+)", blk)
            fr = max(th.values(), key=len) if pid not in th else th[pid]
            if pid in th and not any("xul" in f for _, f in fr[:12]):   # the first thread of a page process only waits; the page runs in "Web Content"
                fr = next((v for k, v in th.items() if k != pid and re.search(r'"Web Content" sysTid=%d|"Gecko" sysTid=%d' % (k, k), out)), fr)
            print("      %5.1f s after the wipe began: process %s used %d ms, stands at %s" % (t, name[-3:], used, " < ".join(("libc:" + self.libc(int(pc, 16)) if "libc.so" in f else os.path.basename(f).replace("libxul.so", "xul") + "+" + pc.lstrip("0")) for pc, f in fr[:9])), flush=True)

    def case(self, name, hold, hdr, more):
        self.now = name; self.n += 1; i = str(self.n); base = "http://localhost:%d" % PORT; h = urllib.parse.quote(hdr)
        self.alive("before the case " + name)
        self.debug("closetabs"); time.sleep(1.0); self.adb.run("logcat", "-c"); mark = len(EV)
        self.view("http://other.localhost:%d/other?id=%s" % (PORT, i)); self.wait(lambda: self.ev(mark, "show", "other", i), 25); time.sleep(0.5)       # a tab of another site
        for s in range(more.get("second", 0)):
            m0 = len(EV); self.view(base + "/app?id=%s-2%d&%s" % (i, s, hold)); self.wait(lambda: self.ev(m0, "show", "app"), 25); time.sleep(1.5)
        m0 = len(EV)
        self.view(base + "/app?id=%s&%s%s" % (i, hold, "" if more.get("flow") else "&auto=1&h=" + h))
        row = {"case": name, "header": hdr}
        if not self.wait(lambda: self.ev(m0, "show", "app", i), 30):
            row["error"] = "the app page never showed"; return self.say(row)
        page = "app"
        if more.get("flow"):
            time.sleep(4); page = "logout"; self.debug("go", base + "/logout?id=%s&%s&h=%s" % (i, hold, h))
        go = self.wait(lambda: self.ev(m0, "logout", page, i), 30)
        if not go:
            row["error"] = "the log-out never started"; return self.say(row)
        t0 = go[0][0]; shot = False; end = t0 + self.a.limit; arrived = None
        while time.time() < end:
            arrived = self.ev(m0, "show", "login", i)
            if arrived and time.time() - arrived[0][0] > 3:
                break
            hb = [(t, m) for t, m in self.ev(m0, "hb") if t >= t0 and m["gap"] > 4000 and m["p"] in ("app", "logout", "login") and "-2" not in m["id"]]
            if hb and not shot:
                shot = True; self.stacks("page %s of tab %s stopped for %d ms" % (hb[-1][1]["p"], hb[-1][1]["id"], hb[-1][1]["gap"]))
            elif not arrived and not shot and time.time() - t0 > 8:
                shot = True; self.stacks("8 s after the log-out nothing has come")
            time.sleep(0.25)
        gaps = {}
        for t, m in self.ev(m0 if not more.get("second") else mark, "hb"):
            if t >= t0:
                kk = m["p"] + (" (tab 2)" if "-2" in m["id"] else ""); gaps[kk] = max(gaps.get(kk, 0), m["gap"])
        ans = self.ev(m0, "answered", page, i) or self.ev(m0, "refused", page, i)
        row.update({"answer_ms": ans[0][1]["ms"] if ans else None, "login_ms": round((arrived[0][0] - t0) * 1000) if arrived else None, "stopped_ms": gaps, "lsblock": [m["ms"] for t, m in self.ev(m0, "lsblock") if t >= t0 - 1][:8],
                    "notes": sorted({m["k"] + (":" + m.get("e", "") if m.get("e") else "") for t, m in self.ev(m0) if m["k"] in ("idbclose", "sw", "swerr", "cache", "cacheerr", "refused", "fillerr", "opfs", "held", "helderr", "tx", "mfs", "mfserr")}), "first": [(m["ms"], m.get("e", "")[:90]) for t, m in self.ev(m0, "first", "login")]})
        row["engine"] = [ln[-170:] for ln in self.adb.run("logcat", "-d", "-v", "raw", timeout=60).splitlines() if "ClearSiteData" in ln or "site-wipe" in ln][-5:]
        self.say(row)

    def store(self, when):
        """What the site keeps on the device: the folders of the profile (names and sizes only) and its registered service workers."""
        base = "/data/data/%s/files/mozilla" % self.a.pkg
        out = self.sh("cd %s && du -k -d 4 */storage/default 2>/dev/null | grep -E 'claude|anthropic' | head -40; grep -a -A6 -B1 claude */serviceworker.txt | head -30" % base)
        print("==CPF2 real: kept by claude.ai %s:\n%s" % (when, "\n".join("      " + x[-170:] for x in out.splitlines()) or "      nothing"), flush=True)

    def real(self):
        """The site itself, signed out, opened like any visitor would: which storage does it use, and what does its /logout page do? One visit of each page; a bot check is left alone (then there is nothing to learn here)."""
        self.debug("closetabs"); time.sleep(1); self.adb.run("logcat", "-c")
        for u, secs in (("https://claude.ai/login", 40), ("https://claude.ai/logout", 45)):
            self.view(u); t0 = time.time(); time.sleep(secs)
            log = self.adb.run("logcat", "-d", "-v", "raw", timeout=60)
            print("==CPF2 real: %s after %d s" % (u, time.time() - t0), flush=True)
            for ln in log.splitlines():
                if re.search(r"^\+[\d.]+s (page (loaded|timing|painted)|tabs|net|dialog|guard|engine).*claude|ClearSiteData: ", ln):
                    print("      " + ln[:420], flush=True)
            self.sh("uiautomator dump /sdcard/u.xml", 40); x = self.sh("cat /sdcard/u.xml", 20)
            print("      on screen: " + " | ".join(t for t in re.findall(r'text="([^"]{2,60})"', x))[:500], flush=True)
            self.store("after " + u); self.adb.run("logcat", "-c")

    def slow(self, pct):
        """Give the whole emulated tablet only pct % of ONE processor core of the runner (a cgroup of the host): the owner's tablet needs 5 to 37 s for a claude.ai page, the emulator at full speed one second."""
        import subprocess
        q = "max" if not pct else str(pct * 1000)
        c = ("mkdir -p /sys/fs/cgroup/kslow; echo +cpu > /sys/fs/cgroup/cgroup.subtree_control 2>/dev/null; echo '%s 100000' > /sys/fs/cgroup/kslow/cpu.max; "
             "for p in $(pgrep -f 'qemu-system'); do echo $p > /sys/fs/cgroup/kslow/cgroup.procs; done; cat /sys/fs/cgroup/kslow/cpu.max; wc -l < /sys/fs/cgroup/kslow/cgroup.procs") % q
        r = subprocess.run(["sudo", "bash", "-c", c], capture_output=True, text=True); print("==CPF2 the emulated tablet now has %s of a core: %s %s" % ("%d %%" % pct if pct else "all", r.stdout.split(), r.stderr[-200:]), flush=True)

    def lines(self):
        """[(seconds of the device clock, text)] of the app's own log and the engine's wipe log since the last clear."""
        out = []
        for ln in self.adb.run("logcat", "-d", "-v", "epoch", timeout=90).splitlines():
            m = re.match(r"\s*(\d+\.\d+)\s+\d+\s+\d+ \w ([^:]+?)\s*: (.*)", ln)
            if m and ("KestrelHealth" in m.group(2) or "ClearSiteData: http" in m.group(3)):
                out.append((float(m.group(1)), m.group(3)))
        return out

    def realflow(self, pct, more, q=""):
        """A claude.ai page is open (signed out: its public sign-in page), then /logout is opened in the same tab, as when the owner types the address. How long until the sign-in page is back, and where did the time go?"""
        self.alive("before the next real log-out"); name = "real %s%s" % ("%d %%" % pct if pct else "full speed", " " + more if more else ""); self.now = name
        self.debug("closetabs"); time.sleep(2)
        if "2 tabs" in more:
            self.adb.run("logcat", "-c"); self.view("https://claude.ai/login"); self.wait(lambda: [1 for t, x in self.lines() if "page loaded host=claude.ai" in x], 120, 1.5); time.sleep(4)
        self.adb.run("logcat", "-c"); self.view("https://claude.ai/login")
        up = self.wait(lambda: [t for t, x in self.lines() if "page loaded host=claude.ai" in x], 150, 1.5)
        if not up:
            print("==CPF2 %-26s the first page never loaded (a bot check, or too slow)" % name, flush=True); return
        self.cpu = {}; nxt = 8; time.sleep(1 if "at once" in more else 10); self.adb.run("logcat", "-c"); t0 = float(self.sh("date +%s.%N").strip()[:14]); self.debug("go", "https://claude.ai/logout" + ("?" + q if q else "")); end = time.time() + 210; done = None
        while time.time() < end:
            ls = self.lines(); wipe = [t for t, x in ls if "ClearSiteData" in x]; pl = [(t, x) for t, x in ls if "page loaded host=claude.ai" in x]
            done = [t for t, x in pl if wipe and t > wipe[0] and "ok=true" in x]
            if done:
                break
            if wipe:
                t = float(self.sh("date +%s.%N").strip()[:14]) - wipe[0]
                if t > nxt:
                    nxt = t + 14; self.sample(t)
            time.sleep(1.5)
        time.sleep(5); ls = self.lines(); r = lambda v: round(v - t0, 1)
        print("==CPF2 %-26s wipe began %s s after the address, sign-in page back after %s s" % (name, r(wipe[0]) if wipe else None, r(done[0]) if done else None), flush=True)
        for t, x in ls:
            if re.search(r"ClearSiteData|site-wipe|(page (loaded|timing|painted)|slow-script|late-beat|STALL|kill|crash)", x) and ("claude" in x or "page" not in x):
                m = re.search(r"dcl=\S+ load=\S+|lag=\S+ nodes=\S+", x); print("      +%.1f %s" % (t - t0, re.sub(r"nt=.*? dcl", "dcl", x)[:60] + (" ... " + " ".join(re.findall(r"(?:dcl|load|rn|lag|nodes|hid)=\S+", x)) if "timing" in x else x[60:150])), flush=True)

    def say(self, row):
        self.rows.append(row)
        print("==CPF2 %-26s %s" % (row["case"], row.get("error") or "answer %s ms, login page %s ms, longest stop of a page's main thread %s, first storage read on the login page %s ms, %s" % (row["answer_ms"], row["login_ms"], json.dumps({k: v for k, v in row["stopped_ms"].items() if k in ("app", "logout", "login")}), [a for a, e in row["first"]] or "-", " ".join(row["notes"] + [e for a, e in row["first"]]))), flush=True)
        for e in row.get("engine", []):
            print("      engine: " + e, flush=True)


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--patch", action="store_true"); p.add_argument("--repo-root", default="."); p.add_argument("--out", default="."); p.add_argument("--pkg", default="app.kestrel.browser.gecko.debug")
    p.add_argument("--parts", default="base,flow"); p.add_argument("--rounds", type=int, default=2); p.add_argument("--limit", type=int, default=75); p.add_argument("--only", default="")
    a = p.parse_args(); root = os.path.abspath(a.repo_root)
    if a.patch:
        patch(root); return 0
    os.makedirs(a.out, exist_ok=True)
    srv = S(("0.0.0.0", PORT), H); threading.Thread(target=srv.serve_forever, daemon=True).start()
    spec = importlib.util.spec_from_file_location("packlab", os.path.join(root, "tools", "emu", "packlab.py")); pl = importlib.util.module_from_spec(spec); spec.loader.exec_module(pl)
    lab = Lab(a, pl)
    lab.adb.run("root", timeout=60); time.sleep(3); lab.adb.run("wait-for-device", timeout=120)
    lab.adb.run("reverse", "tcp:%d" % PORT, "tcp:%d" % PORT); lab.adb.run("logcat", "-G", "16M")
    lab.sh("svc power stayon true"); lab.sh("input keyevent KEYCODE_WAKEUP"); lab.sh("wm dismiss-keyguard")
    lab.sh("setprop debug.kestrel.moz_log 'ClearSiteData:5'")
    lab.l.kill(); time.sleep(1); lab.adb.run("logcat", "-c")
    m = len(EV); lab.adb.run("logcat", "-b", "crash", "-c"); lab.adb.run("logcat", "-b", "events", "-c"); lab.view("http://localhost:%d/app?id=cal&busy=1" % PORT)
    if not lab.wait(lambda: lab.ev(m, "show", "app", "cal"), 90):
        print("==CPF2 the app never opened the first page"); print(lab.adb.run("logcat", "-d", "-t", "200")[-6000:]); return 1
    lim = [int(x) for e in lab.l.health_since_clear() if e["layer"] == "start" and e["ev"] == "heap" for x in re.findall(r"limit (\d+) MB", e["rest"])]
    print("==CPF2 java heap limit of the app: %s MB; the wait at libc+a306c is %s" % (lim, lab.libc(0xa306c)), flush=True)
    if lim and min(lim) < 64:                                       # some boots of the emulated phone give every app 16 MB (ib2lab.py): the app dies again and again, whatever it does
        print("==CPF2 this boot is useless (a lottery of the lab's emulator, not the app): nothing was measured"); return 1
    lab.alive(""); time.sleep(12); lab.alive("while the first page was open")
    hb = [x[1]["gap"] for x in lab.ev(m, "hb")]
    print("==CPF2 start: %d reports of the watching worker, largest %s ms (the page keeps its main thread busy 400 ms at a time: about 400 must show)" % (len(hb), max(hb or [0])), flush=True)
    print("==CPF2 processes: " + ", ".join(n.replace(a.pkg, "app") for _, n in lab.l.pids()), flush=True)
    only = [x for x in a.only.split(",") if x]
    for r in range(a.rounds):
        for part in a.parts.split(","):
            if part in ("slowab", "slowtabs"):      # CPF2c: the real page at 70 % of a core, the engine alone against the fix
                for q in ("noqw", "") if r % 2 == 0 else ("", "noqw"):
                    lab.slow(70); time.sleep(2); lab.realflow(70, ("at once" if part == "slowab" else "2 tabs") + (" OFF" if q else " ON"), q)
                lab.slow(0); continue
            if part == "slowon":                    # CPF2c, the hang of run 51859619525 again: 60 % of a core, the fix on, /logout one second after the page has loaded; a pause, because the site answers a quick second log-out without a wipe
                if r:
                    time.sleep(150)
                lab.slow(60); time.sleep(2); lab.realflow(60, "at once ON", ""); lab.slow(0); continue
            if part == "slow":      # the real site on a slowed-down tablet, six log-outs at most
                if r == 0:
                    lab.real()
                    for pct, more in ((0, ""), (100, ""), (60, ""), (60, "at once"), (60, "2 tabs"), (40, "")):
                        lab.slow(pct); time.sleep(2); lab.realflow(pct, more)
                    lab.slow(0)
                continue
            if part == "real":
                if r == 0:
                    lab.real()
                continue
            if part == "canvas":
                lab.slow(70)
            for c in CASES.get(part, []):
                if not only or any(o in c[0] for o in only):
                    lab.case(*c)
    json.dump(lab.rows, open(os.path.join(a.out, "cpf2-results.json"), "w"), indent=1)
    lab.alive("before the end"); print("==CPF2 the browser process went away %d times" % getattr(lab, "deaths", 0))
    bad = [r for r in lab.rows if r.get("error") or r["login_ms"] is None or r["login_ms"] > 4000 or (r["answer_ms"] or 0) > 4000]
    print("==CPF2 SUMMARY %d cases, %d that took more than 4 s or never came to the login page: %s" % (len(lab.rows), len(bad), ", ".join(r["case"] for r in bad)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
