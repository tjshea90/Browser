#!/usr/bin/env python3
"""SPD2: what two speed ideas are really worth on the real engine (owner message 2026-12-22 08:34Z: "Research and verify your claims, and if they are worth building ...").

  python3 -I tools/emu/spd2lab.py --out DIR --repo-root . --pkg app.kestrel.browser.gecko.debug --rounds 5

Idea 1: the engine's memory cache for scripts (dom.script_loader.experimental.navigation_cache) answers a repeat page load without asking the network layer. Idea 2: script requests skip the ad blocker's blocking
listener. A site with Shields OFF has NO sub-resource listener at all since alpha161 (CPF1 F1), so "Shields down" is the upper limit of what idea 2 could ever give.
One page, 300 small JavaScript modules in three levels (about 2.6 MB, the shape of claude.ai / github.com), served over https (the cache takes https only) with a one-year cache lifetime. After its last module ran and
two frames were drawn, the page reports and opens itself again: --loads times per start, the last three with location.reload(). Arms (one restart of the app each, order rotated):
  (the cache is switched with Kestrel's own switch "Keep scripts in memory"; --raw-pref sets only the engine's preference, which is how the hole in the blocking was found)
  up / up2 = Shields up, cache off, the same twice (their gap is the noise)     down = Shields down, cache off     upC / downC = the same two with the cache on
Measured per warm load: time to the last module and to the first paint, processor time of the browser process and of the page process, memory after the last load.
Then two correctness checks with the cache off and on: does a script the lists block still run from memory after Shields go up, and does <link rel=preload as=script> report an error on a repeat load.
x86 emulator with two cores: only the differences inside one run mean something. Standard library + the openssl command (a throw-away certificate for app.spd2.test, trusted only by this emulator).
"""
import argparse
import http.server
import importlib.util
import json
import os
import re
import socketserver
import ssl
import statistics
import subprocess
import sys
import threading
import time
import urllib.parse

HOST = "app.spd2.test"
AD = "ib.adnxs.com"            # a host the bundled lists block; it never leaves the emulator (network.dns.localDomains makes both names the loopback address)
TOP, MID, LEAF = 6, 8, 5       # 1 entry + 6 + 48 + 240 = 295 modules


def load_packlab(root):
    spec = importlib.util.spec_from_file_location("packlab", os.path.join(root, "tools", "emu", "packlab.py"))
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


def body(n, size):
    """Ordinary looking module code: many functions that are parsed but not run, a few that are."""
    out = []
    total = 0
    k = 0
    while total < size:
        s = ("function f%d_%d(a,b){var o={id:a,name:'item-'+b,list:[]};for(var i=0;i<b%%7;i++){o.list.push({k:i,v:(a*31+i)%%97,label:'row '+i+' of '+a});}"
             "if(o.list.length>3){o.list.sort(function(x,y){return x.v-y.v;});}return o;}\n" % (n, k))
        out.append(s)
        total += len(s)
        k += 1
    out.append("var r%d=0;for(var q=0;q<6;q++){r%d+=f%d_0(q,q+3).list.length;}\n" % (n, n, n))
    return "".join(out)


def module(path):
    m = re.match(r"^/m/([etml])(\d*)\.js$", path)
    if not m:
        return None
    kind, num = m.group(1), int(m.group(2) or 0)
    if kind == "e":
        return "".join("import {v as a%d} from './t%d.js';\n" % (i, i) for i in range(TOP)) + body(9000, 6000) + "var s=0;" + "".join("s+=a%d;" % i for i in range(TOP)) + "\nwindow.__done(s);\n"
    if kind == "t":
        ids = range(num * MID, num * MID + MID)
        return "".join("import {v as a%d} from './m%d.js';\n" % (i, i) for i in ids) + body(8000 + num, 12000) + "export var v=" + "+".join("a%d" % i for i in ids) + ";\n"
    if kind == "m":
        ids = range(num * LEAF, num * LEAF + LEAF)
        return "".join("import {v as a%d} from './l%d.js';\n" % (i, i) for i in ids) + body(7000 + num, 10000) + "export var v=" + "+".join("a%d" % i for i in ids) + ";\n"
    return body(num, 8000) + "export var v=r%d;\n" % num


PAGE = """<!doctype html><html><head><meta charset=utf-8><meta name=viewport content="width=device-width"><title>spd2</title>
%s
<script>
var Q=new URLSearchParams(location.search), I=+Q.get('i'), N=+Q.get('n'); performance.setResourceTimingBufferSize(2000);
window.__done=function(s){
  var t=performance.now();
  var box=document.getElementById('box'), h='';
  for(var i=0;i<240;i++){h+='<div class=r><b>Row '+i+'</b> <span>'+(s+i)+' words of text for this row</span></div>';}
  box.innerHTML=h;
  requestAnimationFrame(function(){requestAnimationFrame(function(){
    var d=performance.now();
    setTimeout(function(){
      var e=performance.getEntriesByType('resource').filter(function(x){return x.name.indexOf('/m/')>0;}), sum=0, slow=0, zero=0;
      e.forEach(function(x){sum+=x.duration; if(x.duration>slow)slow=x.duration; if(x.duration<1)zero++;});
      var f=performance.getEntriesByName('first-contentful-paint')[0], nav=performance.getEntriesByType('navigation')[0]||{};
      var u='/report?a='+Q.get('a')+'&r='+Q.get('r')+'&i='+I+'&nt='+nav.type+'&mod='+Math.round(t)+'&drawn='+Math.round(d)+'&fcp='+Math.round(f?f.startTime:-1)+'&load='+Math.round(nav.loadEventEnd||-1)+'&rn='+e.length+'&sum='+Math.round(sum)+'&slow='+Math.round(slow)+'&zero='+zero;
      fetch(u).then(function(){
        setTimeout(function(){
          if(I+1>=N)return;
          if(I+1>=N-3){ Q.set('i',I+1); history.replaceState(null,'','/p?'+Q.toString()); location.reload(); }
          else { Q.set('i',I+1); location.href='/p?'+Q.toString(); }
        },700);
      });
    },400);
  });});
};
</script>
<script type=module src=/m/e.js></script>
<style>body{font:15px sans-serif;margin:8px}.r{padding:6px;border-bottom:1px solid #ccc}</style></head>
<body><h1>Three hundred small modules</h1><p>The page draws its rows when the last one has run.</p><div id=box></div></body></html>"""

# the two correctness checks: a script from a host the lists block, and a preloaded classic script; one report per load
CHECK = """<!doctype html><html><head><meta charset=utf-8><title>spd2 check</title>
<script>var Q=new URLSearchParams(location.search);window.__pre='none';</script>
<link rel=preload as=script href=/c/pre.js onload="window.__pre='load'" onerror="window.__pre='error'">
</head><body><p>check</p>
<script src="https://%s:%d/c/ad.js" onerror="window.__adErr=1"></script>
<script>setTimeout(function(){var s=document.createElement('script');s.src='/c/pre.js';s.onload=s.onerror=function(){
setTimeout(function(){fetch('/report?check='+Q.get('c')+'&i='+Q.get('i')+'&ad='+(window.__ad?'ran':(window.__adErr?'blocked':'nothing'))+'&pre='+window.__pre);},600);};document.head.appendChild(s);},900);</script>
</body></html>"""


def make_page():
    pre = ["e.js"] + ["t%d.js" % i for i in range(TOP)] + ["m%d.js" % i for i in range(TOP * MID)]
    return PAGE % "\n".join("<link rel=modulepreload href=/m/%s>" % p for p in pre)


def serve(port, cert, key, hits):
    reports = []
    page = make_page().encode()
    mods = {}

    class H(http.server.BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"

        def log_message(self, *a):
            pass

        def _send(self, data, ctype, code=200, cache="no-cache"):
            self.send_response(code)
            self.send_header("Content-Type", ctype)
            self.send_header("Content-Length", str(len(data)))
            self.send_header("Cache-Control", cache)
            self.end_headers()
            self.wfile.write(data)

        def do_GET(self):
            p = self.path.split("?")[0]
            hits[p] = hits.get(p, 0) + 1
            try:
                if p == "/p":
                    return self._send(page, "text/html; charset=utf-8")
                if p == "/c":
                    return self._send((CHECK % (AD, port)).encode(), "text/html; charset=utf-8")
                if p == "/c/ad.js":
                    return self._send(b"window.__ad=1;", "text/javascript", cache="public, max-age=31536000, immutable")
                if p == "/c/pre.js":
                    return self._send(b"window.__preRan=(window.__preRan||0)+1;", "text/javascript", cache="public, max-age=31536000, immutable")
                if p == "/report":
                    reports.append((time.time(), dict(urllib.parse.parse_qsl(self.path.split("?", 1)[1]))))
                    return self._send(b"ok", "text/plain", cache="no-store")
                if p not in mods:
                    s = module(p)
                    mods[p] = s.encode() if s else None
                if mods[p] is not None:
                    return self._send(mods[p], "text/javascript", cache="public, max-age=31536000, immutable")
                return self._send(b"not found", "text/plain", 404)
            except (BrokenPipeError, ConnectionResetError, ssl.SSLError):
                pass

    class S(socketserver.ThreadingMixIn, http.server.HTTPServer):
        daemon_threads = True
        allow_reuse_address = True
        request_queue_size = 128

        def get_request(self):
            s, a = self.socket.accept()
            s.settimeout(60)
            return ctx.wrap_socket(s, server_side=True, do_handshake_on_connect=False), a

        def handle_error(self, request, client_address):
            pass

    ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    ctx.load_cert_chain(cert, key)
    srv = S(("0.0.0.0", port), H)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    return srv, reports


def make_cert(d):
    """A throw-away authority and a certificate for the two lab names. Returns (server cert, server key, authority cert, android's file name for it)."""
    def ssl_cmd(*a):
        subprocess.run(["openssl", *a], check=True, capture_output=True)
    j = lambda n: os.path.join(d, n)
    os.makedirs(d, exist_ok=True)
    with open(j("ext.cnf"), "w") as f:
        f.write("subjectAltName=DNS:%s,DNS:%s\nbasicConstraints=CA:FALSE\nextendedKeyUsage=serverAuth\n" % (HOST, AD))
    ssl_cmd("req", "-x509", "-newkey", "rsa:2048", "-nodes", "-keyout", j("ca.key"), "-out", j("ca.pem"), "-days", "30", "-subj", "/CN=Kestrel lab throw-away CA", "-addext", "basicConstraints=critical,CA:TRUE", "-addext", "keyUsage=critical,keyCertSign,cRLSign")
    ssl_cmd("req", "-newkey", "rsa:2048", "-nodes", "-keyout", j("srv.key"), "-out", j("srv.csr"), "-subj", "/CN=" + HOST)
    ssl_cmd("x509", "-req", "-in", j("srv.csr"), "-CA", j("ca.pem"), "-CAkey", j("ca.key"), "-CAcreateserial", "-out", j("srv.pem"), "-days", "30", "-extfile", j("ext.cnf"))
    h = subprocess.run(["openssl", "x509", "-in", j("ca.pem"), "-noout", "-subject_hash_old"], check=True, capture_output=True).stdout.decode().strip()
    return j("srv.pem"), j("srv.key"), j("ca.pem"), h + ".0"


def parse_stat_ticks(text):
    """utime + stime (clock ticks) of one /proc/<pid>/stat line; the name in brackets may hold spaces."""
    i = text.rfind(")")
    f = text[i + 1:].split()
    return int(f[11]) + int(f[12]) if len(f) > 12 else None


def mad(v):
    m = statistics.median(v)
    return statistics.median([abs(x - m) for x in v])


ARMS = [("up", "on", False), ("up2", "on", False), ("down", "off", False), ("upC", "on", True), ("downC", "off", True)]
CACHE = "dom.script_loader.experimental.navigation_cache=true"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="spd2-out")
    ap.add_argument("--repo-root", default=".")
    ap.add_argument("--pkg", default="app.kestrel.browser.gecko.debug")
    ap.add_argument("--rounds", type=int, default=5)
    ap.add_argument("--loads", type=int, default=9)
    ap.add_argument("--port", type=int, default=8443)
    ap.add_argument("--raw-pref", action="store_true", help="set only the engine preference instead of Kestrel's own switch")
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument("--serve", action="store_true", help="only the https server (to look at the page with another browser)")
    a = ap.parse_args()
    if a.selftest:
        assert parse_stat_ticks("12 (a b) c) S 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15") == 23
        assert module("/m/e.js").count("import ") == TOP and module("/m/x.js") is None and "import {v as a47}" in module("/m/t5.js")
        assert make_page().count("modulepreload") == 1 + TOP + TOP * MID
        print("spd2lab selftest ok")
        return 0
    os.makedirs(a.out, exist_ok=True)
    hits = {}
    cert, key, ca, caname = make_cert(os.path.join(a.out, "cert-tmp"))
    srv, reports = serve(a.port, cert, key, hits)
    if a.serve:
        print("https://%s:%d/p?a=x&r=0&i=0&n=5" % (HOST, a.port), flush=True)
        while True:
            time.sleep(60)
    root = os.path.abspath(a.repo_root)
    pl = load_packlab(root)
    say = pl.say

    class Args:
        pkg = a.pkg
        port = 8092
        starts = 1
        rounds = a.rounds
    lab = pl.Lab(Args)
    adb = lab.adb
    adb.run("root", timeout=60)
    time.sleep(3)
    adb.run("wait-for-device", timeout=120)
    lab.rooted = "uid=0" in adb.sh("id", timeout=30)
    pl.start_server(8092, root, os.path.join(os.path.abspath(a.out), "lab-tmp"))
    adb.run("reverse", "tcp:8092", "tcp:8092")
    adb.run("reverse", "tcp:%d" % a.port, "tcp:%d" % a.port)
    # the lab authority becomes a USER certificate of this emulator (the only kind the engine's "enterprise roots" switch reads)
    adb.sh("mkdir -p /data/misc/user/0/cacerts-added")
    say("push ca", adb.run("push", ca, "/data/misc/user/0/cacerts-added/" + caname).strip()[-80:])
    adb.sh("chown -R system:system /data/misc/user/0/cacerts-added; chmod 755 /data/misc/user/0/cacerts-added; chmod 644 /data/misc/user/0/cacerts-added/*; restorecon -R /data/misc/user/0/cacerts-added")
    for s in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        adb.sh("settings put global %s 0" % s)
    adb.sh("svc power stayon true")
    adb.sh("input keyevent KEYCODE_WAKEUP")
    adb.sh("wm dismiss-keyguard")
    apk = os.path.join(root, "geckoapp/build/outputs/apk/debug/geckoapp-debug.apk")
    if os.path.exists(apk):
        adb.run("uninstall", a.pkg, timeout=120)
        say("install", adb.run("install", "-t", apk, timeout=600).strip()[:80])
    adb.sh("setprop debug.kestrel.pref1 'network.dns.localDomains=%s,%s'" % (HOST, AD))
    adb.sh("setprop debug.kestrel.pref2 'security.enterprise_roots.enabled=true'")
    adb.sh("setprop debug.kestrel.gp2 'dom.script_loader.bytecode_cache.strategy=-1'")   # what the owner's tablet runs with ("Compile scripts", lab_bytecode)
    rows, bad, checks = [], [], []

    def debug(what, arg=None):
        return adb.sh("am start -n %s/app.kestrel.browser.MainActivity --es kestrel_debug %s%s" % (a.pkg, what, " --es kestrel_arg '%s'" % arg if arg else ""), timeout=30)

    def view(url):
        return adb.sh("am start -a android.intent.action.VIEW -d '%s' -p %s" % (url, a.pkg), timeout=60)

    def ticks():
        out = {}
        for pid, name in lab.pids():
            t = parse_stat_ticks(adb.sh("cat /proc/%d/stat" % pid, timeout=20) or "")
            if t is not None:
                k = "parent" if name == a.pkg else ("tab" if ":tab" in name or "sandboxed_tab" in name else "gpu" if ":gpu" in name else "other")
                out[k] = out.get(k, 0) + t
        return out

    switch = {"now": None}

    def start(cache, shields):
        if a.raw_pref:                                          # the engine preference alone, as Mozilla ships it (run 51018099684): the ad blocker does not know
            adb.sh("setprop debug.kestrel.gp1 '%s'" % (CACHE if cache else ""))
        elif switch["now"] != cache:                            # the real switch of Settings > Network lab: saved while the app runs, read at the next start
            if switch["now"] is None:
                view("http://localhost:8092/ping")
                time.sleep(20)
            debug("jscache", "on" if cache else "off")
            time.sleep(3)
            switch["now"] = cache
        lab.kill()
        time.sleep(2)
        lab.logcat_clear()
        view("http://localhost:8092/ping")
        end = time.time() + 90
        while time.time() < end:
            ev = lab.health_since_clear()
            if any(e["layer"] == "engine" and e["ev"] == "runtime-ready" for e in ev):
                break
            time.sleep(1)
        time.sleep(9)                                           # the blocker's list image is loaded and the start-up work is over
        debug("shields", "%s|%s" % (shields, HOST))
        time.sleep(2)

    def wait(cond, secs):
        end = time.time() + secs
        while time.time() < end:
            if cond():
                return True
            time.sleep(0.25)
        return False

    def one(arm, shields, cache, rnd):
        start(cache, shields)
        mark = len(reports)
        mine = lambda: [r for t, r in reports[mark:] if r.get("a") == arm and r.get("r") == str(rnd)]
        n0 = sum(v for k, v in hits.items() if k.startswith("/m/"))
        view("https://%s:%d/p?a=%s&r=%d&i=0&n=%d" % (HOST, a.port, arm, rnd, a.loads))
        first, last = 2, a.loads - 4                            # the processor time is read over the ordinary warm navigations (loads 3 .. last)
        ok = wait(lambda: len(mine()) > first, 90)
        t0 = ticks()
        ok = ok and wait(lambda: len(mine()) > last, 90)
        t1 = ticks()
        ok = ok and wait(lambda: len(mine()) >= a.loads, 90)
        time.sleep(2)
        procs = {}
        for pid, name in lab.pids():
            d = pl.parse_smaps_rollup(adb.sh("cat /proc/%d/smaps_rollup" % pid, timeout=30))
            k = "parent" if name == a.pkg else ("tab" if ":tab" in name or "sandboxed_tab" in name else "gpu" if ":gpu" in name else "other")
            if d:
                procs[k] = procs.get(k, 0) + d.get("Pss", 0)
        got = mine()
        n = max(1, last - first)
        row = {"arm": arm, "round": rnd, "loads": got, "cpu_ms_per_load": {k: round((t1.get(k, 0) - t0.get(k, 0)) * 10.0 / n) for k in ("parent", "tab", "gpu")}, "pss_mb": {k: round(v / 1024.0, 1) for k, v in procs.items()},
               "module_requests_at_server": sum(v for k, v in hits.items() if k.startswith("/m/")) - n0}
        if not ok:
            bad.append({"arm": arm, "round": rnd, "why": "only %d of %d loads reported" % (len(got), a.loads)})
        rows.append(row)
        say(arm, "round", rnd, "mod ms", [r.get("mod") for r in got], "zero", [r.get("zero") for r in got][-1:], "cpu", row["cpu_ms_per_load"], "pss", row["pss_mb"])
        if rnd == 1:
            debug("dump")
            time.sleep(6)
            txt = adb.sh("run-as %s cat files/debug-diag.txt" % a.pkg, timeout=30)
            for ln in txt.splitlines():
                if " page timing " in ln and HOST in ln and ln.count(" jm=") and "timing" not in row:   # what a tablet's upload would say about such a load
                    row["timing"] = ln[:420]
                    say(arm, ln[:420])
                if "script-memory" in ln:
                    row["memory"] = ln[-220:]
                    say(arm, ln[-220:])
                if ln.startswith("Blocker:"):
                    row["blocker"] = ln[:900]
                    say(arm, ln[:500])

    def check(cache):
        """Shields down: the page loads the ad script (allowed). Then Shields go up and the page is opened again: it must be blocked."""
        name = "cache-on" if cache else "cache-off"
        start(cache, "off")
        for i, sh in ((0, "off"), (1, "off"), (2, "on"), (3, "on"), (4, "on"), (5, "on")):   # (two page processes: a second visit in the SAME process is what uses the memory)
            if i == 2:
                debug("shields", "on|%s" % HOST)
                time.sleep(3)
            mark = len(reports)
            view("https://%s:%d/c?c=%s&i=%d" % (HOST, a.port, name, i))
            wait(lambda: any(r.get("check") == name and r.get("i") == str(i) for t, r in reports[mark:]), 30)
            got = [r for t, r in reports[mark:] if r.get("check") == name and r.get("i") == str(i)]
            r = got[0] if got else {"ad": "no report", "pre": "no report"}
            checks.append({"cache": cache, "load": i, "shields": sh, "ad": r.get("ad"), "pre": r.get("pre")})
            say("check", checks[-1])
            time.sleep(2)

    def save():
        text = report(rows, checks, bad, a)
        with open(os.path.join(a.out, "SPD2-REPORT.md"), "w") as f:
            f.write(text)
        with open(os.path.join(a.out, "spd2-results.json"), "w") as f:
            json.dump({"rows": rows, "checks": checks, "failures": bad}, f, indent=1)
        return text

    try:
        for c in (False, True):
            check(c)
            save()
        for rnd in range(1, a.rounds + 1):
            k = (rnd - 1) % len(ARMS)
            for arm, shields, cache in ARMS[k:] + ARMS[:k]:
                if adb.run("get-state", timeout=15).strip() != "device":
                    bad.append({"arm": arm, "round": rnd, "why": "the emulator is offline"})
                    continue
                one(arm, shields, cache, rnd)
                save()
    finally:
        for n in ("pref1", "pref2", "gp1", "gp2"):
            adb.sh("setprop debug.kestrel.%s ''" % n)
        print("\n" + save(), flush=True)
        for n in os.listdir(os.path.join(a.out, "cert-tmp")):
            os.remove(os.path.join(a.out, "cert-tmp", n))     # nothing of the throw-away key is kept
    return 0


def report(rows, checks, bad, a):
    def warm(r, key, kinds):
        v = [int(x[key]) for x in r["loads"] if int(x.get("i", 0)) >= 3 and (x.get("nt") in kinds) and x.get(key, "").lstrip("-").isdigit() and int(x[key]) >= 0]
        return statistics.median(v) if v else None
    M = [("last module run, ordinary repeat visit (ms)", lambda r: warm(r, "mod", ("navigate",))), ("rows drawn, ordinary repeat visit (ms)", lambda r: warm(r, "drawn", ("navigate",))),
         ("first contentful paint, ordinary repeat visit (ms)", lambda r: warm(r, "fcp", ("navigate",))), ("last module run, reload (ms)", lambda r: warm(r, "mod", ("reload",))),
         ("average time of one module request, ordinary repeat visit (ms)", lambda r: (lambda s, n: s / n if s is not None and n else None)(warm(r, "sum", ("navigate",)), warm(r, "rn", ("navigate",)))),
         ("first load after the start (ms, last module)", lambda r: next((int(x["mod"]) for x in r["loads"] if x.get("i") == "0"), None)),
         ("processor time of the browser process per load (ms)", lambda r: r["cpu_ms_per_load"].get("parent")), ("processor time of the page process per load (ms)", lambda r: r["cpu_ms_per_load"].get("tab")),
         ("page process memory after the last load (MB)", lambda r: r["pss_mb"].get("tab")), ("all processes (MB)", lambda r: sum(r["pss_mb"].values()) if r["pss_mb"] else None)]
    L = ["# SPD2: the script memory cache and the ad blocker's handover, on the real engine", "",
         "%d rounds, %d loads per start, about 300 modules per load. up and up2 are the SAME configuration: their gap is the noise. x86 emulator: only the differences count." % (max([r["round"] for r in rows] or [0]), a.loads), ""]
    for label, fn in M:
        L += ["### " + label, "", "| Arm | n | median | spread | against up |", "| :- | -: | -: | -: | -: |"]
        col = {arm: [v for v in (fn(r) for r in rows if r["arm"] == arm) if v is not None] for arm, _, _ in ARMS}
        base = statistics.median(col["up"]) if col["up"] else None
        noise = abs(statistics.median(col["up2"]) - base) if base is not None and col["up2"] else None
        for arm, _, _ in ARMS:
            v = col[arm]
            if not v:
                L.append("| %s | 0 | - | - | - |" % arm)
                continue
            m = statistics.median(v)
            d = ""
            if base and arm != "up":
                d = "%+.1f %%%s" % ((m - base) / base * 100.0, " **beyond noise**" if noise is not None and abs(m - base) > 2.0 * max(noise, mad(v), mad(col["up"])) else "")
            L.append("| %s | %d | %.1f | %.1f | %s |" % (arm, len(v), m, mad(v), d))
        L.append("")
    L += ["### Correctness (Shields down twice, then up four times; the ad script must be blocked once they are up; the preload must say load every time)", "", "| Cache | load | Shields | ad script | preload event |", "| :- | -: | :- | :- | :- |"]
    L += ["| %s | %d | %s | %s | %s |" % ("on" if c["cache"] else "off", c["load"], c["shields"], c["ad"], c["pre"]) for c in checks]
    L += ["", "Module requests that reached the lab server per start: " + ", ".join("%s r%d: %d" % (r["arm"], r["round"], r["module_requests_at_server"]) for r in rows), ""]
    for r in rows:
        if r.get("timing"):
            L += ["- %s: %s" % (r["arm"], r["timing"])]
        if r.get("memory"):
            L += ["- %s: %s" % (r["arm"], r["memory"])]
        if r.get("blocker"):
            L += ["- %s: %s" % (r["arm"], r["blocker"])]
    if bad:
        L += ["", "## Failures"] + ["- %s round %s: %s" % (b["arm"], b["round"], b["why"]) for b in bad]
    return "\n".join(L) + "\n"


if __name__ == "__main__":
    sys.exit(main())
