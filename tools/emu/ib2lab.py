#!/usr/bin/env python3
"""IB2 (owner message 2026-12-24T05:45Z): does Back bring the last TWO pages back live, at once, without the network? On the real engine, with the engine's own reasons when it refuses a page.

  python3 -I tools/emu/ib2lab.py --patch --repo-root .            on the runner, before the debug APK is built: a probe script joins the extension, the engine's log goes to logcat, two debug commands are added. Never committed.
  python3 -u -I tools/emu/ib2lab.py --out DIR --repo-root . --pkg app.kestrel.browser.gecko.debug --parts matrix,sites

matrix: small pages that hold one kind of open request or feature each (the kinds that real sites hold), left in every way a page is left (tap, script, form, typed address), then Back (and Back again).
sites:  public sites opened, a link tapped, another link tapped, then Back twice, like the owner does.
Ground truth = the page's own `pageshow.persisted` and a token made when the document was created (the same token = the same live page), and the requests the server got after Back. Reasons = the engine's own log
(MOZ_LOG SHIPBFCache + PageCache). Everything is printed to the job log between "==IB2" markers (artifacts cannot be downloaded from the sandbox). x86 emulator: only the kinds and the differences count.
"""
import argparse, base64, hashlib, http.server, importlib.util, json, os, re, socketserver, struct, subprocess, sys, threading, time, urllib.parse

PORT = 8089
EV = []                 # (host time, dict) of everything the pages and the probe said
REQ = []                # (host time, path) of every request the server got
LOCK = threading.Lock()
SCROLL = []             # pixels the page in front is asked to scroll by (the probe's next links message gets it as the answer)
CLIP = []               # the film file, when there is one


# ------------------------------------------------------------------ pages
BASE = r"""<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>%(name)s</title>
<style>body{font:18px sans-serif;margin:0}.b{height:100px;border-bottom:1px solid #ccd;box-sizing:border-box}.b a{display:block;height:100%%;line-height:100px;padding-left:16px}</style></head><body>
<div id="x"></div>%(body)s<div id="bl"></div><script>
var P=%(name_js)s, ID=%(id_js)s, TOK=Math.random().toString(36).slice(2,9), ticks=0, NEXT=%(next_js)s, H='';
for(var i=0;i<40;i++)H+='<div class="b"><a href="'+NEXT+'">'+P+' block '+i+'</a></div>'; document.getElementById('bl').innerHTML=H;
function L(k,o){o=o||{};o.k=k;o.p=P;o.id=ID;o.tok=TOK;o.y=Math.round(scrollY);o.t=Date.now();try{navigator.sendBeacon('/log',JSON.stringify(o));}catch(e){}}
var WORKS=function(){return 'n/a';};
addEventListener('pageshow',function(e){L('show',{ps:e.persisted?1:0,ticks:ticks});var t0=ticks;setTimeout(function(){L('alive',{d:ticks-t0});},700);if(e.persisted)setTimeout(function(){L('works',{w:String(WORKS())});},4500);});
addEventListener('pagehide',function(e){L('hide',{ps:e.persisted?1:0});});
addEventListener('click',function(e){L('click',{cx:e.clientX,cy:e.clientY,dpr:devicePixelRatio,dp:e.defaultPrevented?1:0});},true);
addEventListener('click',function(){var t0=ticks;setTimeout(function(){L('stay',{w:String(WORKS()),d:ticks-t0});},3500);},true);
setInterval(function(){ticks++;},100);
if((performance.getEntriesByType('navigation')[0]||{}).type==='navigate')setTimeout(function(){scrollTo(0,1200);},250);
%(js)s
L('dom');
</script></body></html>"""

# what page A holds open while it is left
KEEP = {
    "static": "",
    # a heavy page that polls: 6000 elements and about 24 MB of its own data
    "heavy": "var big=[];for(var i=0;i<24;i++){var u=new Uint8Array(1048576);for(var j=0;j<u.length;j+=512)u[j]=j;big.push(u);}var h='';for(i=0;i<3000;i++)h+='<p><b>line '+i+'</b></p>';var d=document.createElement('div');d.innerHTML=h;document.body.appendChild(d);setInterval(function(){fetch('/tick?ms=400').catch(function(){});},250);",
    # a picture that was still on its way when the page was left (served after 3 s): is it there 4.5 s after Back?
    "ws1": "var sk=0,s1;function op(){sk++;s1=new WebSocket('ws://'+location.host+'/ws');s1.onclose=function(){setTimeout(op,500);};}op();WORKS=function(){return sk===1&&s1.readyState===1?'the first socket is still open':'SOCKET LOST ('+sk+' sockets, state '+s1.readyState+')';};",
    "latepic": "var im=new Image();im.width=50;im.onerror=function(){window.LOST=1;};addEventListener('load',function(){setTimeout(function(){im.src='/pic?s=3&r='+ID;document.getElementById('x').appendChild(im);},300);});WORKS=function(){return window.LOST?'PICTURE LOST':im.complete&&im.naturalWidth>0?'picture there':'PICTURE MISSING';};",
    "slowpic": "var im=new Image();im.width=50;addEventListener('load',function(){setTimeout(function(){im.src='/pic?s=4&r='+ID;document.getElementById('x').appendChild(im);},200);});WORKS=function(){return im.complete&&im.naturalWidth>0?'picture there':'PICTURE MISSING';};",
    "mp4": "var v=document.createElement('video');v.muted=true;v.loop=true;v.autoplay=true;v.width=200;v.src='/clip.mp4';document.getElementById('x').appendChild(v);WORKS=function(){return v.error?'ERROR '+v.error.code:(v.paused?'paused':'playing')+' at '+v.currentTime.toFixed(1);};",
    "img": "var im=new Image();im.src='/hang?s=60&k=img';document.getElementById('x').appendChild(im);",
    "xhr": "var r=new XMLHttpRequest();r.open('GET','/hang?s=60&k=xhr');r.send();",
    "xhr-retry": "function go(){var r=new XMLHttpRequest();r.open('GET','/hang?s=60&k=xr');r.onerror=r.onabort=function(){go();};r.send();}go();",
    "fetch-retry": "(async function(){for(;;){try{await fetch('/hang?s=25&k=fr');}catch(e){}}})();",
    "fetch-retry-1s": "var st=0,busy=0;(async function(){for(;;){st++;busy=1;try{await fetch('/hang?s=25&k=f1');}catch(e){busy=0;await new Promise(function(r){setTimeout(r,1000);});}}})();WORKS=function(){return busy?'polling again':'NOT polling';};",
    "poll": "var good=0;setInterval(function(){fetch('/tick?ms=400').then(function(){good=Date.now();}).catch(function(){});},250);WORKS=function(){return Date.now()-good<1500?'polls answered':'NO POLLS';};",
    "poll-slow": "setInterval(function(){fetch('/tick?ms=300').catch(function(){});},2000);",
    "pixel": "setInterval(function(){(new Image()).src='/tick?ms=500&q='+Math.random();},300);",
    "ws": "var S;function ws(){S=new WebSocket('ws://'+location.host+'/ws');S.onclose=function(){L('wsclose');setTimeout(ws,500);};}ws();WORKS=function(){return S.readyState===1?'socket open':'SOCKET '+S.readyState;};",
    "sse": "var es=new EventSource('/sse'),sm=0;es.onmessage=function(){sm=Date.now();};WORKS=function(){return Date.now()-sm<1500?'messages arrive':'NO MESSAGES state '+es.readyState;};",
    "script": "var s=document.createElement('script');s.src='/hang?s=60&k=js';document.head.appendChild(s);",
    "iframe": "var f=document.createElement('iframe');f.src='http://127.0.0.1:%d/frame?s=60';document.getElementById('x').appendChild(f);" % PORT,
    "iframe-poll": "var f=document.createElement('iframe');f.src='http://127.0.0.1:%d/framepoll';document.getElementById('x').appendChild(f);" % PORT,
    "worker": "var w=new Worker('/worker.js');",
    "sharedworker": "var w=new SharedWorker('/worker.js');w.port.start();",
    "click-pixel": "addEventListener('click',function(){(new Image()).src='/tick?ms=1500&k=cp';},true);",
    "click-fetch": "addEventListener('click',function(){fetch('/tick?ms=1500&k=cf',{keepalive:true}).catch(function(){});},true);",
    "abort-log": "var r=new XMLHttpRequest();r.open('GET','/hang?s=60&k=al');r.onabort=r.onerror=function(){(new Image()).src='/tick?ms=2000&k=err';};r.send();",
    "unload": "addEventListener('unload',function(){});",
    "beforeunload": "addEventListener('beforeunload',function(){});",
    "busy": "setInterval(function(){var e=Date.now()+400;while(Date.now()<e);},450);",
    "lock": "navigator.locks&&navigator.locks.request('x',function(){return new Promise(function(){});});",
    "mse": "var v=document.createElement('video');v.muted=true;v.width=200;document.getElementById('x').appendChild(v);var ms=new MediaSource();v.src=URL.createObjectURL(ms);",
    "bcast": "var bc=new BroadcastChannel('a');bc.onmessage=function(){};",
    "idb": "var q=indexedDB.open('ib2',1);q.onupgradeneeded=function(){q.result.createObjectStore('s');};q.onsuccess=function(){window.db=q.result;};",
}
# the ways it is left ("tap" = the plain link)
LEAVE = {
    "tap": "",
    "js": "addEventListener('click',function(e){var a=e.target.closest('a');if(a){e.preventDefault();location.href=a.href;}});",
    "js-late": "addEventListener('click',function(e){var a=e.target.closest('a');if(a){e.preventDefault();setTimeout(function(){location.href=a.href;},300);}});",
    # a site that handles taps itself (its listener is added again at every tap, so it runs last) and asks for the page with fetch first; the second tap is a plain one
    "spa": "var taps=0;addEventListener('click',function(){removeEventListener('click',hb,false);addEventListener('click',hb,false);},true);function hb(e){var a=e.target.closest('a');if(!a||taps++>0)return;e.preventDefault();history.pushState({},'',location.pathname+location.search+'&spa=1');fetch('/tick?ms=100');L('spa');}",
    # the first tap starts the film (Kestrel lets no film start by itself), the second one leaves
    "play": "var pl=0;addEventListener('click',function(e){if(pl++)return;e.preventDefault();var v=document.querySelector('video');v.play().then(function(){L('spa',{v:v.currentTime});},function(x){L('spa',{v:String(x)});});});",
    # a button of the page, not a link: its script asks for the next page, or for an app that is not there (then the page stays and must keep its requests), or a timer asks for the app without any tap
    "btn": "addEventListener('click',function(e){var a=e.target.closest('a');if(!a)return;var h=a.href;a.removeAttribute('href');a.blur();e.preventDefault();setTimeout(function(){location.href=h;},0);},true);",
    "app": "addEventListener('click',function(e){if(e.target.closest('a')){e.preventDefault();location.href='ib2lab://open';}},true);",
    "appclick": "addEventListener('click',function(e){if(e.isTrusted&&e.target.closest('a')){e.preventDefault();var l=document.createElement('a');l.href='ib2lab://open';l.click();}},true);",
    "applink": "addEventListener('click',function(e){var a=e.target.closest('a');if(a){a.href='ib2lab://open';}},true);",
    "apptimer": "addEventListener('click',function(e){e.preventDefault();},true);addEventListener('load',function(){setTimeout(function(){location.href='ib2lab://open';},900);});",
    "form": "addEventListener('click',function(e){var a=e.target.closest('a');if(a){e.preventDefault();var f=document.createElement('form');f.action=a.href.split('?')[0];f.innerHTML='<input name=id value='+ID+'><input name=slow value=0><button>go</button>';document.body.appendChild(f);f.requestSubmit(f.querySelector('button'));}});",
}


def page(name, q):
    keep = q.get("keep", "static"); leave = q.get("leave", "tap"); i = q.get("id", "0"); slow = q.get("slow", "0")
    if name == "a":
        nxt = "/b?id=%s&slow=%s&keep=%s&leave=%s%s" % (i, slow, q.get("keep2", "static"), q.get("leave2", "tap"), "&utm_source=x" if q.get("utm") else "")
        if q.get("cross"):
            nxt = "http://127.0.0.1:%d%s" % (PORT, nxt)
        nxt = {"dl": "/file?id=" + i, "204": "/empty?id=" + i, "mail": "mailto:someone@example.com"}.get(q.get("next"), nxt)
    elif name == "b":
        nxt = "/c?id=%s&slow=%s" % (i, slow)
    else:
        nxt = "/d?id=%s" % i
    return (BASE % dict(name=name, name_js=json.dumps(name), id_js=json.dumps(i), next_js=json.dumps(nxt), body="", js=KEEP.get(keep, "") + "\n" + LEAVE.get(leave, ""))).encode()


class H(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *a):
        pass

    def _send(self, data, ctype="text/html; charset=utf-8", code=200, cache="max-age=600"):
        self.send_response(code)
        self.send_header("Content-Type", ctype); self.send_header("Content-Length", str(len(data))); self.send_header("Cache-Control", cache)
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers(); self.wfile.write(data)

    def _clip(self):
        """A small film made on the runner (--clip FILE), with byte ranges and at film speed after the first 300 KB, so that a playing page always has its request open."""
        try:
            data = open(CLIP[0], "rb").read()
        except (OSError, IndexError):
            return self._send(b"no clip", "text/plain", 404)
        m = re.match(r"bytes=(\d+)-(\d*)", self.headers.get("Range") or ""); a = int(m.group(1)) if m else 0; b = int(m.group(2)) if m and m.group(2) else len(data) - 1
        self.send_response(206 if m else 200); self.send_header("Content-Type", "video/mp4"); self.send_header("Accept-Ranges", "bytes"); self.send_header("Content-Length", str(b - a + 1))
        if m:
            self.send_header("Content-Range", "bytes %d-%d/%d" % (a, b, len(data)))
        self.end_headers()
        for o in range(a, b + 1, 32768):
            self.wfile.write(data[o:min(b + 1, o + 32768)]); self.wfile.flush()
            if o - a > 300000:
                time.sleep(0.15)

    def do_POST(self):
        n = int(self.headers.get("Content-Length") or 0)
        raw = self.rfile.read(n)
        try:
            m = json.loads(raw.decode("utf-8", "replace"))
            with LOCK:
                EV.append((time.time(), m))
        except ValueError:
            m = {}
        if self.path == "/probe":
            with LOCK:
                n = SCROLL.pop() if SCROLL and m.get("t") == "links" else 0
            return self._send(json.dumps({"scroll": n}).encode(), "application/json", 200, "no-store")
        self._send(b"", "text/plain", 200, "no-store")

    def do_GET(self):
        u = urllib.parse.urlparse(self.path); p = u.path; q = dict(urllib.parse.parse_qsl(u.query))
        with LOCK:
            REQ.append((time.time(), self.path))
        try:
            if p in ("/a", "/b", "/c", "/d"):
                if q.get("slow", "0") != "0" and p != "/a":
                    time.sleep(float(q["slow"]))
                return self._send(page(p[1:], q), cache=q.get("cc", "max-age=600"))
            if p == "/pic":
                time.sleep(float(q.get("s", "3"))); return self._send(base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="), "image/png", cache="no-store")
            if p == "/clip.mp4":
                return self._clip()
            if p == "/hang":
                time.sleep(float(q.get("s", "30"))); return self._send(b"", "text/plain", cache="no-store")
            if p == "/tick":
                time.sleep(float(q.get("ms", "100")) / 1000.0); return self._send(b"{}", "application/json", cache="no-store")
            if p == "/frame":
                return self._send(b"<body>frame<script>fetch('/hang?s=60&k=frame')</script>")
            if p == "/framepoll":
                return self._send(b"<body>frame<script>setInterval(function(){fetch('/tick?ms=400').catch(function(){})},250)</script>")
            if p == "/worker.js":
                return self._send(b"function go(){fetch('/hang?s=20&k=wk').catch(function(){}).then(function(){setTimeout(go,50)})}go();onconnect=function(){};", "text/javascript")
            if p == "/sse":
                self.send_response(200); self.send_header("Content-Type", "text/event-stream"); self.send_header("Cache-Control", "no-store"); self.end_headers()
                for _ in range(120):
                    self.wfile.write(b"data: x\n\n"); self.wfile.flush(); time.sleep(0.5)
                return
            if p == "/ws":
                key = self.headers.get("Sec-WebSocket-Key", "")
                acc = base64.b64encode(hashlib.sha1((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").encode()).digest()).decode()
                self.send_response(101); self.send_header("Upgrade", "websocket"); self.send_header("Connection", "Upgrade"); self.send_header("Sec-WebSocket-Accept", acc); self.end_headers()
                self.close_connection = True
                gone = threading.Event()

                def reader():                                       # answers the browser's close frame, as every real server does
                    try:
                        while True:
                            h = self.rfile.read(2)
                            if len(h) < 2:
                                break
                            ln = h[1] & 127; mask = self.rfile.read(4); body = bytes(x ^ mask[k % 4] for k, x in enumerate(self.rfile.read(ln)))
                            if h[0] & 15 == 8:
                                self.wfile.write(struct.pack("BB", 0x88, len(body)) + body); self.wfile.flush(); break
                    except OSError:
                        pass
                    gone.set()
                threading.Thread(target=reader, daemon=True).start()
                while not gone.wait(1):
                    self.wfile.write(struct.pack("BB", 0x81, 1) + b"x"); self.wfile.flush()
                return
            if p == "/file":                                            # a download: the page that was tapped stays
                time.sleep(0.6); d = b"x" * 2000
                self.send_response(200); self.send_header("Content-Type", "application/octet-stream"); self.send_header("Content-Disposition", "attachment; filename=ib2.bin"); self.send_header("Content-Length", str(len(d))); self.end_headers(); self.wfile.write(d); return
            if p == "/empty":
                time.sleep(0.6); self.send_response(204); self.send_header("Content-Length", "0"); self.end_headers(); return
            if p == "/health":
                return self._send(b"ok", "text/plain")
            return self._send(b"not found", "text/plain", 404)
        except (BrokenPipeError, ConnectionResetError, OSError):
            self.close_connection = True


class S(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True; allow_reuse_address = True; request_queue_size = 128

    def handle_error(self, request, client_address):
        pass


# ------------------------------------------------------------------ the lab-only patch of the runner's checkout
def patch(root):
    ext = os.path.join(root, "geckoapp/src/main/assets/kestrel-shields")
    here = os.path.join(root, "tools/emu")
    for n in ("ib2probe.js", "ib2bg.js"):
        open(os.path.join(ext, n), "w").write(open(os.path.join(here, n)).read())
    mp = os.path.join(ext, "manifest.json"); m = json.load(open(mp))
    m["background"]["scripts"].append("ib2bg.js")
    m["content_scripts"].append({"matches": ["http://*/*", "https://*/*"], "js": ["ib2probe.js"], "run_at": "document_start", "all_frames": False})
    json.dump(m, open(mp, "w"), indent=2)
    g = os.path.join(root, "geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt"); t = open(g).read()
    old = '"env:\\n  MOZ_LOG: \\"$it\\"\\n  MOZ_LOG_FILE: \\"" + File(ctx.filesDir, "gecko-moz.log").path + "\\"\\n"'
    assert t.count(old) == 1, "the MOZ_LOG line moved"
    open(g, "w").write(t.replace(old, '"env:\\n  MOZ_LOG: \\"$it\\"\\n"'))
    b = os.path.join(root, "geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt"); t = open(b).read()
    old = '            "closetabs" -> Io.main.post {'
    assert t.count(old) == 1, "the closetabs line moved"
    new = ('            "go" -> { val u = i.getStringExtra("kestrel_arg") ?: ""; i.removeExtra("kestrel_arg"); Io.main.post { current?.let { navigateTo(it, u) }; Health.log("lab", "go", "done") } }\n'
           '            "trim" -> { val n = (i.getStringExtra("kestrel_arg") ?: "80").toIntOrNull() ?: 80; i.removeExtra("kestrel_arg"); Io.main.post { application.onTrimMemory(n); Health.log("lab", "trim", "$n") } }\n'
'            "helper" -> { val on = i.getStringExtra("kestrel_arg") != "0"; i.removeExtra("kestrel_arg"); applicationContext.getSharedPreferences("lab", 0).edit().putBoolean("helper", on).commit(); Health.log("lab", "helper", "$on") }\n')
    open(b, "w").write(t.replace(old, new + old))
    b = os.path.join(root, "geckoapp/src/main/kotlin/app/kestrel/browser/web/InstantBack.kt"); t = open(b).read()   # the lab can start a run without the helper (= the app before IB2)
    old = "Io.main.postDelayed({ if ("
    assert t.count(old) == 1, "the helper's timer moved"
    open(b, "w").write(t.replace(old, 'Io.main.postDelayed({ if (!app.getSharedPreferences("lab", 0).getBoolean("helper", true)) line = "lab: not started" else if ('))
    kb = os.path.join(root, "geckoapp/src/main/assets/kestrel-back")       # the helper says in the log what it does and why it could not
    for n in os.listdir(kb):
        if n.endswith((".js", ".mjs")):
            t = open(os.path.join(kb, n)).read()
            t = t.replace("catch (e) { /*", 'catch (e) { dump("KBACK %s error " + e + " " + String(e && e.stack).replace(/\\n/g, " < ") + "\\n"); /*' % n)
            t = t.replace("  handleEvent(event) {\n", '  handleEvent(event) {\n    dump("KBACK leave " + this.document?.documentURI?.slice(0, 90) + "\\n");\n').replace("    if (msg.name !== 'KestrelBack:Quiet') return undefined;\n", "    if (msg.name !== 'KestrelBack:Quiet') return undefined;\n    dump(\"KBACK quiet\\n\");\n")
            t = t.replace("  onStartup() {\n", '  onStartup() {\n    dump("KBACK start\\n");\n').replace("    } catch (e) {\n      if (e.name", '      dump("KBACK registered\\n");\n    } catch (e) {\n      dump("KBACK register error " + e + "\\n");\n      if (e.name').replace("      ch.suspend();\n", '      ch.suspend(); const t0 = Date.now(); dump("KBACK hold\\n");\n').replace("clearTimeout(timer); ch.resume();", 'clearTimeout(timer); ch.resume(); dump("KBACK held " + (Date.now() - t0) + " ms\\n");')
            assert "KBACK" in t, n
            open(os.path.join(kb, n), "w").write(t)
    if os.environ.get("IB2_PROBE") == "1":                                 # which ways of listening reach the page process at all
        names = ["KBT1", "KBT2", "KBT3", "KBT4"]
        open(os.path.join(kb, "probe.sys.mjs"), "w").write("".join(
            "export class %sChild extends JSWindowActorChild { handleEvent(e) { dump('KBACK %s event ' + e.type + ' phase ' + e.eventPhase + '\\n'); } receiveMessage(m) { return '%s child answers ' + (this.docShell && this.docShell.currentURI && this.docShell.currentURI.spec); } }\n" % (n, n, n) for n in names))
        t = open(os.path.join(kb, "parent.js")).read()
        t = t.replace("  getAPI() {", """  probe() {
    const uri = 'resource://android/assets/kestrel-back/probe.sys.mjs';
    try { Services.io.getProtocolHandler('resource').QueryInterface(Ci.nsIResProtocolHandler).setSubstitution('kestrel-back', this.extension.rootURI); } catch (e) { dump('KBACK subst ' + e + '\\n'); }
    const reg = (n, u, events) => { try { ChromeUtils.registerWindowActor(n, { safeForUntrustedWebProcess: true, child: { esModuleURI: u, events } }); } catch (e) { dump('KBACK reg ' + n + ' ' + e + '\\n'); } };
    reg('KBT1', uri, { DOMContentLoaded: {}, pagehide: {}, beforeunload: { capture: true } });
    reg('KBT2', uri, { beforeunload: {} });
    reg('KBT3', uri, { beforeunload: { capture: true, mozSystemGroup: true } });
    reg('KBT4', 'resource://kestrel-back/probe.sys.mjs', { DOMContentLoaded: {}, pagehide: {}, beforeunload: { capture: true } });
    const { setTimeout } = ChromeUtils.importESModule('resource://gre/modules/Timer.sys.mjs');
    const child = `(${function () {
      const say = (s) => { dump('KBACK child ' + s + '\\n'); try { sendAsyncMessage('KBACK', String(s)); } catch (e) {} };
      say('process script runs, pid ' + Services.appinfo.processID + ' type ' + Services.appinfo.remoteType);
      for (const u of ['resource://android/assets/kestrel-back/probe.sys.mjs', 'resource://kestrel-back/probe.sys.mjs', 'resource://gre/modules/Timer.sys.mjs', 'resource://gre/actors/GeckoViewContentChild.sys.mjs']) {
        try { say(u + ' -> ' + Object.keys(ChromeUtils.importESModule(u)).join()); } catch (e) { say(u + ' FAILED ' + e + ' ' + String(e && e.stack).replace(/\\n/g, ' < ')); }
      }
      try { say('resolve ' + Services.io.getProtocolHandler('resource').QueryInterface(Ci.nsIResProtocolHandler).resolveURI(Services.io.newURI('resource://android/assets/kestrel-back/probe.sys.mjs'))); } catch (e) { say('resolve ' + e); }
      try { say('pref ' + Services.prefs.getBoolPref('dom.jsipc.check_safeForUntrustedWebProcess', null) + ' dump ' + Services.prefs.getBoolPref('browser.dom.window.dump.enabled', null)); } catch (e) { say(e); }
      Services.obs.addObserver((s) => { try { const h = s.docShell.chromeEventHandler; say('window created ' + s.location.href.slice(0, 60) + ' handler ' + h); if (h && !h.__kb) { h.__kb = 1; for (const sys of [true, false]) h.addEventListener('beforeunload', (e) => say('beforeunload sys ' + sys + ' ' + e.eventPhase), { capture: true, mozSystemGroup: sys }); } } catch (e) { say('watch ' + e); } }, 'content-document-global-created');
    }})()`;
    try { Services.ppmm.addMessageListener('KBACK', (m) => dump('KBACK from child: ' + m.data + '\\n')); Services.ppmm.loadProcessScript('data:,' + encodeURIComponent(child), true); } catch (e) { dump('KBACK ppmm ' + e + '\\n'); }
    const ping = () => { try {
      for (const w of Services.wm.getEnumerator(null)) {
        const bc = w.browser && w.browser.browsingContext; dump('KBACK window ' + w.location.href.slice(0, 60) + ' group ' + (w.browser && w.browser.getAttribute('messagemanagergroup')) + ' page ' + (bc && bc.currentURI && bc.currentURI.spec.slice(0, 60)) + '\\n');
        if (bc) for (const n of ['KBT1', 'KBT4', 'KestrelBack']) { try { bc.currentWindowGlobal.getActor(n).sendQuery('Ping').then((x) => dump('KBACK ' + n + ' ' + x + '\\n'), (e) => dump('KBACK ' + n + ' refused ' + e + ' ' + String(e && e.stack).replace(/\\n/g, ' < ') + '\\n')); } catch (e) { dump('KBACK ' + n + ' none ' + e + '\\n'); } }
      } } catch (e) { dump('KBACK ping ' + e + '\\n'); } };
    dump('KBACK timers set\\n'); setTimeout(ping, 2000); setTimeout(ping, 9000);
  }
  getAPI() {""").replace('dump("KBACK start\\n");', 'dump("KBACK start\\n"); this.probe();')
        open(os.path.join(kb, "parent.js"), "w").write(t)
    print("IB2 lab patch applied")


# ------------------------------------------------------------------ the driver
class Lab:
    def __init__(self, a, pl):
        self.a = a; self.pl = pl; self.rows = []; self.off = None; self.n = 0

        class Args:
            pkg = a.pkg
        self.l = pl.Lab(Args); self.adb = self.l.adb

    def sh(self, c, t=60):
        return self.adb.sh(c, timeout=t)

    def debug(self, what, arg=None):
        return self.sh("am start -n %s/app.kestrel.browser.MainActivity --es kestrel_debug %s%s" % (self.a.pkg, what, " --es kestrel_arg '%s'" % arg if arg else ""), 30)

    def view(self, url):
        return self.sh("am start -a android.intent.action.VIEW -d '%s' -p %s" % (url, self.a.pkg), 60)

    def wait(self, fn, secs, step=0.05):
        end = time.time() + secs
        while time.time() < end:
            v = fn()
            if v:
                return v
            time.sleep(step)
        return None

    def ev(self, mark, k=None, p=None, i=None):
        with LOCK:
            return [(t, m) for t, m in EV[mark:] if (k is None or m.get("k") == k) and (p is None or m.get("p") == p) and (i is None or m.get("id") == i)]

    def back(self):
        t = time.time(); self.sh("input keyevent KEYCODE_BACK"); return t

    def tap(self, x=300, y=480):
        self.sh("input tap %d %d" % (x, y))

    def reasons(self):
        """The engine's own words about the pages it was asked to keep since the last clear."""
        out = self.adb.run("logcat", "-d", "-v", "raw", timeout=60).splitlines()
        keep, last = [], None
        for ln in out:
            if "SHIPBFCache" not in ln and "PageCache" not in ln:
                continue
            m = re.search(r"(SHIPBFCache|PageCache) (.*)$", ln)
            if not m:
                continue
            s = m.group(2).strip()
            if s.startswith("Save of ") or s.startswith("* ") or (s.startswith("+>") and " should be blocked" in s) or "auxiliary" in s or (s.startswith("Setting BFCache flags") and "+()" not in s):
                keep.append(re.sub(r"https?://[^ ]{80,}", lambda x: x.group(0)[:80] + "~", s))
        return keep

    def kback(self, n=8):
        """What the helper extension wrote (the lab's own dump lines), and the engine's complaints about it."""
        return [ln[-230:] for ln in self.adb.run("logcat", "-d", "-v", "raw", timeout=60).splitlines() if re.search(r"KBACK|kestrel-back|KestrelBack|kestrelBack|back@kestrel", ln)][-n:]

    def health(self, pat):
        return [e for e in self.l.health_since_clear() if re.search(pat, e["layer"] + " " + e["ev"])]

    def clear(self):
        self.adb.run("logcat", "-c")

    def case(self, name, url, leave="tap", taps=1, backs=1, private=False, typed=None, before_back=None, settle=1.2, note="", again=False, works=True, double=False):
        """Open page A (url), leave it (a tap, or a typed address), press Back `backs` times. Pages are a -> b (-> c)."""
        self.n += 1
        i = "%d" % self.n
        url = url.replace("ID", i)
        self.debug("closetabs"); time.sleep(0.8); self.clear()
        mark = len(EV)
        if private:
            self.debug("privtab", url)
        else:
            self.view(url)
        busy = re.search(r"keep=(img|script)(&|$)", url)               # these never finish loading: they are left while they load
        first = self.wait(lambda: self.ev(mark, "show", "a", i), 3 if busy else 25) or (self.ev(mark, "dom", "a", i) if busy else None)
        row = {"case": name, "note": note}
        if not first:
            row["error"] = "page A never showed"; self.rows.append(row); self.say(row); return row
        tok = {"a": first[0][1]["tok"]}
        time.sleep(settle)
        order = ["a"]
        for t in range(taps):
            if typed and t == 0:
                self.debug("go", typed.replace("ID", i))
            else:
                self.tap()
            if double:                                              # an impatient second tap while the next page is still on its way
                time.sleep(0.9); self.tap()
            if ("leave=spa" in url or "leave=play" in url) and t == 0:
                self.wait(lambda: self.ev(mark, "spa", "a", i), 6); time.sleep(0.6); self.tap()
            nxt = "bcd"[t]
            s = self.wait(lambda: self.ev(mark, "show", nxt, i), 25)
            if not s:
                row["error"] = "page %s never showed" % nxt; row["reasons"] = self.reasons()[-12:]; self.rows.append(row); self.say(row); return row
            tok[nxt] = s[0][1]["tok"]; order.append(nxt); time.sleep(settle)
        if before_back:
            before_back()
        row["backs"] = []
        for b in range(backs):
            want = order[-2 - b]
            m2 = len(EV); r2 = len(REQ)
            t0 = self.back()
            s = self.wait(lambda: self.ev(m2, "show", want, i), 25)
            if not s:
                row["backs"].append({"to": want, "live": False, "error": "never came"})
                with LOCK:
                    print("      page said: " + " | ".join("%.1f %s" % (t - t0, " ".join("%s=%s" % (k, str(v)[-24:]) for k, v in m.items())) for t, m in EV[mark:] if m.get("t") != "links")[-2500:], flush=True)
                    print("      server saw: " + " | ".join("%.1f %s" % (t - t0, x[:40]) for t, x in REQ[r2:])[:600], flush=True)
                for ln in [x for x in self.adb.run("logcat", "-d", "-v", "time", timeout=60).splitlines() if "SHIPBFCache" in x][-40:]:
                    print("      raw: " + ln[:18] + ln[ln.find("SHIPBFCache") + 11:][:190], flush=True)
                break
            al = self.wait(lambda: self.ev(m2, "alive", want, i), 6)
            with LOCK:
                got = [p for t, p in REQ[r2:] if p.startswith("/%s?" % want)]
            e = s[0][1]
            wk = self.wait(lambda: self.ev(m2, "works", want, i), 7) if e["ps"] == 1 and works else None
            row["backs"].append({"to": want, "live": e["ps"] == 1 and e["tok"] == tok[want], "ms": round((s[0][0] - t0) * 1000), "y": e["y"], "alive": al[0][1].get("d") if al else None, "page_requests": len(got), "works": wk[0][1].get("w") if wk else None})
            if again and b == 0:                                    # the page that came back is left a second time, and Back is pressed again
                m3 = len(EV); self.tap()
                if self.wait(lambda: self.ev(m3, "show", order[-1], i), 25):
                    time.sleep(settle); m4 = len(EV); t0 = self.back(); s = self.wait(lambda: self.ev(m4, "show", want, i), 25)
                    row["backs"].append({"to": want + " again", "live": bool(s) and s[0][1]["ps"] == 1 and s[0][1]["tok"] == tok[want], "ms": round((s[0][0] - t0) * 1000) if s else None, "y": s[0][1]["y"] if s else None})
            time.sleep(0.8)
        row["reasons"] = self.reasons()[-14:]; row["kback"] = self.kback()
        row["app"] = [e["ev"] + " " + e["rest"][:150] for e in self.health(r"^(back press|tabs (back-arm|back-picture|cover-show|cover-hide))")][-6:]
        self.rows.append(row); self.say(row)
        return row

    def away(self):
        """Home for ten seconds and back into the app (does a kept page survive that?)."""
        self.sh("input keyevent KEYCODE_HOME"); time.sleep(10); self.sh("am start -n %s/app.kestrel.browser.MainActivity" % self.a.pkg); time.sleep(3)

    def stay(self, name, url):
        """The tap leads nowhere (a download, an empty answer, another app): does the page that stays go on working?"""
        self.n += 1; i = "%d" % self.n; self.debug("closetabs"); time.sleep(0.8); self.clear(); mark = len(EV)
        self.view(url.replace("ID", i))
        ok = self.wait(lambda: self.ev(mark, "show", "a", i), 25); time.sleep(1.2); self.tap()
        if name.startswith("mail"):                                 # another app, or the question which one, covers the page: it is closed again
            time.sleep(1.5); f = self.sh("dumpsys window | grep mCurrentFocus").strip()[-150:]; x = self.sh("uiautomator dump /sdcard/u.xml >/dev/null; cat /sdcard/u.xml")
            print("      on top: %s | %s" % (f, " / ".join(re.findall(r'text="([^"]+)"', x))[:300]), flush=True)
            if "app.kestrel" not in f or "mailto" in x or "app" in " ".join(re.findall(r'text="([^"]+)"', x)).lower():
                self.sh("input keyevent KEYCODE_BACK")
        s = self.wait(lambda: self.ev(mark, "stay", "a", i), 9) if ok else None
        row = {"case": name, "stay": s[0][1] if s else None, "backs": []}
        self.rows.append(row)
        print("==IB2 STAY %-20s %s" % (name, "works: %s, script ran %s of 35 ticks" % (s[0][1]["w"], s[0][1]["d"]) if s else "NO ANSWER"), flush=True)
        for ln in self.kback(6):
            print("      helper: " + ln, flush=True)
        self.sh("input keyevent KEYCODE_BACK"); time.sleep(0.6)

    def say(self, row):
        b = row.get("backs") or []
        print("==IB2 %-26s %s %s" % (row["case"], " ".join(("LIVE" if x.get("live") else "LOADED-AGAIN") + "(%s %sms y=%s alive=%s req=%s)" % (x.get("to"), x.get("ms"), x.get("y"), x.get("alive"), x.get("page_requests")) + (" [%s]" % x["works"] if x.get("works") not in (None, "n/a") else "") for x in b), row.get("error", "")), flush=True)
        if row.get("error") or not all(x.get("live") for x in b) or self.a.verbose:
            for r in row.get("reasons", []):
                print("      engine: " + r[:220], flush=True)
            for r in row.get("kback", []):
                print("      helper: " + r, flush=True)
            for r in row.get("app", []):
                print("      app: " + r, flush=True)

    # -------------------------------------------------------------- real sites
    def links_of(self, mark, urlpart=None):
        with LOCK:
            c = [(t, m) for t, m in EV[mark:] if m.get("k") == "ib2" and m.get("t") == "links" and m.get("l")]
        return c[-1][1] if c else None

    def site(self, name, url, pats, settle=7.0, private=False):
        """Open, tap a link that matches pats[0], on the next page one that matches pats[1], ... then Back as many times."""
        self.debug("closetabs"); time.sleep(1); self.clear()
        mark = len(EV)
        if private:
            self.debug("privtab", url)
        else:
            self.view(url)
        row = {"case": name, "steps": []}
        chain = []

        def settled(m0, prev):
            s = self.wait(lambda: [m for t, m in EV[m0:] if m.get("k") == "ib2" and m.get("t") == "show" and m.get("tok") != prev], 45, 0.2)
            if not s:
                return None
            time.sleep(settle)
            return s[-1]
        cur = settled(mark, None)
        if not cur:
            row["error"] = "never opened"; self.rows.append(row); self.say(row); return row
        chain.append(cur)
        for pat in pats:
            cand = []
            for down in range(4):                                       # nothing to tap in sight: a screen further down
                lk = self.links_of(mark)
                cand = [l for l in (lk or {}).get("l", []) if re.search(pat, l[0]) and l[3] in ("", "_self") and l[0].split("#")[0] != (lk or {}).get("url", "").split("#")[0]]
                if cand or not lk:
                    break
                with LOCK:
                    SCROLL[:] = [600]
                time.sleep(4.5); mark = max(mark, len(EV) - 3)
            if not cand:
                row["steps"].append("no link like %s on %s (%d links: %s)" % (pat, (lk or {}).get("url", "?")[:80], len((lk or {}).get("l", [])), " ".join(x[0][:60] for x in (lk or {}).get("l", [])[:6]))); break
            l = cand[0]
            m0 = len(EV)
            x = l[1] * lk["dpr"] + self.off[0]; y = l[2] * lk["dpr"] + self.off[1]
            self.tap(int(x), int(y))
            nx = settled(m0, chain[-1]["tok"])
            if not nx:
                row["steps"].append("tapped %s: no new page (handled inside the page)" % l[0][:90]); continue
            row["steps"].append("-> " + nx["url"][:100])
            chain.append(nx); mark = m0
        row["backs"] = []
        with LOCK:
            seen = {m.get("tok") for t, m in EV if m.get("k") == "ib2"}   # (a page may have loaded itself again after it settled: any document that was there before Back counts)
        for k in range(len(chain) - 1):
            want = chain[-2 - k]
            m2 = len(EV); t0 = self.back()
            s = self.wait(lambda: [(t, m) for t, m in EV[m2:] if m.get("k") == "ib2" and m.get("t") == "show"], 30, 0.05)
            if not s:
                row["backs"].append({"to": want["url"][:60], "live": False, "error": "no page show"}); continue
            e = s[0][1]
            row["backs"].append({"to": e["url"][:70], "live": e["ps"] == 1 and e["tok"] in seen, "ms": round((s[0][0] - t0) * 1000), "y": e["y"]})
            time.sleep(3.0)
        row["reasons"] = self.reasons()[-26:]; row["kback"] = self.kback(16)
        self.rows.append(row)
        for s in row["steps"]:
            print("      step: " + s, flush=True)
        self.say(row)
        return row


    # -------------------------------------------------------------- what it costs: the helper on and off, by turns, in one run
    def helper(self, on):
        """A new run of the app with or without the helper (without = the app before IB2); it starts 3 s after the first page."""
        self.debug("helper", "1" if on else "0"); time.sleep(0.8); self.l.kill(); time.sleep(1.5)
        self.n += 1; i = "%d" % self.n; m = len(EV); self.view("http://localhost:%d/a?id=%s" % (PORT, i)); self.wait(lambda: self.ev(m, "show", "a", i), 60); time.sleep(6.5)

    def chain(self, keep, n, settle=0.8):
        """a -> b -> c -> d, every one of [keep]; the ms from each tap (the page's own clock) to the next page's show."""
        self.n += 1; i = "%d" % self.n; out = []
        self.debug("closetabs"); time.sleep(0.6); mark = len(EV)
        self.view("http://localhost:%d/a?id=%s&keep=%s&keep2=%s" % (PORT, i, keep, keep))
        if not self.wait(lambda: self.ev(mark, "show", "a", i), 25):
            return out
        time.sleep(settle)
        for k in range(n):
            m = len(EV); self.tap()
            s = self.wait(lambda: self.ev(m, "show", "bcd"[k], i), 25); c = self.ev(m, "click", None, i)
            if not s or not c:
                break
            out.append(s[0][1]["t"] - c[0][1]["t"]); time.sleep(settle)
        return out

    def pss(self):
        self.l.mem = []
        self.l.snapshot_memory("x", 0)
        return self.l.mem[0]["total_pss_kb"] / 1024.0, self.l.mem[0]["total_pss_anon_kb"] / 1024.0

    def cost(self):
        med = lambda v: sorted(v)[len(v) // 2] if v else None
        res = {}
        for rnd in range(4):                                                  # page to page
            for on in (0, 1) if rnd % 2 == 0 else (1, 0):
                self.helper(on)
                for keep in ("static", "poll", "ws"):
                    for _ in range(3):
                        res.setdefault((keep, on), []).extend(self.chain(keep, 2))
        self.backs(med)
        for (keep, on), v in sorted(res.items()):
            print("==IB2 COST tap to next page's show, %-7s helper %s: median %s ms, n=%d, min %s max %s" % (keep, "ON " if on else "off", med(v), len(v), min(v or [0]), max(v or [0])), flush=True)
        self.helper(1)

    def backs(self, med):
        """Back from a page that keeps its own thread busy (400 ms of every 450), 3 s after the last tap: Back must not wait longer for it with the helper than without."""
        res = {}
        for rnd in range(4):
            for on in (0, 1) if rnd % 2 == 0 else (1, 0):
                self.helper(on)
                for kind in ("busy", "static"):
                    for _ in range(4):
                        self.n += 1; i = "%d" % self.n; self.debug("closetabs"); time.sleep(0.6); m = len(EV)
                        self.view("http://localhost:%d/a?id=%s&keep=static&keep2=%s" % (PORT, i, kind))
                        if not self.wait(lambda: self.ev(m, "show", "a", i), 25):
                            continue
                        time.sleep(0.8); m = len(EV); self.tap()
                        if not self.wait(lambda: self.ev(m, "show", "b", i), 25):
                            continue
                        time.sleep(3.2); m = len(EV); t0 = self.back(); s = self.wait(lambda: self.ev(m, "show", "a", i), 25, 0.01)
                        if s and s[0][1]["ps"] == 1:
                            res.setdefault((kind, on), []).append(round((s[0][0] - t0) * 1000))
        for (kind, on), v in sorted(res.items()):
            print("==IB2 COST Back from a %-6s page to a kept page, helper %s: median %s ms, mean %d, n=%d, min %s max %s" % (kind, "ON " if on else "off", med(v), sum(v) / len(v), len(v), min(v), max(v)), flush=True)

    def mem(self):
        for keep in ("heavy", "heavy&slow=1"):                                # two heavy pages and a plain one behind the fourth (about 40 MB each); with slow=1 the engine refused both before IB2 (they ask for something while the next page is on its way)
            mem = {}
            for rnd in range(3):
                for on in (0, 1) if rnd % 2 == 0 else (1, 0):
                    self.helper(on)
                    self.chain(keep, 3, 2.0); time.sleep(8); mem.setdefault(on, []).append(self.pss())
                    self.debug("trim", "80"); time.sleep(8); mem.setdefault("%d after a trim" % on, []).append(self.pss())
            for k, v in mem.items():
                print("==IB2 COST memory with 2 %s pages behind, helper %s: %s MB (pss, private)" % (keep, k, " ".join("%.0f/%.0f" % x for x in v)), flush=True)
        self.helper(1)

    def grave(self):
        """Why did a process die? The crash buffer, the native crash notes and the newest tombstone (adb is root here)."""
        out = (self.adb.run("logcat", "-d", "-b", "crash", "-v", "time", timeout=60) or "").splitlines()[-70:]
        out += [x for x in (self.adb.run("logcat", "-d", "-b", "main,system,events", "-v", "time", timeout=60) or "").splitlines() if re.search(r"am_crash|am_proc_died|am_kill|am_anr|has died|MOZ_CRASH|Hit MOZ|Fatal signal|GeckoCrash|lowmemorykiller|lmkd|OutOfMemory|FATAL", x)][-30:]
        t = (self.sh("ls -t /data/tombstones | head -1", 20) or "").strip()
        if t:
            out += ["tombstone " + t] + (self.sh("head -c 9000 /data/tombstones/%s" % t, 30) or "").splitlines()[:75]
        for ln in out:
            print("      grave: " + ln[:230], flush=True)

    def crash(self):
        """The very first start after an install, again and again, with and without the helper: does the app's process live? (3 of about 27 emulators lost it about 8 s after its first start.)"""
        st = {0: [0, 0], 1: [0, 0]}; end = time.time() + 16 * 60; d = "/data/data/%s/shared_prefs" % self.a.pkg; n = 0
        while time.time() < end:
            for on in (0, 1) if n % 2 == 0 else (1, 0):
                self.l.kill(); self.sh("pm clear %s" % self.a.pkg, 60)
                self.sh("mkdir -p %s; echo '<map><boolean name=\"helper\" value=\"%s\" /></map>' > %s/lab.xml; chown -R $(stat -c %%u:%%g /data/data/%s) %s; restorecon -R %s" % (d, "true" if on else "false", d, self.a.pkg, d, d), 30)
                self.adb.run("logcat", "-b", "all", "-c"); self.n += 1; self.view("http://localhost:%d/a?id=%d" % (PORT, self.n)); time.sleep(2.5); a = (self.sh("pidof %s" % self.a.pkg, 20) or "").strip(); time.sleep(8.5); b = (self.sh("pidof %s" % self.a.pkg, 20) or "").strip()
                h = [e["rest"] for e in self.l.health_since_clear() if e["layer"] == "back" and e["ev"].startswith("helper")]
                st[on][0] += 1
                if a != b or not b:
                    st[on][1] += 1; print("==IB2 COST first start %d, helper %s: DIED (pid %s, then %s) %s %s" % (n, "ON " if on else "off", a, b, h, [e["rest"][:60] for e in self.l.health_since_clear() if e["layer"] == "start" and e["ev"] == "heap"]), flush=True); self.grave()
                elif bool(h) != bool(on):
                    print("==IB2 first start %d, helper %s: %s ?" % (n, "ON " if on else "off", h), flush=True)
            n += 1
        for on in (0, 1):
            print("==IB2 COST first start after an install, helper %s: the process died %d of %d times" % ("ON " if on else "off", st[on][1], st[on][0]), flush=True)

    def edit(self):
        """The address field: (its text, its middle), or (None, None)."""
        self.sh("uiautomator dump /sdcard/u.xml >/dev/null", 40); x = self.sh("cat /sdcard/u.xml", 20) or ""; best = (None, None)
        for m in re.finditer(r"<node [^>]*>", x):
            n = m.group(0); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
            if 'class="android.widget.EditText"' in n and b:
                v = [int(q) for q in b.groups()]; best = (re.search(r' text="([^"]*)"', n).group(1), ((v[0] + v[2]) // 2, (v[1] + v[3]) // 2))
        return best

    def typed(self):
        """An address typed on a results page a few seconds after the first page of a run (three of seven daily runs of the new version ended up at Google there), and the same address loaded by the app: the helper on and off, by turns."""
        want = "en.wikipedia.org/wiki/Firefox"; st = {}; end = time.time() + 17 * 60; k = 0
        shown = lambda m, host: [e for t, e in EV[m:] if e.get("k") == "ib2" and e.get("t") == "show" and host in str(e.get("url", ""))]
        while time.time() < end:
            for on in (0, 1) if k % 2 == 0 else (1, 0):
                self.debug("helper", "1" if on else "0"); time.sleep(0.8); self.l.kill(); time.sleep(1.5); self.clear(); m = len(EV)
                self.view("https://www.google.com/search?q=weather+in+london+today"); s = self.wait(lambda: shown(m, "google."), 45); d = [1.0, 2.0, 3.0, 4.5][k % 4]; time.sleep(d)
                r0 = st.setdefault(on, {"keys": [0, 0], "app": [0, 0]})
                _, at = self.edit()
                if s and at:
                    m = len(EV); self.tap(*at); time.sleep(1.6); self.sh("input text %s" % want, 30); time.sleep(1.0); txt, _ = self.edit() if k % 3 == 0 else ("(not read)", None)
                    self.sh("input keyevent KEYCODE_ENTER"); ok = self.wait(lambda: shown(m, "wikipedia.org"), 25); r0["keys"][0] += 1
                    if not ok:
                        r0["keys"][1] += 1; now, _ = self.edit()
                        print("==IB2 typed %d, helper %s, %.1f s after the page: the typed address did not load; field before Enter: %s; now: %s; pages since: %s" % (k, "ON " if on else "off", d, txt, now, [str(e.get("url"))[:120] for t, e in EV[m:] if e.get("t") == "show"]), flush=True)
                        for e in self.l.health_since_clear()[-14:]:
                            print("      %.1f %s %s %s" % (e["t"], e["layer"], e["ev"], e["rest"][:150]), flush=True)
                for _ in range(2):
                    m = len(EV); self.debug("go", "https://www.google.com/search?q=weather+in+paris+today"); a = self.wait(lambda: shown(m, "google."), 25); time.sleep(1.2)
                    m = len(EV); self.debug("go", "https://" + want); b = self.wait(lambda: shown(m, "wikipedia.org"), 25); r0["app"][0] += 1
                    if not a or not b:
                        r0["app"][1] += 1; print("==IB2 typed %d, helper %s: loaded by the app: google %s, article %s; pages since: %s" % (k, "ON " if on else "off", bool(a), bool(b), [str(e.get("url"))[:120] for t, e in EV[m:] if e.get("t") == "show"]), flush=True)
                        for ln in self.kback(6):
                            print("      helper: " + ln, flush=True)
            k += 1
        for on, v in sorted(st.items()):
            print("==IB2 COST typed address, helper %s: with keys %d of %d failed, by the app %d of %d failed" % ("ON " if on else "off", v["keys"][1], v["keys"][0], v["app"][1], v["app"][0]), flush=True)
        self.helper(1)

    def leave(self):
        """The app is left with Home and the screen goes off, with pages kept behind (two daily runs lost the emulated phone's own system in that step): the helper on and off, by turns. Does the phone's system or the app die, how long until the app is back?"""
        st = {}; pid = lambda n: (self.sh("pidof %s" % n, 20) or "").strip()
        sites = ["https://en.wikipedia.org/wiki/Web_browser", "https://news.ycombinator.com/", "https://stackoverflow.com/questions", "https://www.theguardian.com/international"]
        for rnd in range(6):
            for on in (0, 1) if rnd % 2 == 0 else (1, 0):
                self.helper(on)
                for keep in ("poll", "ws", "xhr-retry"):
                    self.debug("normtab", "http://localhost:%d/a?id=%d&keep=%s&keep2=%s" % (PORT, 9000 + self.n, keep, keep)); time.sleep(3); self.tap(); time.sleep(1.5); self.tap(); time.sleep(1.5)
                for u in sites:
                    self.debug("go", u); time.sleep(7)
                sys0, app0, t0 = pid("system_server"), pid(self.a.pkg), time.time()
                self.sh("input keyevent KEYCODE_HOME"); time.sleep(20); m = time.time(); self.sh("am start -n %s/app.kestrel.browser.MainActivity" % self.a.pkg); back = round(time.time() - m, 1); time.sleep(4)
                self.sh("input keyevent 26"); time.sleep(15); self.sh("input keyevent KEYCODE_WAKEUP"); self.sh("wm dismiss-keyguard"); time.sleep(4)
                sys1, app1 = pid("system_server"), pid(self.a.pkg)
                late = sum(int(re.sub(r"\D", "", e["rest"].split("ms")[0]) or 0) for e in self.l.health_since_clear() if e["layer"] == "ui" and e["ev"] in ("late-beat", "STALL"))
                st.setdefault(on, []).append((sys0 != sys1, app0 != app1))
                print("==IB2 COST leave, helper %s: phone's system %s, app %s, start answered in %.1f s, step %.0f s, late %d ms" % ("ON " if on else "off", "DIED" if sys0 != sys1 else "lives", "DIED" if app0 != app1 else "lives", back, time.time() - t0, late), flush=True)
                if sys0 != sys1:
                    time.sleep(90)
                self.debug("closetabs"); time.sleep(1); self.clear()
        for k, v in sorted(st.items()):
            print("==IB2 COST leave, helper %s: phone's system died %d of %d, app died %d of %d" % ("ON " if k else "off", sum(a for a, _ in v), len(v), sum(b for _, b in v), len(v)), flush=True)
        self.helper(1)

    def first(self, url="https://en.wikipedia.org/wiki/Web_browser"):
        """The first run after an install, when the helper is unpacked for the first time (3 s after the first page): does the screen thread stop while the person reads? A real article, scrolled from 2 to 9 s after its load."""
        st = {}
        for rnd in range(8):
            for on in (0, 1) if rnd % 2 == 0 else (1, 0):
                self.l.kill(); self.sh("pm clear %s" % self.a.pkg, 60); time.sleep(1); self.sh("am start -n %s/app.kestrel.browser.MainActivity" % self.a.pkg); time.sleep(7); self.debug("helper", "1" if on else "0"); time.sleep(1.5); self.l.kill(); time.sleep(1.5); self.clear()
                m = len(EV); self.view(url); s = self.wait(lambda: [e for t, e in EV[m:] if e.get("k") == "ib2" and e.get("t") == "show"], 60)
                if not s:
                    print("==IB2 COST first run, helper %d: the page never came" % on, flush=True); continue
                h = self.l.health_since_clear(); t1 = max([e["t"] for e in h] or [0]); time.sleep(1.5)
                for _ in range(9):
                    self.sh("input swipe 300 700 300 300 250"); time.sleep(0.45)
                time.sleep(4); h = [e for e in self.l.health_since_clear() if e["t"] >= t1]
                late = [(round(e["t"] - t1, 1), int(re.sub(r"\D", "", e["rest"].split("ms")[0]) or 0)) for e in h if e["layer"] == "ui" and e["ev"] in ("late-beat", "STALL")]
                hs = [(round(e["t"] - t1, 1), e["ev"], e["rest"]) for e in h if e["layer"] == "back" and e["ev"].startswith("helper")]
                st.setdefault(on, []).append(sum(x for _, x in late))
                print("==IB2 COST first run, helper %s: late beats of the screen thread (s after the page, ms) %s; %s" % ("ON " if on else "off", late, hs), flush=True)
                for e in h:
                    if e["layer"] == "ui" and (e["ev"] == "slow-at" or e["ev"].strip() == "at" or e["ev"] == ""):
                        print("      %.1f %s %s" % (e["t"] - t1, e["ev"], e["rest"][:420]), flush=True)
        for k, v in sorted(st.items()):
            print("==IB2 COST first run, helper %s: late ms per run, sum %d, median %d, %s" % ("ON " if k else "off", sum(v), sorted(v)[len(v) // 2], v), flush=True)
        self.helper(1)

    def cold(self):
        med = lambda v: sorted(v)[len(v) // 2] if v else None
        st = {}
        for rnd in range(12):                                                 # cold starts on a page
            for on in (0, 1) if rnd % 2 == 0 else (1, 0):
                self.helper(on); self.l.kill(); time.sleep(2); self.n += 1; i = "%d" % self.n; m = len(EV); t0 = time.time()
                self.view("http://localhost:%d/a?id=%s" % (PORT, i)); s = self.wait(lambda: self.ev(m, "show", "a", i), 60)
                if s:
                    st.setdefault(on, []).append(round((s[0][0] - t0) * 1000))
                time.sleep(1)
        for k, v in sorted(st.items()):
            print("==IB2 COST cold start to the first page's show, helper %s: median %s ms, mean %d, %s" % ("ON " if k else "off", med(v), sum(v) / len(v), v), flush=True)
        for e in self.health(r"^back helper")[-3:]:
            print("==IB2 COST " + e["ev"] + " " + e["rest"][:120], flush=True)
        self.helper(1)


MATRIX = [  # (name, query of page A, keyword arguments of case())
    ("static", "keep=static", {}), ("img", "keep=img", {}), ("xhr", "keep=xhr", {}), ("xhr-retry", "keep=xhr-retry", {}), ("fetch-retry", "keep=fetch-retry", {}), ("fetch-retry-1s", "keep=fetch-retry-1s", {}),
    ("poll", "keep=poll", {}), ("poll-slow", "keep=poll-slow", {}), ("pixel", "keep=pixel", {}), ("ws", "keep=ws", {}), ("sse", "keep=sse", {}), ("script", "keep=script", {}), ("iframe", "keep=iframe", {}), ("iframe-poll", "keep=iframe-poll", {}),
    ("worker", "keep=worker", {}), ("sharedworker", "keep=sharedworker", {}), ("click-pixel", "keep=click-pixel", {}), ("click-fetch", "keep=click-fetch", {}), ("abort-log", "keep=abort-log", {}),
    ("unload", "keep=unload", {}), ("beforeunload", "keep=beforeunload", {}), ("lock", "keep=lock", {}), ("mse", "keep=mse", {}), ("bcast", "keep=bcast", {}), ("idb", "keep=idb", {}),
    ("js static", "keep=static&leave=js", {}), ("js xhr", "keep=xhr&leave=js", {}), ("js ws", "keep=ws&leave=js", {}), ("js poll", "keep=poll&leave=js", {}), ("btn ws", "keep=ws&leave=btn", {}), ("btn poll", "keep=poll&leave=btn", {}), ("js-late xhr", "keep=xhr&leave=js-late", {}), ("form xhr", "keep=xhr&leave=form", {}),
    ("spa then plain xhr", "keep=xhr&leave=spa", {}), ("spa then plain poll", "keep=poll&leave=spa", {}),
    ("typed static", "keep=static", {"typed": "http://localhost:%d/b?id=ID" % PORT}), ("typed xhr", "keep=xhr", {"typed": "http://localhost:%d/b?id=ID" % PORT}), ("typed ws", "keep=ws", {"typed": "http://localhost:%d/b?id=ID" % PORT}),
    ("typed poll", "keep=poll", {"typed": "http://localhost:%d/b?id=ID" % PORT}),
    ("slow static", "keep=static&slow=1.5", {}), ("slow poll", "keep=poll&slow=1.5", {}), ("slow poll-slow", "keep=poll-slow&slow=3", {}), ("slow xhr-retry", "keep=fetch-retry-1s&slow=2.5", {}), ("slow ws", "keep=ws&slow=2", {}),
    ("cross xhr", "keep=xhr&cross=1", {}), ("utm xhr", "keep=xhr&utm=1", {}),
    ("no-store", "keep=static&cc=no-store", {}), ("private static", "keep=static", {"private": True}), ("private xhr", "keep=xhr", {"private": True}), ("private no-store", "keep=static&cc=no-store", {"private": True}),
    ("slowpic", "keep=slowpic", {"settle": 0.8}), ("mp4", "keep=mp4", {}), ("mp4 playing", "keep=mp4&leave=play", {"settle": 2.0}), ("slowpic typed", "keep=slowpic", {"typed": "http://localhost:%d/b?id=ID" % PORT, "settle": 0.8}),
    ("mp4 typed", "keep=mp4", {"typed": "http://localhost:%d/b?id=ID" % PORT, "settle": 2.0}), ("slow abort-log", "keep=abort-log&slow=1.5", {}), ("sse typed", "keep=sse", {"typed": "http://localhost:%d/b?id=ID" % PORT}), ("sse js", "keep=sse&leave=js", {}),
    ("double tap static", "keep=static&slow=2.5", {"double": True}), ("double tap poll", "keep=poll&slow=2.5", {"double": True}),
    ("again static", "keep=static", {"again": True}), ("again xhr", "keep=xhr&keep2=xhr", {"again": True}), ("again fetch-retry-1s", "keep=fetch-retry-1s", {"again": True}), ("again ws", "keep=ws", {"again": True}), ("again js", "keep=ws&leave=js", {"again": True}),
    ("two backs static", "keep=static", {"taps": 2, "backs": 2}), ("two backs xhr", "keep=xhr&keep2=xhr", {"taps": 2, "backs": 2}), ("two backs poll", "keep=poll&keep2=poll", {"taps": 2, "backs": 2}), ("two backs ws", "keep=ws&keep2=ws", {"taps": 2, "backs": 2}),
    ("two backs js", "keep=xhr&leave=js&keep2=xhr&leave2=js", {"taps": 2, "backs": 2}),
]

SITES = [
    ("github repo", "https://github.com/tjshea90/Browser", [r"github\.com/tjshea90/Browser/(releases|tree|blob|actions|issues)", r"github\.com/.+"]),
    ("github releases", "https://github.com/mozilla/geckodriver/releases", [r"github\.com/mozilla/geckodriver/(releases/tag|commit|tree|issues|compare)", r"github\.com/.+"]),
    ("google search", "https://www.google.com/search?q=best+vps+hosting+comparison", [r"^https?://(?!www\.google\.com/(?!goto|url)|google\.|accounts\.|support\.|maps\.|policies\.)", r"^https?://"]),
    ("bing search", "https://www.bing.com/search?q=best+vps+hosting+comparison", [r"^https?://(?!www\.bing|go\.micro|login\.)|bing\.com/ck/", r"^https?://"]),
    ("duckduckgo", "https://duckduckgo.com/?q=best+vps+hosting+comparison", [r"^https?://(?!duckduckgo)", r"^https?://"]),
    ("wikipedia", "https://en.wikipedia.org/wiki/Web_browser", [r"wikipedia\.org/wiki/[A-Z][^:]+$", r"wikipedia\.org/wiki/[A-Z][^:]+$"]),
    ("reddit", "https://www.reddit.com/r/android/", [r"reddit\.com/r/.+/comments/", r"reddit\.com/"]),
    ("vpsbenchmarks", "https://www.vpsbenchmarks.com/", [r"vpsbenchmarks\.com/.+", r"^https?://"]),
    ("cnn", "https://www.cnn.com/", [r"cnn\.com/20\d\d/", r"cnn\.com/"]),
    ("espn", "https://www.espn.com/nfl/", [r"espn\.com/.+/(story|_/id)", r"espn\.com/"]),
    ("xda", "https://xdaforums.com/", [r"xdaforums\.com/(f|t|c)/", r"xdaforums\.com/"]),
    ("huggingface", "https://huggingface.co/models", [r"huggingface\.co/[^/]+/[^/]+$", r"huggingface\.co/"]),
    ("amazon", "https://www.amazon.com/s?k=usb+cable", [r"amazon\.com/.+/dp/", r"amazon\.com/"]),
    ("hacker news", "https://news.ycombinator.com/", [r"^https?://(?!news\.ycomb)", r"^https?://"]),
    ("stackoverflow", "https://stackoverflow.com/questions", [r"stackoverflow\.com/questions/\d+", r"stackoverflow\.com/"]),
]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="ib2-out"); ap.add_argument("--repo-root", default="."); ap.add_argument("--pkg", default="app.kestrel.browser.gecko.debug")
    ap.add_argument("--parts", default="matrix,sites"); ap.add_argument("--only", default=""); ap.add_argument("--clip", default=""); ap.add_argument("--delay", type=int, default=0); ap.add_argument("--patch", action="store_true"); ap.add_argument("--verbose", action="store_true"); ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    root = os.path.abspath(a.repo_root)
    if a.patch:
        patch(root); return 0
    if a.selftest:
        assert b"/b?id=7" in page("a", {"id": "7"}) and all(k.split("keep=")[1].split("&")[0] in KEEP for _, k, _ in MATRIX)
        assert all(k.split("leave=")[1].split("&")[0] in LEAVE for _, k, _ in MATRIX if "leave=" in k)
        print("ib2lab selftest ok"); return 0
    os.makedirs(a.out, exist_ok=True)
    if a.clip and os.path.exists(a.clip):
        CLIP.append(a.clip)
    srv = S(("0.0.0.0", PORT), H); threading.Thread(target=srv.serve_forever, daemon=True).start()
    spec = importlib.util.spec_from_file_location("packlab", os.path.join(root, "tools", "emu", "packlab.py")); pl = importlib.util.module_from_spec(spec); spec.loader.exec_module(pl)
    lab = Lab(a, pl)
    lab.adb.run("root", timeout=60); time.sleep(3); lab.adb.run("wait-for-device", timeout=120)
    lab.adb.run("reverse", "tcp:%d" % PORT, "tcp:%d" % PORT); lab.adb.run("logcat", "-G", "16M")
    for s in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        lab.sh("settings put global %s 0" % s)
    lab.sh("svc power stayon true"); lab.sh("input keyevent KEYCODE_WAKEUP"); lab.sh("wm dismiss-keyguard")
    lab.sh("setprop debug.kestrel.moz_log 'SHIPBFCache:4,PageCache:5'")
    lab.l.kill(); time.sleep(1); lab.clear()
    m = len(EV); lab.view("http://localhost:%d/a?id=cal" % PORT)
    if not lab.wait(lambda: lab.ev(m, "show", "a", "cal"), 90):
        print("==IB2 the app never opened the first page"); print(lab.adb.run("logcat", "-d", "-t", "200")[-6000:]); return 1
    lim = [int(x) for e in lab.l.health_since_clear() if e["layer"] == "start" and e["ev"] == "heap" for x in re.findall(r"limit (\d+) MB", e["rest"])]
    print("==IB2 java heap limit of the app: %s MB" % lim, flush=True)
    if lim and min(lim) < 64:                                       # some boots of the emulated phone give every app 16 MB (soak.py start_app): the app then dies of OutOfMemoryError again and again, whatever it does
        print("==IB2 this boot is useless (a lottery of the lab's emulator, not the app): nothing was measured"); return 1
    time.sleep(12)
    c = None
    for n in range(4):
        m = len(EV); lab.tap(300, 480)
        c = lab.wait(lambda: lab.ev(m, "click", "a", "cal"), 8)
        if c:
            break
        print("==IB2 no click arrived (try %d); events: %s" % (n + 1, json.dumps([x[1] for x in EV[-6:]])[:900]), flush=True)
        lab.sh("uiautomator dump /sdcard/ui.xml", 40)
        ui = lab.sh("cat /sdcard/ui.xml", 20) or ""
        print("      screen: " + " | ".join(x for x in re.findall(r'(?:text|content-desc)="([^"]+)"', ui))[:900])
        print("      focus: " + (lab.sh("dumpsys window | grep -m3 -E 'mCurrentFocus|mFocusedApp'", 20) or "").strip()[:300])
        print("      health: " + " || ".join(e["layer"] + " " + e["ev"] + " " + e["rest"][:80] for e in lab.l.health_since_clear()[-25:])[:2500], flush=True)
        lab.grave()
        for ln in [x for x in (lab.adb.run("logcat", "-d", "-v", "time", "-s", "ActivityTaskManager:V", "ActivityManager:V", "WindowManager:I", timeout=60) or "").splitlines()][-40:]:
            print("      who: " + ln[:230], flush=True)
        if "app.kestrel" not in (lab.sh("dumpsys window | grep -m1 mCurrentFocus", 20) or ""):       # the launcher came on top (seen on 2 of about 20 first boots): open the page again
            lab.view("http://localhost:%d/a?id=cal" % PORT); time.sleep(6)
        time.sleep(3)
    if not c:
        return 1
    c = c[0][1]; lab.off = (300 - c["cx"] * c["dpr"], 480 - c["cy"] * c["dpr"])
    print("==IB2 calibration: dpr %s, page starts at %.0f,%.0f" % (c["dpr"], lab.off[0], lab.off[1]), flush=True)
    if "probe" in a.parts:
        time.sleep(12); lab.view("http://localhost:%d/a?id=pr" % PORT); time.sleep(8); lab.tap(300, 480); time.sleep(4)
        for ln in lab.kback(200):
            print("   KB " + ln.strip(), flush=True)
    print("==IB2 helper: " + " | ".join(e["ev"] + " " + e["rest"][:160] for e in lab.health(r"back helper")) + " || " + " | ".join(lab.kback(40)), flush=True)
    time.sleep(2)
    only = [x for x in a.only.split(",") if x]
    t0 = time.time()
    if "matrix" in a.parts:
        for name, q, kw in MATRIX:
            times = max([int((o.split("*") + ["1"])[1]) for o in only if o.split("*")[0] in name] or [0]) if only else 1      # "script*8" = that case eight times
            for _ in range(times):
                lab.case(name, "http://localhost:%d/a?id=ID&%s" % (PORT, q), **kw)
    if a.delay:                                                     # the owner's hotspot answers in 0.3 to 1.5 s: more time between the tap and the next page's first byte
        print("==IB2 network delay %d ms: %s" % (a.delay, lab.adb.run("emu", "network", "delay", str(a.delay)).strip()), flush=True)
    if "stay" in a.parts:
        for nx in ("dl", "204", "mail"):
            for keep in ("ws", "poll", "fetch-retry-1s", "sse"):
                lab.stay("%s %s" % (nx, keep), "http://localhost:%d/a?id=ID&keep=%s&next=%s" % (PORT, keep, nx))
        for lv in ("app", "applink", "appclick", "apptimer"):                          # nothing of the page may be cancelled: the same socket, the same polls, the picture that was on its way
            for keep in ("ws1", "latepic", "sse"):
                lab.stay("%s %s" % (lv, keep), "http://localhost:%d/a?id=ID&keep=%s&next=204&leave=%s" % (PORT, keep, lv))
        lab.case("background", "http://localhost:%d/a?id=ID&keep=poll" % PORT, before_back=lab.away)
    for part, what in (("cost", lab.cost), ("mem", lab.mem), ("cold", lab.cold), ("first", lab.first), ("leave", lab.leave), ("crash", lab.crash), ("typed", lab.typed)):
        if part in a.parts:
            what()
    if "sites" in a.parts:
        for name, url, pats in SITES:
            if only and not any(o in name for o in only):
                continue
            lab.site(name, url, pats)
    json.dump(lab.rows, open(os.path.join(a.out, "ib2-results.json"), "w"), indent=1)
    rows = [r for r in lab.rows if "stay" not in r]
    good = [r for r in rows if r.get("backs") and all(x.get("live") for x in r["backs"])]
    print("==IB2 SUMMARY %d of %d cases live, %d s" % (len(good), len(rows), time.time() - t0))
    print("==IB2 not live: " + ", ".join(r["case"] + (" [%s]" % r["error"] if r.get("error") else "") for r in rows if r not in good))
    return 0


if __name__ == "__main__":
    sys.exit(main())
