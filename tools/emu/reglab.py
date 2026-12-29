#!/usr/bin/env python3
"""REG: is this build as fast and as light as an earlier release, and does it still block and switch tabs the same? (CPF2 / SND2, owner 2026-12-25: "be sure not to negatively affect anything in the app, slow anything down ...")

  python3 -I tools/emu/reglab.py --patch --repo-root DIR           before the third build: claude.ai's two scripts (quietwipe) also run on this lab's pages, to see what they cost a page of claude.ai
  python3 -u -I tools/emu/reglab.py --old A.apk --new B.apk --newq C.apk --pkg app.kestrel.browser.gecko.debug --rounds 3

Every round installs each build afresh (the built-in extension is only read again for a new install or a new version), in turning order, on one emulator:
  start     cold and warm starts on a small page: Android's own TotalTime, the engine ready, the page loaded
  page      300 small JavaScript modules (the shape of claude.ai / github.com, spd2lab.py), eight loads: last module run, rows drawn; processor time of the browser and of the page process per load
  tabs      twelve switches between three live tabs: the engine's first frame
  memory    PSS of every process after that
  blocking  a script the lists block must not run, one they do not block must
Only the differences inside one run mean something (x86 emulator, two cores). Printed between ==REG markers. Standard library only.
"""
import argparse, http.server, importlib.util, json, os, socketserver, statistics, sys, threading, time, urllib.parse

PORT = 8094
REP = []


def load(root, name):
    spec = importlib.util.spec_from_file_location(name, os.path.join(root, "tools", "emu", name + ".py")); m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m); return m


def serve(spd):
    page = spd.make_page().encode(); mods = {}
    check = ("<!doctype html><meta charset=utf-8><title>c</title><script src='http://%s:%d/c/ad.js' onerror='window.__adErr=1'></script><script src='/c/ok.js'></script>"
             "<script>setTimeout(function(){fetch('/report?check=1&a='+new URLSearchParams(location.search).get('a')+'&ad='+(window.__ad?'ran':window.__adErr?'blocked':'nothing')+'&ok='+(window.__ok?'ran':'blocked'));},900)</script>" % (spd.AD, PORT)).encode()

    class H(http.server.BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"

        def log_message(self, *a):
            pass

        def _send(self, data, ctype, code=200, cache="no-cache"):
            self.send_response(code); self.send_header("Content-Type", ctype); self.send_header("Content-Length", str(len(data))); self.send_header("Cache-Control", cache); self.end_headers(); self.wfile.write(data)

        def do_GET(self):
            p, _, q = self.path.partition("?")
            try:
                if p == "/p":
                    return self._send(page, "text/html; charset=utf-8")
                if p == "/c":
                    return self._send(check, "text/html; charset=utf-8")
                if p == "/c/ad.js":
                    return self._send(b"window.__ad=1;", "text/javascript")
                if p == "/c/ok.js":
                    return self._send(b"window.__ok=1;", "text/javascript")
                if p == "/report":
                    REP.append(dict(urllib.parse.parse_qsl(q))); return self._send(b"ok", "text/plain", cache="no-store")
                if p not in mods:
                    s = spd.module(p); mods[p] = s.encode() if s else None
                return self._send(mods[p], "text/javascript", cache="public, max-age=31536000, immutable") if mods[p] is not None else self._send(b"not found", "text/plain", 404)
            except OSError:
                self.close_connection = True

    class S(socketserver.ThreadingMixIn, http.server.HTTPServer):
        daemon_threads = True; allow_reuse_address = True; request_queue_size = 128

        def handle_error(self, request, client_address):
            pass
    threading.Thread(target=S(("0.0.0.0", PORT), H).serve_forever, daemon=True).start()


def patch(root):
    p = os.path.join(root, "geckoapp/src/main/assets/kestrel-shields/manifest.json"); t = open(p).read(); old = '"https://claude.ai/*"\n'
    assert t.count(old) == 2, "the two claude.ai entries moved"
    open(p, "w").write(t.replace(old, '"https://claude.ai/*",\n        "http://localhost/*"\n')); print("REG lab patch applied")


def main():
    ap = argparse.ArgumentParser()
    for x in ("old", "new", "newq"):
        ap.add_argument("--" + x, default="")
    ap.add_argument("--patch", action="store_true"); ap.add_argument("--look", default="", help="THM1: the third build wears this look: id|layout"); ap.add_argument("--repo-root", default="."); ap.add_argument("--pkg", default="app.kestrel.browser.gecko.debug"); ap.add_argument("--rounds", type=int, default=3); ap.add_argument("--starts-only", action="store_true"); ap.add_argument("--out", default=".")
    a = ap.parse_args(); root = os.path.abspath(a.repo_root)
    if a.patch:
        patch(root); return 0
    pl = load(root, "packlab"); spd = load(root, "spd2lab"); os.makedirs(a.out, exist_ok=True); serve(spd)

    class Args:
        pkg = a.pkg; port = 8092; starts = 1; rounds = a.rounds
    lab = pl.Lab(Args); adb = lab.adb
    adb.run("root", timeout=60); time.sleep(3); adb.run("wait-for-device", timeout=120); lab.rooted = "uid=0" in adb.sh("id", timeout=30)
    pl.start_server(8092, root, os.path.join(os.path.abspath(a.out), "lab-tmp"))
    for p in (8092, PORT):
        adb.run("reverse", "tcp:%d" % p, "tcp:%d" % p)
    for s in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        adb.sh("settings put global %s 0" % s)
    adb.sh("svc power stayon true"); adb.sh("input keyevent KEYCODE_WAKEUP"); adb.sh("wm dismiss-keyguard")
    adb.sh("setprop debug.kestrel.pref1 'network.dns.localDomains=%s'" % spd.AD)
    apks = [(n, f) for n, f in (("old", a.old), ("new", a.new), ("newq", a.newq)) if f]; got = {n: {} for n, _ in apks}; bad = []

    def add(n, k, v):
        if v is not None:
            got[n].setdefault(k, []).append(v)

    def debug(what, arg=None):
        return adb.sh("am start -n %s/app.kestrel.browser.MainActivity --es kestrel_debug %s%s" % (a.pkg, what, " --es kestrel_arg '%s'" % arg if arg else ""), timeout=30)

    def view(u):
        return adb.sh("am start -a android.intent.action.VIEW -d '%s' -p %s" % (u, a.pkg), timeout=60)

    def wait(f, secs):
        end = time.time() + secs
        while time.time() < end:
            if f():
                return True
            time.sleep(0.25)
        return False

    def ticks():
        o = {}
        for pid, name in lab.pids():
            t = spd.parse_stat_ticks(adb.sh("cat /proc/%d/stat" % pid, timeout=20) or "")
            if t is not None:
                k = "parent" if name == a.pkg else "tab" if "tab" in name else "other"; o[k] = o.get(k, 0) + t
        return o

    sysp = {"pid": adb.sh("pidof system_server", timeout=30).strip(), "starts": 0}

    def android(when):
        """Did the emulated Android itself (system_server) go down? After about 105 app starts in one boot its process list breaks (ActivityManager: IndexOutOfBoundsException Index: -1), whatever app it is: then it restarts."""
        pid = adb.sh("pidof system_server", timeout=30).strip()
        if pid != sysp["pid"]:
            print("==REG THE EMULATED ANDROID RESTARTED (%s): system_server %s -> %s after %d starts" % (when, sysp["pid"], pid, sysp["starts"]), flush=True)
            end = time.time() + 180
            while time.time() < end and "package:" not in adb.sh("pm path android", timeout=30):
                time.sleep(3)
            time.sleep(15); adb.sh("input keyevent KEYCODE_WAKEUP"); adb.sh("wm dismiss-keyguard"); sysp.update(pid=adb.sh("pidof system_server", timeout=30).strip(), starts=0); return True
        return False

    def stuck(n, r, k, s):
        """A start that never showed its page: everything that can say why."""
        if android("seen after a stuck start of " + n):
            return
        print("==REG STUCK %s round %d start %d: %s" % (n, r, k, {x: s.get(x) for x in ("am_total_ms", "runtime_ready_s", "page_loaded_s", "ui_block_ms", "wall_s")}), flush=True)
        print("   processes: " + ", ".join("%s %d" % (nm.replace(a.pkg, "app"), p) for p, nm in lab.pids()), flush=True)
        for e in lab.health_since_clear()[-60:]:
            print("   health +%.2f %s %s %s" % (e["t"], e["layer"], e["ev"], (e["rest"] or "")[:200]), flush=True)
        for ln in [x for x in adb.run("logcat", "-b", "events", "-d", "-v", "time", timeout=60).splitlines() if "am_" in x and "kestrel" in x][-25:]:
            print("   events " + ln[:240], flush=True)
        for ln in [x for x in adb.run("logcat", "-d", "-v", "time", timeout=60).splitlines() if __import__("re").search(r" [EWF]/", x)][-60:]:
            print("   log " + ln[:240], flush=True)
        for pid, nm in lab.pids():
            out = adb.sh("debuggerd -b %d" % pid, timeout=60)
            for blk in __import__("re").split(r"\n(?=\")", out):
                m = __import__("re").match(r'"([^"]+)" sysTid=(\d+)', blk.strip())
                if m and __import__("re").search(r"^Gecko$|Web Content|WebExtensions|IPDL|main|kestrel|IPC", m.group(1)):
                    fr = __import__("re").findall(r"#\d+ pc ([0-9a-f]+)\s+(\S+)(?: \((.*?)\))?", blk)
                    print("   stack %s [%s] %s" % (nm.replace(a.pkg, "app"), m.group(1), " < ".join("%s+%s%s" % (os.path.basename(f).replace("libxul.so", "xul"), pc.lstrip("0"), " " + sy[:40] if sy else "") for pc, f, sy in fr[:14])), flush=True)
        view("http://localhost:8092/ping?again"); time.sleep(20)
        ok = any(e["layer"] == "page" and e["ev"] == "loaded" for e in lab.health_since_clear()); time.sleep(20); android("40 s after a stuck start of " + n); print("   20 s after opening another page: %s" % ("it loaded" if ok else "still nothing"), flush=True)

    if a.starts_only:                                           # how often does a start never show its page? fresh install, then six starts, again and again; every failure is described
        cnt = {n: [0, 0] for n, _ in apks}
        for r in range(a.rounds):
            for n, apk in (apks if r % 2 == 0 else apks[::-1]):
                if not lab.install(n, apk):
                    time.sleep(20); android("at an install that failed")
                    if not lab.install(n, apk):
                        continue
                for k in range(7):
                    if k:
                        lab.kill()
                        if k % 2 == 0:
                            lab.drop_caches()
                        time.sleep(2)
                    s = lab.launch("http://localhost:8092/ping", 120 if k == 0 else 90); cnt[n][0] += 1; sysp["starts"] += 1
                    if s.get("crash"):
                        cnt[n][1] += 1; stuck(n, r, k, s)
                    if k == 0:
                        time.sleep(12)
            print("==REG STARTS after round %d: %s" % (r, ", ".join("%s %d starts, %d stuck" % (n, c[0], c[1]) for n, c in cnt.items())), flush=True)
        return 0

    for r in range(a.rounds):
        order = apks[r % len(apks):] + apks[:r % len(apks)]
        for n, apk in (order if r % 2 == 0 else order[::-1]):
            if not lab.install(n, apk):
                bad.append("%s round %d: not installed" % (n, r)); continue
            ping = "http://localhost:8092/ping"
            if lab.launch(ping, 120).get("crash"):
                bad.append("%s round %d: the first start failed" % (n, r)); continue
            time.sleep(12)                                      # the lists are compiled and kept
            if n == "newq" and a.look:                          # THM1: the same code in another look, with everything moved
                lab.kill(); time.sleep(1); f = "/data/data/%s/shared_prefs/kestrel.xml" % a.pkg; t = adb.sh("cat %s" % f); k, _, v = a.look.partition("|")
                with open(os.path.join(a.out, "prefs.xml"), "w") as o:
                    o.write(t.replace("</map>", '<string name="look_theme">%s</string><string name="look_l_%s">%s</string>\n</map>' % (k, k, v)))
                adb.run("push", os.path.join(a.out, "prefs.xml"), "/data/local/tmp/prefs.xml"); adb.sh("rm -f %s.bak; cat /data/local/tmp/prefs.xml > %s" % (f, f)); print("==REG look set: %s" % adb.sh("grep -c look_theme %s" % f).strip(), flush=True)
            for k in range(6):
                lab.kill()
                if k % 2:
                    lab.drop_caches()
                time.sleep(2); s = lab.launch(ping, 90); w = "cold" if k % 2 else "warm"
                if s.get("crash"):
                    bad.append("%s round %d: start failed" % (n, r)); stuck(n, r, k, s); continue
                add(n, "start %s, Android's total ms" % w, s["am_total_ms"]); add(n, "start %s, engine ready ms" % w, round(s["runtime_ready_s"] * 1000) if s["runtime_ready_s"] else None); add(n, "start %s, page loaded ms" % w, round(s["page_loaded_s"] * 1000))
                add(n, "start, longest stop of the app's screen thread ms", s["ui_block_ms"])
            time.sleep(6); tag = "%s%d" % (n, r); mine = lambda: [x for x in REP if x.get("a") == tag and "mod" in x]
            view("http://localhost:%d/p?a=%s&r=0&i=0&n=8" % (PORT, tag)); ok = wait(lambda: len(mine()) > 1, 90); t0 = ticks(); ok = ok and wait(lambda: len(mine()) > 5, 90); t1 = ticks(); ok = ok and wait(lambda: len(mine()) >= 8, 60)
            if not ok:
                bad.append("%s round %d: %d of 8 page loads" % (n, r, len(mine())))
            for x in mine()[1:]:
                add(n, "page, last module run ms", int(x["mod"])); add(n, "page, rows drawn ms", int(x["drawn"])); add(n, "page, 300 requests together ms", int(x["sum"]))
            for k in ("parent", "tab"):
                add(n, "page, processor ms per load, " + ("browser" if k == "parent" else "page process"), round((t1.get(k, 0) - t0.get(k, 0)) * 10 / 4.0))
            view("http://localhost:%d/c?a=%s" % (PORT, tag)); c = lambda: [x for x in REP if x.get("check") and x.get("a") == tag]; wait(c, 30); got[n].setdefault("blocking", []).append("%s/%s" % (c()[0]["ad"], c()[0]["ok"]) if c() else "no report")
            view("http://localhost:8092/page/text"); time.sleep(6); lab.logcat_clear()
            for k in range(12):
                debug("switchtab", str((0, 1, 2)[k % 3])); time.sleep(1.6)
            for e in lab.health_since_clear():
                if e["layer"] == "tabs" and e["ev"] == "switch-done":
                    add(n, "tab switch (%s), first frame ms" % e["kv"].get("kind"), int("".join(ch for ch in e["kv"].get("first-frame", e["rest"].split("first-frame=")[-1]) if ch.isdigit()) or 0))
            time.sleep(8); lab.snapshot_memory(n, r); add(n, "memory, all processes MB", round(lab.mem[-1]["total_pss_kb"] / 1024.0, 1)); add(n, "memory, own data MB", round(lab.mem[-1]["total_pss_anon_kb"] / 1024.0, 1))
            print("==REG round %d %s done" % (r, n), flush=True)
    print("==REG %-52s %s" % ("median (spread = middle half) of n values", "  ".join("%-26s" % n for n, _ in apks)), flush=True)
    for k in sorted({k for g in got.values() for k in g if k != "blocking"}):
        def cell(v):
            if not v:
                return "-"
            v = sorted(v); m = len(v); return "%g (%g-%g) n=%d" % (round(statistics.median(v), 1), v[m // 4], v[min(m - 1, 3 * m // 4)], m)
        print("==REG %-52s %s" % (k, "  ".join("%-26s" % cell(got[n].get(k, [])) for n, _ in apks)), flush=True)
    print("==REG %-52s %s" % ("a script on the lists / one that is not", "  ".join("%-26s" % ",".join(sorted(set(got[n].get("blocking", ["-"])))) for n, _ in apks)), flush=True)
    for k in sorted({k for g in got.values() for k in g if k.startswith(("tab switch", "memory", "start"))}):
        for n, _ in apks:
            print("==REGALL %s | %s | %s" % (k, n, " ".join(str(x) for x in got[n].get(k, []))), flush=True)
    print("==REG problems: %s" % ("; ".join(bad) or "none"), flush=True); json.dump(got, open(os.path.join(a.out, "reg-results.json"), "w"), indent=1)
    return 0


if __name__ == "__main__":
    sys.exit(main())
