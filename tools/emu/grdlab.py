#!/usr/bin/env python3
"""LDR2 (research/LDR2_DIAG_REVIEW_2026-12-29.md): the pop-up and redirect guard on the real engine, the release before against this code: sign-in pages and windows that get their address later must open, advertisements must not.

  python3 -u -I tools/emu/grdlab.py --old A.apk --new B.apk --pkg app.kestrel.browser.gecko.debug

Each case is one page that fills the screen with a button; `input tap` presses it (a real touch: the guard believes nothing else) and the page then does what such a page does. What opened is read from the lab's own web server
(the target page was asked for, and says whether it has an opener), what was judged from the app's Health lines in logcat. The hosts are *.localhost names: different sites for the app, all this server for the engine.
Printed between "==GRD" markers. Nothing here is part of the app.
"""
import argparse, http.server, json, re, socketserver, subprocess, sys, threading, time, urllib.parse

PORT = 8096
EV, LOCK = [], threading.Lock()
M, L, A = ("http://%s:%d" % (h, PORT) for h in ("movie.localhost", "login.shop.localhost", "landing.other.localhost"))      # (a host called "ads." is on the lists)

LATE = "var w=window.open(%s);window.w=w;try{w.document.write('Loading');w.document.body.style.margin='0';}catch(e){S('threw '+e);}setTimeout(function(){try{w.location.href='%s';}catch(e){S('threw '+e);}},%d);"
B = "'about:blank','_blank'"
CLICK = "var a=document.createElement('a');a.href='%s';document.body.appendChild(a);a.click();"
READ = "var k=setInterval(function(){try{if(w.location.hash){S('answer '+w.location.hash);clearInterval(k);}}catch(e){}},100);"
# name: (host the page is on, what the press does (None = a real link), is there a player, what must open with the old build / with this one, words)
CASES = [
    ("link", M, None, 0, 1, 1, "a real link to another site in a new tab (control)"),
    ("link-utm", M, None, 0, 1, 1, "the same link with a tracking word in it"),
    ("jump-ad", M, "location.href='%s/t?n={n}'" % A, 0, 0, 0, "a button that sends the tab to another site (what an ad does)"),
    ("jump-listed", M, "location.href='https://propellerads.com/?n={n}'", 0, 0, 0, "... to a host the ad lists name"),
    ("jump-listed-login", M, "location.href='https://login.propellerads.com/?n={n}'", 0, 0, 0, "... to a listed host that calls itself a sign-in page"),
    ("win-listed-login", M, "window.open('https://login.propellerads.com/?n={n}')", 0, 0, 0, "a new window for that listed host"),
    ("win-listed-oauth", M, "window.open('https://propellerads.com/?client_id=1&redirect_uri=2&n={n}')", 0, 0, 0, "a new window for a listed host with the words of a sign-in request"),
    ("jump-signin", M, "location.href='%s/t?n={n}'" % L, 0, 0, 1, "a button that sends the tab to a sign-in page"),
    ("jump-back", L, "location.href='%s/t?n={n}'" % M, 0, 0, 1, "the sign-in page sends the tab back"),
    ("click-signin", M, CLICK % (L + "/t?n={n}"), 0, 0, 1, "the same, as a link the page clicks itself"),
    ("click-ad", M, CLICK % (A + "/t?n={n}"), 0, 0, 0, "an ad as a link the page clicks itself"),
    ("win-signin", M, "window.w=window.open('%s/t?n={n}')" % L, 0, 0, 1, "a new window for a sign-in page"),
    ("win-signin-utm", M, "window.w=window.open('%s/t?n={n}&utm_source=x')" % L, 0, 0, 1, "... with a tracking word in its address"),
    ("win-ad", M, "window.open('%s/t?n={n}')" % A, 0, 0, 0, "a new window for an ad"),
    ("late-signin", M, LATE % (B, L + "/t?n={n}", 700), 0, 0, 1, "an empty window that gets a sign-in address after 0.7 s"),
    ("late-answer", M, LATE % (B, L + "/back?n={n}", 700) + READ, 0, 0, 1, "... and the page reads the answer of the sign-in from its window"),
    ("late-empty", M, LATE % ("'','auth'", L + "/t?n={n}", 700), 0, 0, 1, "an empty window by its other spelling"),
    ("late-same", M, LATE % (B, "/t?n={n}", 700), 0, 0, 1, "... an address of the same site after 0.7 s"),
    ("late-slow", M, LATE % (B, "/t?n={n}", 3600), 0, 0, 1, "... after 3.6 s (a slow server)"),
    ("late-too", M, LATE % (B, "/t?n={n}", 6000), 0, 0, 0, "... after 6 s (too late: the icon gets it)"),
    ("late-ad", M, LATE % (B, A + "/t?n={n}", 700), 0, 0, 0, "... the address of an ad"),
    ("late-empty-ad", M, LATE % ("''", A + "/t?n={n}", 700), 0, 0, 0, "... the same by the other spelling"),
    ("late-player", M, LATE % (B, "/t?n={n}", 700), 1, 0, 0, "a press on a player: an empty window of the same site"),
    ("win-player", M, "window.open('%s/t?n={n}')" % A, 1, 0, 0, "a press on a player: a window for an ad"),
]


def page(case, n):
    _, _, js, player, _, _, _ = next(c for c in CASES if c[0] == case)
    head = "<!doctype html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width, initial-scale=1'><title>%s</title></head><body style='margin:0'>" % case
    tell = "<script>function S(v){fetch('/log?n=%s&v='+encodeURIComponent(v),{keepalive:true}).catch(function(){});}addEventListener('message',function(e){S('message '+e.data+' closed='+(window.w?window.w.closed:'?'));});" % n
    if js is None:
        return head + "<a target='_blank' href='%s/t?n=%s%s' style='display:block;height:100vh;font:30px sans-serif'>the link</a>" % (A, n, "&utm_source=x" if case.endswith("utm") else "") + tell + "S('ready');</script>"
    js = js.replace("{n}", n)
    body = ("<video id='v' src='/none.mp4' style='display:block;width:100vw;height:70vh;background:#000'></video><script>HTMLMediaElement.prototype.play=function(){S('play');return Promise.resolve();};</script>" if player
            else "<button id='v' style='display:block;width:100vw;height:100vh;font:30px sans-serif'>Continue</button>")
    return head + body + tell + "document.getElementById('v').addEventListener('click',function(e){if(e.isTrusted)S('press');%s});S('ready');</script>" % js


class H(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *a):
        pass

    def do_GET(self):
        u = urllib.parse.urlparse(self.path); q = dict(urllib.parse.parse_qsl(u.query)); n = q.get("n", ""); out, code, typ = b"", 200, "text/html; charset=utf-8"
        with LOCK:
            if u.path == "/log":
                EV.append((time.time(), n, q.get("v", "")))
            elif u.path == "/t":
                EV.append((time.time(), n, "TARGET " + (self.headers.get("Host") or "?") + (" with utm" if "utm_" in u.query else "")))
                out = ("<!doctype html><title>opened</title><h1>opened</h1><script>try{if(window.opener)window.opener.postMessage('hello','*');}catch(e){}fetch('/log?n=%s&v='+encodeURIComponent((window.opener?'opener':'no-opener')+(history.length>1?' same tab':' new tab'))).catch(function(){});</script>" % n).encode()
            elif u.path == "/back":
                EV.append((time.time(), n, "TARGET " + (self.headers.get("Host") or "?")))
                out = ("<!doctype html><title>sign-in</title><h1>signing in</h1><script>setTimeout(function(){location.href='%s/cb?n=%s#code=42';},400);</script>" % (M, n)).encode()
            elif u.path == "/cb":
                out = b"<!doctype html><title>back</title><h1>back</h1>"
            elif u.path == "/p":
                out = page(q["c"], n).encode()
            else:
                code = 404; typ = "text/plain"
        self.send_response(code); self.send_header("Content-Type", typ); self.send_header("Cache-Control", "no-store"); self.send_header("Content-Length", str(len(out))); self.end_headers(); self.wfile.write(out)


class S(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True; allow_reuse_address = True

    def handle_error(self, request, client_address):
        pass


def adb(*a, t=120):
    try:
        r = subprocess.run(["adb", *a], capture_output=True, timeout=t); return (r.stdout + r.stderr).decode("utf-8", "replace")
    except subprocess.TimeoutExpired:
        return "TIMEOUT"


class Lab:
    def __init__(self, pkg):
        self.pkg = pkg

    def sh(self, c, t=60):
        return adb("shell", c, t=t)

    def view(self, u):
        self.sh("am start -W -a android.intent.action.VIEW -d '%s' -p %s" % (u, self.pkg))

    def seen(self, n):
        with LOCK:
            return [v for _, k, v in EV if k == n]

    def wait(self, n, what, secs):
        end = time.time() + secs
        while time.time() < end:
            if any(v.startswith(what) for v in self.seen(n)):
                return True
            time.sleep(0.2)
        return False

    def run(self, build, case, host, wait):
        n = "%s-%s" % (build, case); adb("logcat", "-c")
        self.view("%s/p?c=%s&n=%s" % (host, case, n))
        if not self.wait(n, "ready", 40):
            print("==GRD %s %-18s the page never came up" % (build, case), flush=True); return None
        time.sleep(1.8); self.sh("input tap 300 420"); time.sleep(wait)
        v = self.seen(n); log = [m.group(1) for m in re.finditer(r"(guard \S.*)", adb("logcat", "-d", "-v", "raw")) if "ext-state" not in m.group(1)]
        got = sum(1 for x in v if x.startswith("TARGET"))
        print("==GRD %s %-18s opened=%d page says %s | %s" % (build, case, got, json.dumps([x for x in v if x != "ready"]), " || ".join(x[:110] for x in log)[:520]), flush=True)
        return dict(got=got, v=v, log=" ".join(log))


def main():
    p = argparse.ArgumentParser(); p.add_argument("--old"); p.add_argument("--new"); p.add_argument("--pkg", default="app.kestrel.browser.gecko.debug"); a = p.parse_args()
    threading.Thread(target=S(("0.0.0.0", PORT), H).serve_forever, daemon=True).start()
    adb("root"); time.sleep(3); adb("wait-for-device"); adb("reverse", "tcp:%d" % PORT, "tcp:%d" % PORT); lab = Lab(a.pkg)
    for c in ("svc power stayon true", "input keyevent KEYCODE_WAKEUP", "wm dismiss-keyguard"):
        lab.sh(c)
    adb("logcat", "-G", "8M"); bad = []; good = 0
    for build, apk in (("old", a.old), ("new", a.new)):
        out = adb("install", "-r", "-t", apk, t=300)
        if "Success" not in out:
            print("==GRD install failed: " + out[-300:]); return 1
        lab.view("%s/p?c=link&n=%s-warm" % (M, build)); lab.wait(build + "-warm", "ready", 90); time.sleep(20)      # the block lists load a moment after the first page
        for case, host, _, _, old, new, words in CASES:
            r = lab.run(build, case, host, 9 if case.startswith("late-too") else 6.5 if case == "late-slow" else 4)
            want = old if build == "old" else new
            ok = r is not None and (r["got"] > 0) == bool(want) and (case.startswith("link") or "press" in r["v"])      # (a press that never reached the page proves nothing)
            v, log, tests = " | ".join(r["v"]) if r else "", r["log"] if r else "", []
            if case in ("jump-listed", "jump-listed-login"):
                tests.append(("listed=true" in log and "-> STOP" in log and "-> ALLOW" not in log, "stopped by the app: the lists name it"))
            if case.startswith("win-listed"):
                tests.append(("chip-show open" in log and "-> ALLOW" not in log and (build == "old" or "app-wall stopped a new window" in log), "stopped, the icon shows"))
            if case in ("late-player", "win-player"):
                tests.append((r is not None and r["v"].count("play") == 1, "one press started the film"))
            if build == "new":
                if case in ("late-signin", "late-same", "late-empty", "win-signin", "win-signin-utm"):
                    tests.append((re.search(r"\bopener new tab", v) and "no-opener" not in v and "message hello closed=false" in v, "in a new tab, and the page and its window can talk"))
                if case in ("link", "link-utm", "win-signin-utm"):
                    tests.append(("new tab" in v and "with utm" not in v, "in a new tab, without the tracking word"))
                if case == "late-answer":
                    tests.append(("answer #code=42" in v, "it gets the answer"))
                if case in ("late-ad", "late-too", "late-empty-ad"):
                    tests.append(("chip-show open " + ("movie.localhost" if case == "late-too" else "landing.other.localhost") in log, "the icon has the real address"))
            ok = bool(ok and all(t for t, _ in tests)); more = "; ".join(w for _, w in tests)
            good += ok
            print("==GRD   %s %s: %s%s, expected %s" % ("ok  " if ok else "FAIL", build, words, " (%s)" % more if more else "", "it opens" if want else "nothing opens"), flush=True)
            if not ok:
                bad.append("%s %s" % (build, case))
            lab.sh("am start -n %s/app.kestrel.browser.MainActivity --es kestrel_debug closetabs --es kestrel_arg x" % a.pkg); time.sleep(1.2)
    cr = adb("logcat", "-b", "crash", "-d")
    if a.pkg in cr:
        bad.append("a crash"); print("==GRD crash: " + cr[-1500:])
    print("==GRD SUMMARY %d ok, %d failed: %s" % (good, len(bad), "; ".join(bad)), flush=True)
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
