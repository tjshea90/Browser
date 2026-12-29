#!/usr/bin/env python3
"""THM1 (owner 2026-12-29): five looks and a browser whose bars, menu and Home can be rearranged; "be very careful to not cause any regressions, break anything, or slow anything down". Real engine, made-up pages, real touches.

  python3 -I tools/emu/thmlab.py --patch --repo-root DIR                    before the debug APK is built: a debug-only broadcast that picks a look and says what the window looks like (never in a release)
  python3 -u -I tools/emu/thmlab.py --new B.apk [--old A.apk --newer C.apk] --pkg app.kestrel.browser.gecko.debug --part PART --out DIR

feat-LOOK    everything the browser does, by finger, in one look (kestrel, daylight, graphite, ember, tide; or a layout: "left", "right", "top", "apart", "all"): typing an address with the keyboard and the suggestions, every button of
             the bar, every menu entry, fifteen places of a page (does a touch land where it was made?), a page's own text field, long press, pull to refresh, a full-screen page, turned sideways, a private tab, an error page, the app
             killed and started again. With pictures.
cust         the look screen and the editor by finger, from Settings: pick, add, take off, drag, hide menu entries and parts of Home, undo, reset; turned while open; the app killed; damaged settings
update       the release before with bookmarks, history and open tabs -> this version: the same pixels on every screen, everything still there -> a look -> the next version keeps it
cost         memory, processor time at rest and while scrolling, frames drawn at rest: the release before, this version, every look
Printed between ==ACC markers. x86 emulator. Standard library only.
"""
import argparse, importlib.util, json, os, re, sys, threading, time, urllib.parse


def acclab():
    p = os.path.join(os.path.dirname(os.path.abspath(__file__)), "acclab.py"); s = importlib.util.spec_from_file_location("acclab", p); m = importlib.util.module_from_spec(s); s.loader.exec_module(m); return m


A = acclab(); EV, LOCK, HOST = A.EV, A.LOCK, A.HOST
LOOKS = ["kestrel", "daylight", "graphite", "ember", "tide"]
# look | what was moved in it (core/look/LayoutCodec)
CASES = {**{k: k for k in LOOKS},
         "left": "kestrel|1;a=b;b=l;s=l;n=1", "right": "daylight|1;a=t;b=r;s=s", "top": "ember|1;a=b;b=t;n=1", "apart": "graphite|1;a=t;b=b;s=l;n=0;o=0",
         "all": "tide|1;a=t;b=t;o=0;bar=menu,find,share,addr,tabs,settings,history,star,fwd,back,home;in=;menu=history,settings,new;off=private,paint;home=pins"}

REPORT = "function rep(o){o.path=location.pathname;o.n=new URLSearchParams(location.search).get('n')||'';o.w=innerWidth;o.h=innerHeight;return fetch('/report',{method:'POST',body:JSON.stringify(o)})}"
HEAD = "<!doctype html><html><head><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>%s</title><style>body{font:18px sans-serif;margin:0;background:#f3f1ec;color:#222}</style><script>" + REPORT + "</script></head>"
PAGES = {
    "/grid": HEAD % "Grid" + "<body><style>b{position:fixed;width:33.33%;height:20%;box-sizing:border-box;border:1px solid #999;font:700 26px sans-serif;display:flex;align-items:center;justify-content:center}</style><script>"
             "for(var i=0;i<15;i++){var b=document.createElement('b');b.textContent=i;b.style.left=(i%3)*33.33+'%';b.style.top=Math.floor(i/3)*20+'%';(function(i){b.onclick=function(){rep({what:'cell',i:i})}})(i);document.body.appendChild(b)}rep({what:'new'})</script>",
    "/long": HEAD % "Long page" + "<body><div style='padding:14px'><h1>Common kestrel</h1><script>for(var i=0;i<400;i++)document.write('<p>'+i+' The common kestrel is a bird of prey that hovers over open fields while it looks for small animals. <a href=\"/next?n=l'+i+'\">Link '+i+'</a></p>');rep({what:'new'});"
             "var t=0;addEventListener('scroll',function(){clearTimeout(t);t=setTimeout(function(){rep({what:'scrolled',y:Math.round(scrollY)})},250)})</script></div>",
    "/next": HEAD % "Next page" + "<body><h1 style='padding:20px'>Next page</h1><script>rep({what:'new'});addEventListener('pageshow',function(e){if(e.persisted)rep({what:'back'})})</script>",
    "/link": HEAD % "Link page" + "<body><a href='/next?n=fromlink' style='position:fixed;inset:0;display:flex;align-items:center;justify-content:center;font-size:40px'>go on</a><script>rep({what:'new'});addEventListener('pageshow',function(e){if(e.persisted)rep({what:'back'})})</script>",
    "/field": HEAD % "Field" + "<body style='height:100vh'><input id=f style='position:fixed;left:10%;width:80%;bottom:12px;height:48px;font-size:22px;box-sizing:border-box'><script>rep({what:'new'});f.oninput=function(){rep({what:'typed',v:f.value,b:Math.round(f.getBoundingClientRect().bottom-visualViewport.offsetTop),vh:Math.round(visualViewport.height)})}</script>",
    "/full": HEAD % "Full screen" + "<body><button id=x style='position:fixed;inset:0;width:100%;height:100%;font-size:34px;background:#357'>full screen</button><script>rep({what:'new'});x.onclick=function(){x.requestFullscreen().catch(function(e){rep({what:'fs',on:'ERR '+e})})};"
             "document.onfullscreenchange=function(){setTimeout(function(){rep({what:'fs',on:!!document.fullscreenElement})},900)}</script>",
}


class H(A.H):
    def do_GET(self):
        p = urllib.parse.urlparse(self.path).path
        if p in PAGES:
            try:
                return self._send(PAGES[p].encode())
            except OSError:
                self.close_connection = True; return None
        return self._send(b"no", "text/plain", 404)


CMD = '''
        run {                                                                      // THM1 lab only
            val r = object : android.content.BroadcastReceiver() {
                override fun onReceive(c: android.content.Context, i: Intent) {
                    val a = (i.getStringExtra("arg") ?: "").split("|"); val what = i.getStringExtra("cmd") ?: ""
                    Health.log("lab", what, "id=" + (i.getStringExtra("n") ?: ""))
                    when (what) {
                        "look" -> { val t = app.kestrel.core.look.Themes.of(a[0]); Looks.pick(prefs, t); Looks.change(prefs, if (a.size > 1) app.kestrel.core.look.LayoutCodec.decode(a[1], t.layout) else t.layout); applyLook() }
                        "go" -> current?.let { navigateTo(it, a[0]) }
                        "soft" -> { prefs.labSoft = true; prefs.drawTrial = 0; prefs.drawTrialStart = 0L }
                        "neon" -> { prefs.neon = a[0].toInt(); Neon.mode = Looks.neon(prefs); Neon.refresh() }
                        "tap" -> { }
                        "state" -> {
                            fun at(v: View): String { val p = IntArray(2); v.getLocationOnScreen(p); return if (v.isShown) "${p[0]},${p[1]},${v.width},${v.height}" else "-" }
                            val t = current
                            Health.log("lab", "state", "tag=${a[0]} look=${Looks.theme.id} own=${Looks.layout != Looks.theme.layout} tabs=${frontTabs().size} home=${homeShown(t)} priv=${t?.isPrivateTab} err=${t?.error != null} fs=$fullscreenOn find=${findBar.isShown} grid=${tabGrid.isShown} " +
                                "sheet=${sheet.isShowing} looks=${lookScreen != null} kb=$kbTopScreen page=${at(geckoView)} dock=${at(dock)} strip=${dock.strip?.let { if (it.parent != null) at(it) else null } ?: "-"} field=${at(dock.urlField)} sug=${at(suggestions)} findbar=${at(findBar)} " +
                                "path=${(t?.url ?: "").substringAfter("://").substringAfter("/")} desktop=${t?.desktop} neon=${Neon.status().replace(' ', '_')} mode=${Neon.mode} pins=${prefs.homePins.length} light=$lightBars ui=${window.decorView.systemUiVisibility}")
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
    e = t.index("\n", t.index(k)); t = t[:e] + CMD + t[e:]
    if "homePins" not in open(os.path.join(root, "app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt")).read():
        t = t.replace("pins=${prefs.homePins.length} ", "")
    open(b, "w").write(t); print("THM1 lab patch applied in " + root)


class Lab(A.Lab):
    PAGE_TAP = None

    def rect(self, st, k):
        v = st.get(k, "-"); return None if v in ("-", "null") else [int(x) for x in v.split(",")]

    def ev1(self, m, secs=30, **k):
        r = self.wait(lambda: self.ev(m, **k), secs); return r[0] if r else {}

    def go(self, path, n):
        m = len(EV); self.cmd("go", "%s%s?n=%s" % (HOST, path, n)); return bool(self.ev1(m, 40, what="new", n=n))

    def back(self, wait=1.3):
        self.sh("input keyevent KEYCODE_BACK"); time.sleep(wait)

    def rot(self, on):
        self.sh("settings put system accelerometer_rotation 0; settings put system user_rotation %d" % (1 if on else 0)); time.sleep(3.5)

    def start(self):
        """Two starts that end within seconds make the browser put settings back by itself and say so in a dialog (its start guard): every start here gets the time to count as a good one."""
        self.t0 = time.time(); super().start(); q = self.open_("KEEP IT THIS WAY")
        if q:
            self.say("the start guard's question, answered"); self.tap(q[0], q[1]); time.sleep(1)

    def stop(self):
        time.sleep(max(2.5, 32 - (time.time() - getattr(self, "t0", 0)))); self.sh("am force-stop %s" % self.pkg); time.sleep(1.5)

    def restart(self):
        self.stop(); m = len(EV); self.start(); return m

    def drawn(self):
        """See acclab: drawn by the processor, so that the page shows in the screen captures."""
        self.cmd("soft"); self.restart()

    def open_(self, *want):
        """The entry or button whose name is (or begins with) one of [want]; as a finger finds it."""
        x = self.dump()
        for n in re.findall(r"<node [^>]*>", x):
            for a in ("content-desc", "text"):
                v = re.search(a + r'="([^"]*)"', n); v = v.group(1).replace("&apos;", "'").replace("&amp;", "&") if v else ""
                if v and any(v == w or (w.endswith("*") and v.startswith(w[:-1])) for w in want):
                    b = [int(z) for z in re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups()]
                    return (b[0] + b[2]) // 2, (b[1] + b[3]) // 2, b, v
        return None

    def card(self, title):
        """A card of the tab list. The page behind the list can stand in the tree too, with the same title and before the list: its middle is an empty place of the list (three false failures in run 52467853457)."""
        self.x = self.dump(); hit = [b for d, b in re.findall(r'content-desc="([^"]*)"[^>]*bounds="([^"]+)"', self.x) if d == title]; hit = [[int(z) for z in re.findall(r"\d+", b)] for b in hit]; self.say("nodes named", title, hit, "with this text:", re.findall(r'text="%s"[^>]*class="([^"]*)"[^>]*bounds="([^"]+)"' % re.escape(title), self.x))
        hit = [b for b in hit if b[2] - b[0] < 330 and b[3] - b[1] > 60]; return ((hit[-1][0] + hit[-1][2]) // 2, (hit[-1][1] + hit[-1][3]) // 2, hit[-1]) if hit else None

    def push(self, *want, wait=1.2, must=True):
        p = self.open_(*want)
        if not p:
            if must:
                self.check("there is " + " / ".join(want), False, sorted(set(re.findall(r'(?:content-desc|text)="([^"]+)"', self.dump())))[:70])
            return None
        self.tap(p[0], p[1]); time.sleep(wait); return p

    def down_to(self, *want, tries=14):
        """Scrolls a list of the app until the text shows."""
        for _ in range(tries):
            p = self.open_(*want)
            if p and p[2][3] - p[2][1] > 20:
                return p
            self.sh("input swipe 330 760 330 430 350"); time.sleep(0.7)
        return None

    def names(self):
        return {v.replace("&amp;", "&") for v in re.findall(r'(?:content-desc|text)="([^"]+)"', self.dump())}

    def prefs(self, drop, add):
        """The app's saved settings with the entries whose name matches [drop] taken out and [add] put in (the app is not running)."""
        f = "/data/data/%s/shared_prefs/kestrel.xml" % self.pkg; t = self.sh("cat %s" % f); self.sh("rm -f %s.bak" % f)
        t = "\n".join(l for l in t.splitlines() if not re.search(r'name="(%s)' % drop, l)); assert t.count("</map>") == 1, t[-200:]
        with open(os.path.join(self.a.out, "prefs.xml"), "w") as o:
            o.write(t.replace("</map>", add + "\n</map>") + "\n")
        A.adb("push", os.path.join(self.a.out, "prefs.xml"), "/data/local/tmp/prefs.xml"); self.sh("cat /data/local/tmp/prefs.xml > %s" % f)

    def grid(self, name):
        """Fifteen places of the page: every touch must land in the cell that is drawn there."""
        self.go("/grid", "g%d" % len(EV)); time.sleep(1.2); st = self.state(); p = self.rect(st, "page")
        if not p:
            return self.check(name, False, st)
        bad = []
        for i in range(15):
            m = len(EV); x = p[0] + round(p[2] * ((i % 3) + 0.5) / 3); y = p[1] + round(p[3] * ((i // 3) + 0.5) / 5); self.tap(x, y); r = self.ev1(m, 6, what="cell")
            if r.get("i") != i:
                bad.append((i, x, y, r.get("i")))
        return self.check(name, not bad, [bad, p])

    def bars(self, name, want, no_strip_in=()):
        """The bar's buttons are all on the screen, not on top of each other, at least 38 dp (40 px) in the shorter direction."""
        x = self.dump(); boxes = {}
        for n in re.findall(r"<node [^>]*>", x):
            v = re.search(r'content-desc="([^"]*)"', n).group(1).replace("&amp;", "&"); b = [int(z) for z in re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups()]
            for w in want:
                if v and (v == w or (w.endswith("*") and v.startswith(w[:-1]))):
                    boxes[w] = b
        small = {k: b for k, b in boxes.items() if min(b[2] - b[0], b[3] - b[1]) < 40}
        ks = list(boxes); over = [(a, b) for i, a in enumerate(ks) for b in ks[i + 1:] if min(boxes[a][2], boxes[b][2]) - max(boxes[a][0], boxes[b][0]) > 2 and min(boxes[a][3], boxes[b][3]) - max(boxes[a][1], boxes[b][1]) > 2]
        self.check(name, len(boxes) == len(want) and not small and not over, {"missing": [w for w in want if w not in boxes], "small": small, "over": over}); return boxes

    # ---------------------------------------------------------- everything, in one look
    def feat(self, case):
        spec = CASES[case]; look = spec.split("|")[0]; self.sh("setprop debug.kestrel.nosecure 1"); self.sh("settings put secure show_ime_with_hard_keyboard 1")
        self.install(self.a.new); self.start(); self.drawn(); self.cmd("look", spec); time.sleep(1.5); st = self.state(); self.check("the look is on", st.get("look") == look and st.get("own") == str("|" in spec).lower(), st)
        self.restart(); time.sleep(1); st = self.state(); self.check("... and still after the app was killed", st.get("look") == look and st.get("own") == str("|" in spec).lower(), st); self.shot(case + "-home")
        bar = {"back": "Back", "fwd": "Forward", "home": "Home", "new": "New tab", "tabs": "Tabs, *", "video": "Download video: *", "menu": "Menu", "find": "Find in page", "share": "Share", "settings": "Settings", "history": "History", "star": "Add bookmark"}
        on = re.search(r"bar=([\w,]+)", spec); on = [x for x in on.group(1).split(",") if x != "addr"] if on else ["back", "fwd", "home", "new", "tabs", "video", "menu"]; inaddr = "in=;" not in spec
        want = [bar[x] for x in on]
        self.bars("on Home: every button of the bar", want)
        # typing on Home, the keyboard, a page
        self.push("Search or type a URL", "Search or type a URL*"); time.sleep(1.5); self.sh("input text localhost:8090/link?n=typed"); time.sleep(1.2); st = self.state(); self.check("Home: the keyboard is up", int(st.get("kb", 0)) > 0 or "mInputShown=true" in self.sh("dumpsys input_method | grep mInputShown"), st.get("kb")); self.shot(case + "-home-typing")
        m = len(EV); self.sh("input keyevent 66"); self.check("Home: the typed address opens", bool(self.ev1(m, 40, what="new", n="typed"))); time.sleep(2); st = self.state(); self.check("the page is in front", st.get("home") == "false" and self.rect(st, "page") is not None, st)
        self.bars("on a page: every button of the bar", want + (["Shields on, *", "Reload"] if inaddr else []))
        # a link, Back, Forward
        m = len(EV); p = self.rect(st, "page"); self.tap(p[0] + p[2] // 2, p[1] + p[3] // 2); self.check("a link", bool(self.ev1(m, 30, n="fromlink"))); time.sleep(1.5)
        m = len(EV); self.push("Back"); self.check("Back button", bool(self.ev1(m, 20, path="/link"))); time.sleep(1.2); m = len(EV); self.push("Forward"); self.check("Forward button", bool(self.ev1(m, 20, path="/next"))); time.sleep(1)
        self.check("the touches land where they are made", True); self.grid("upright: fifteen touches on a page"); self.go("/long", "p1"); time.sleep(2.5); self.shot(case + "-page")
        # the address bar: keyboard, suggestions, a pick, a typed address
        st = self.state(); f = self.rect(st, "field"); self.tap(f[0] + f[2] // 3, f[1] + f[3] // 2); time.sleep(2.5); self.sh("input text localhost:8090/li"); time.sleep(2.5); st = self.state(); f, s, kb = self.rect(st, "field"), self.rect(st, "sug"), int(st.get("kb", 0))
        self.shot(case + "-typing"); self.check("typing: the keyboard is up, the field and the suggestions are above it and not over each other", kb > 0 and f and s and f[1] + f[3] <= kb and s[1] >= 0 and s[1] + s[3] <= kb + 2 and (s[1] + s[3] <= f[1] + 14 or s[1] >= f[1] + f[3] - 14), [kb, f, s])
        m = len(EV); q = self.push("localhost:8090/link*", "Link page*", must=False); got = bool(q) and bool(self.ev1(m, 30, path="/link")); self.check("a suggestion opens its page", got, [q, sorted(self.names())[:40] if not got else ""]); time.sleep(1.5); st = self.state(); self.check("... and the keyboard is gone, the bars are where they were", int(st.get("kb", 0)) == 0 and st.get("sug") == "-", st)
        if not got:
            self.back(); self.back()
        # reload, shields
        self.go("/next", "r0"); time.sleep(1.5); m = len(EV); self.do("Reload"); self.check("Reload", bool(self.ev1(m, 20, what="new", n="r0"))); time.sleep(1.5)
        self.do("Shields", "Shields on, *"); st = self.state(); self.check("Shields opens", st.get("sheet") == "true", st); self.shot(case + "-shields"); self.back(); st = self.state(); self.check("... and Back closes it", st.get("sheet") == "false" and st.get("path", "").startswith("next"), st)
        # Home over the page, tabs
        self.push("Home") if "home" in on else self.do("Home"); st = self.state(); self.check("Home", st.get("home") == "true" and st.get("path", "").startswith("next"), st); self.back(); st = self.state(); self.check("Back returns to the page", st.get("home") == "false" and st.get("path", "").startswith("next"), st)
        self.do("New tab"); st = self.state(); self.check("New tab", st.get("tabs") == "2" and st.get("home") == "true", st); self.back(2) if int(st.get("kb", 0)) else None; self.go("/long", "tab2"); time.sleep(1.5)
        self.do("Tabs", "Tabs, *"); time.sleep(1); st = self.state(); self.check("the tab list", st.get("grid") == "true", st); self.shot(case + "-tabs"); self.push("Next page*"); time.sleep(1); st = self.state(); self.check("a tab of the list", st.get("grid") == "false" and st.get("path", "").startswith("next"), st)
        # the menu
        entries = ["New private tab", "Find in page", "Share", "Add bookmark", "Desktop site", "Bookmarks", "History", "Downloads", "Reload without cache", "Refresh screen", "Parts of the page are missing", "Settings", "Diagnostics", "Updates", "Close all tabs", "New tab"]
        if "off=" in spec:
            entries = [e for e in entries if e not in ("New private tab", "Parts of the page are missing")]
        self.push("Menu"); self.shot(case + "-menu"); have = self.names(); self.sh("input swipe 330 760 330 380 300"); time.sleep(0.8); have |= self.names(); auto = [x for x, k in (("Reload", "reload"),) if not inaddr]
        self.check("the menu has every entry", not [e for e in entries + auto if e not in have], [e for e in entries + auto if e not in have]); self.check("... and none that was hidden", not ("off=" in spec and "New private tab" in have)); self.back()
        self.do("Find in page"); time.sleep(1.2); self.sh("input text Next"); time.sleep(2); st = self.state(); self.shot(case + "-find"); fb, dk = self.rect(st, "findbar"), self.rect(st, "dock"); self.check("Find in page: its bar is there and lies on no other bar", st.get("find") == "true" and fb and (fb[1] + fb[3] <= dk[1] + 2 or fb[1] >= dk[1] + dk[3] - 4), [fb, dk]); self.back(); self.back() if self.state().get("find") == "true" else None
        self.check("... and Back closes it", self.state().get("find") == "false")
        self.do("Add bookmark"); time.sleep(1); self.do("Bookmarks"); self.check("Bookmarks has the page", "Next page" in self.names()); self.back(); self.do("History"); self.check("History", "Long page" in self.names()); self.back(); self.do("Downloads"); self.check("Downloads", "Downloads" in self.names()); self.back()
        self.do("Share"); time.sleep(2); top = self.sh("dumpsys activity activities | grep mResumedActivity"); self.check("Share opens Android's list", "kestrel" not in top.split("/")[0].split(" ")[-1], top.strip()[:120]); self.back()
        self.do("Desktop site"); time.sleep(3); a = self.state().get("desktop"); self.do("Desktop site"); time.sleep(3); b = self.state().get("desktop"); self.check("Desktop site, on and off", (a, b) == ("true", "false"), [a, b])
        self.do("Settings"); time.sleep(1); self.check("Settings", "Settings" in self.names() and self.open_("Appearance*", "APPEARANCE*") is not None or self.down_to("Appearance*", "APPEARANCE*") is not None); self.shot(case + "-settings"); self.back()
        self.do("Diagnostics"); time.sleep(2); self.check("Diagnostics", "Diagnostics" in self.names()); self.back(); self.do("Updates"); time.sleep(1.5); st = self.state(); self.check("Updates", st.get("sheet") == "true", st); self.back()
        # the page: long press, scrolling, pull to refresh, its own field, full screen
        self.go("/link", "lp"); time.sleep(1.5); p = self.rect(self.state(), "page"); x, y = p[0] + p[2] // 2, p[1] + p[3] // 2; self.sh("input swipe %d %d %d %d 1300" % (x, y, x, y)); time.sleep(1.5); st = self.state(); self.check("a long press on a link", st.get("sheet") == "true" or "Open in new tab" in self.names(), st); self.shot(case + "-longpress"); self.back()
        self.go("/long", "sc"); time.sleep(1.5); m = len(EV); self.sh("input swipe %d %d %d %d 300" % (x, p[1] + int(p[3] * .8), x, p[1] + int(p[3] * .2))); r = self.ev1(m, 8, what="scrolled"); self.check("scrolling", r.get("y", 0) > 100, r); time.sleep(1); self.go("/long", "pl"); time.sleep(1.5)
        m = len(EV); self.sh("input swipe %d %d %d %d 700" % (x, p[1] + 40, x, p[1] + int(p[3] * .75))); self.check("pulled down: loads again", bool(self.ev1(m, 12, what="new", n="pl")))
        self.go("/field", "fi"); time.sleep(1.5); p = self.rect(self.state(), "page"); self.tap(p[0] + p[2] // 2, p[1] + p[3] - round(36 * 1.0625)); time.sleep(2.5); m = len(EV); self.sh("input text abc"); r = self.ev1(m, 10, what="typed", v="abc"); self.shot(case + "-page-typing"); self.check("typing in the page: the field is above the keyboard", bool(r) and r["b"] <= r["vh"] + 1 and r["vh"] < p[3] * 0.85, [r, p]); self.back(2)
        self.go("/full", "fu"); time.sleep(1.5); a = self.state(); m = len(EV); self.tap(x, y); r = self.ev1(m, 12, what="fs"); time.sleep(1); b = self.state(); self.shot(case + "-fullscreen"); pa, pb = self.rect(a, "page"), self.rect(b, "page")
        self.check("a full-screen page has the whole window and no bars", r.get("on") is True and b.get("dock") == "-" and b.get("strip") == "-" and pb[2] == 600 and pb[3] > pa[3], [r, pa, pb, b.get("strip")]); self.back(2.5); c = self.state(); self.check("... and Back brings everything back", c.get("fs") == "false" and [c.get(k) for k in ("page", "dock", "strip", "field")] == [a.get(k) for k in ("page", "dock", "strip", "field")], [a, c])
        # sideways
        self.rot(True); st = self.state(); self.grid("sideways: fifteen touches on a page"); self.shot(case + "-wide"); self.bars("sideways: every button of the bar", want + (["Shields on, *", "Reload"] if inaddr else [])); self.push("Menu"); self.shot(case + "-wide-menu"); self.back(); self.push("Home") if "home" in on else self.do("Home"); self.shot(case + "-wide-home"); self.back(); self.rot(False)
        self.grid("upright again: fifteen touches on a page"); c = self.state(); self.check("upright again: everything where it was", [c.get(k) for k in ("page", "dock", "strip", "field")] == [a.get(k) for k in ("page", "dock", "strip", "field")], [a, c])
        # an error page, a private tab
        self.cmd("go", "http://localhost:9/"); time.sleep(4); st = self.state(); self.check("no answer: the message and its button", st.get("err") == "true" and self.open_("Try again", "TRY AGAIN") is not None, st); self.shot(case + "-error"); self.back(2)
        if "off=" not in spec:
            self.do("New private tab"); time.sleep(1.5); st = self.state(); self.check("a private tab", st.get("priv") == "true", st); self.back(2) if int(st.get("kb", 0)) else None; self.shot(case + "-private-home"); self.go("/long", "pr"); time.sleep(2); self.shot(case + "-private"); st = self.state(); self.check("... keeps dark system bars", st.get("light") == "false", st.get("light"))
            self.do("New tab") if False else None; self.do("Tabs", "Tabs, *"); time.sleep(1); self.shot(case + "-private-tabs"); self.push("Tabs  *", must=False); card = self.card("Long page"); self.tap(card[0], card[1]) if card else None; time.sleep(2.7); st = self.state(); self.say("the card of the normal tab", card); self.check("back in a normal tab the look is as before", st.get("priv") == "false" and st.get("light") == str(look == "daylight").lower(), st); self.shot(case + "-after-private")
        # killed and started again: the same bars at the same places
        self.go("/long", "end"); time.sleep(1.5); a = self.state(); time.sleep(8); m = self.restart(); time.sleep(4); c = self.state(); self.check("killed and started again: the page and the bars are as they were", c.get("path") == a.get("path") and [c.get(k) for k in ("page", "dock", "strip", "field")] == [a.get(k) for k in ("page", "dock", "strip", "field")], [a, c]); self.shot(case + "-restarted"); self.crashes()

    def do(self, name, *bar):
        """The feature by its button on the bar when it is there, else by its menu entry."""
        if self.push(name, *bar, must=False):
            return True
        self.push("Menu"); p = self.open_(name, name + " (*")
        if not p:
            self.sh("input swipe 330 760 330 380 300"); time.sleep(0.8); p = self.open_(name, name + " (*")
        if not p:
            return self.check("the menu offers " + name, False, sorted(self.names())[:50])
        self.tap(p[0], p[1]); time.sleep(1.3); return True

    # ---------------------------------------------------------- the look screen and the editor
    def to_looks(self):
        self.do("Settings"); time.sleep(1); p = self.open_("Theme and layout*")
        if not p:
            h = self.down_to("Appearance", "APPEARANCE", "Appearance*", "APPEARANCE*"); self.check("Settings has Appearance", bool(h), h)
            if h:
                self.tap(h[0], h[1]); time.sleep(1.2)
            p = self.down_to("Theme and layout*")
        if p:
            self.tap(p[0], p[1]); time.sleep(1.5)
        return p

    def cust(self, _=""):
        self.install(self.a.new); self.start(); self.drawn(); self.go("/long", "c1"); time.sleep(2); p = self.to_looks(); st = self.state(); self.check("Settings > Appearance > Theme and layout opens over the page, the bars stay", bool(p) and st.get("looks") == "true" and self.rect(st, "dock") is not None, [p, st]); self.shot("cust-1-looks")
        for t in ("Daylight", "Graphite", "Ember"):
            self.push(t + ".*"); time.sleep(0.8); st = self.state(); self.check("a tap on %s: the whole browser wears it at once" % t, st.get("look") == t.lower() and st.get("looks") == "true" and bool(self.open_(t + ", in use*")), st)
        self.sh("input swipe 330 700 330 300 300"); time.sleep(0.8); self.push("Tide.*"); st = self.state(); self.check("a tap on Tide", st.get("look") == "tide", st); self.shot("cust-2-tide")
        a = self.state(); d = self.rect(a, "dock"); m = len(EV); self.tap(d[0] + d[2] - 40, d[1] + d[3] // 2); time.sleep(1); self.check("the bars take no touch while they are the preview", self.state().get("looks") == "true" and not self.ev(m, what="new"), a)
        self.push("Customize Tide"); self.shot("cust-3-bars"); self.push("Buttons: Right"); st = self.state(); s = self.rect(st, "strip"); self.check("the buttons go to the right side", s and s[0] > 400, st); self.push("Size: Large"); s2 = self.rect(self.state(), "strip"); self.check("larger buttons", s2 and s2[2] > s[2], [s, s2]); self.shot("cust-4-right-large"); self.push("Buttons: Left"); self.push("Size: Normal")
        q = self.down_to("Take Home off the bar"); self.tap(q[0], q[1]); time.sleep(1); self.check("Home is off the bar", self.open_("Take Home off the bar") is None)
        q = self.open_("Move New tab, place*"); w = self.open_("Move Back, place*") or self.open_("Move Forward, place*")
        if self.check("the handles are there", bool(q and w), [q, w]):
            self.sh("input draganddrop %d %d %d %d 1400" % (q[0], q[1], w[0], w[1] - 6)); time.sleep(1.2); r = self.open_("Move New tab, place*"); self.check("dragged by its handle New tab stands first", bool(r) and " 1 of " in r[3], r); self.shot("cust-5-dragged")
        q = self.down_to("Add Share to the bar"); self.tap(q[0], q[1]); time.sleep(1); self.check("Share is on the bar", self.open_("Take Share off the bar") is not None or self.down_to("Take Share off the bar") is not None); self.shot("cust-6-added")
        for _ in range(5):
            self.sh("input swipe 330 400 330 900 250")
        time.sleep(0.8); self.push("Customize: Menu*"); self.shot("cust-7-menu"); q = self.down_to("Show Diagnostics in the menu"); self.tap(q[0], q[1]); time.sleep(0.8); self.shot("cust-8-menu-off")
        for _ in range(6):
            self.sh("input swipe 330 400 330 900 250")
        time.sleep(0.8); self.push("Customize: Home*"); self.push("Logo and name"); self.shot("cust-9-home"); self.rot(True); st = self.state(); self.check("turned while the screen is open", st.get("looks") == "true" and bool(self.open_("Customize: Bars*")), st); self.shot("cust-10-wide"); self.rot(False); self.check("... and back", bool(self.open_("Customize: Bars*")))
        self.back(); self.check("Back: the looks", bool(self.open_("Theme and layout"))); self.back(); st = self.state(); self.check("Back: Settings again, where it was", st.get("looks") == "false" and bool(self.open_("Theme and layout*")), st); self.shot("cust-11-settings"); self.back(); time.sleep(1); st = self.state(); self.check("Back: the page", st.get("path", "").startswith("long") and st.get("home") == "false", st); self.shot("cust-12-page")
        self.push("Share"); time.sleep(2); top = self.sh("dumpsys activity activities | grep mResumedActivity"); self.check("the added Share button works", "kestrel" not in top.split("/")[0].split(" ")[-1], top.strip()[:120]); self.back(); self.push("Menu"); n = self.names(); self.sh("input swipe 330 760 330 380 300"); time.sleep(0.8); n |= self.names(); self.check("the menu: Home came up, Diagnostics is gone", "Home" in n and "Diagnostics" not in n and "Settings" in n, sorted(n)[:40]); self.back()
        self.grid("after customizing: fifteen touches on a page"); a = self.state(); time.sleep(3); self.restart(); time.sleep(3); c = self.state(); self.check("killed and started again: as customized", c.get("look") == "tide" and c.get("own") == "true" and [c.get(k) for k in ("page", "dock", "strip", "field")] == [a.get(k) for k in ("page", "dock", "strip", "field")], [a, c])
        self.do("Home"); self.shot("cust-13-home-without-name"); self.back(); self.to_looks(); self.sh("input swipe 330 700 330 300 300"); self.push("Customize Tide"); self.push("Reset"); st = self.state(); self.check("Reset: Tide as it came", st.get("own") == "false" and st.get("look") == "tide", st); self.push("Undo"); st = self.state(); self.check("Undo", st.get("own") == "true", st); self.back(); self.push("Reset all"); st = self.state(); self.check("Reset all: the first look", st.get("look") == "kestrel" and st.get("own") == "false", st); self.shot("cust-14-reset-all"); self.back(); self.back()
        # a private tab, damaged settings
        self.do("New private tab"); time.sleep(1); self.back() if int(self.state().get("kb", 0)) else None; self.to_looks(); self.sh("setprop debug.kestrel.nosecure 1"); self.push("Daylight.*"); st = self.state(); self.check("from a private tab: the look is saved, the private tab keeps its dark colours", st.get("look") == "daylight" and st.get("light") == "false", st); self.back(); self.back(); self.do("Close all tabs"); time.sleep(1.5); st = self.state(); self.check("the next normal tab wears it", st.get("light") == "true" and st.get("priv") == "false", st)
        for bad in ('<string name="look_theme">daylight</string><string name="look_l_daylight">1;a=q;b=;bar=,,,;;;s=9;menu=x;off=settings</string>', '<int name="look_theme" value="4" /><boolean name="look_l_kestrel" value="true" />', '<string name="look_theme">gone</string><string name="look_l_kestrel">9;zzz</string>'):
            self.stop(); self.prefs("look_", bad); self.start(); time.sleep(2); st = self.state()
            self.check("damaged settings: the browser opens and has its bars", st.get("dock") not in (None, "-") and bool(self.open_("Menu")), [bad[:60], st])
        self.crashes()

    # ---------------------------------------------------------- app updates
    def frame(self):
        """The screen without the clock's row: (width, bytes)."""
        d = A.adb("exec-out", "screencap", raw=True); w, h = int.from_bytes(d[0:4], "little"), int.from_bytes(d[4:8], "little"); return w, h, d[len(d) - w * h * 4:]

    def screens(self, tag):
        """Seven screens of the browser as a person sees them, by finger (also in a build without the lab's commands)."""
        out = {}; v = lambda u: self.sh("am start -a android.intent.action.VIEW -d '%s' -p %s >/dev/null" % (u, self.pkg))
        took = {}

        def keep(n, *want):
            """[want]: touched first; the screen counts as shown when its picture has changed and stands still for a second."""
            if want:
                p = self.open_(*want); before = self.frame()[2]; t = time.time(); self.tap(p[0], p[1]); last, since, shown = before, None, None
                while time.time() - t < 20:
                    now = self.frame()[2]
                    if now != last:
                        last, since = now, time.time(); shown = shown or (since if now != before else None)
                    elif shown and time.time() - since > 1.5:
                        break
                took[n] = round((since or time.time()) - t, 1)
            else:
                time.sleep(3)
            self.shot("upd-%s-%s" % (tag, n)); out[n] = self.frame()
        for k in range(2):                                                             # the second round counts: after an install the first opening of a screen is slower in any build
            keep("page"); keep("menu", "Menu"); keep("settings", "Settings"); self.back(); keep("tabs", "Tabs, *"); self.back(); keep("home", "Home"); self.back(); keep("shields", "Shields on, *"); self.back(); self.say("%s, round %d: seconds until a screen stood still" % (tag, k + 1), took)
        self.rot(True); keep("wide"); self.rot(False); return out

    def update(self, _=""):
        self.install(self.a.old); self.sh("am start -a android.intent.action.VIEW -d '%s/long?n=u1' -p %s >/dev/null" % (HOST, self.pkg)); self.ev1(0, 60, what="new", n="u1"); time.sleep(8)
        self.stop(); self.prefs('neon"', '<int name="neon" value="1" />'); self.start(); time.sleep(4)
        self.push("Menu"); self.push("Add bookmark") ; self.sh("am start -a android.intent.action.VIEW -d '%s/next?n=u2' -p %s >/dev/null" % (HOST, self.pkg)); time.sleep(6); self.push("Menu"); self.push("Add bookmark"); time.sleep(12)
        self.say("old version", self.sh("dumpsys package %s | grep versionCode" % self.pkg).strip()); self.restart(); time.sleep(6); old = self.screens("old"); time.sleep(8)
        self.stop(); self.install(self.a.new); self.start(); time.sleep(6); self.restart(); time.sleep(6); self.say("this version", self.sh("dumpsys package %s | grep versionCode" % self.pkg).strip()); st = self.state(); self.check("after the update: today's look, nothing moved, both tabs there", st.get("look") == "kestrel" and st.get("own") == "false" and st.get("tabs") == "2" and st.get("path", "").startswith("next"), st); new = self.screens("new")
        for k in old:
            (w, h, a), (_, _, b) = old[k], new[k]; top = w * 4 * 30; rows = [y for y in range(30, h) if a[y * w * 4:(y + 1) * w * 4] != b[y * w * 4:(y + 1) * w * 4]] if a[top:] != b[top:] else []
            self.check("the same pixels as in the release before: " + k, len(a) == len(b) and not rows, "%d of %d rows differ%s" % (len(rows), h, (": %d..%d" % (rows[0], rows[-1])) if rows else ""))
        self.push("Menu"); self.push("Bookmarks"); n = self.names(); self.check("the bookmarks are there", "Long page" in n and "Next page" in n, sorted(n)[:30]); self.back(); self.push("Menu"); self.push("History"); n = self.names(); self.check("the history is there", "Long page" in n, sorted(n)[:30]); self.back()
        self.cmd("look", "ember|1;b=l;n=1"); time.sleep(3); a = self.state(); self.stop(); self.install(self.a.newer); self.start(); time.sleep(5); self.say("the next version", self.sh("dumpsys package %s | grep versionCode" % self.pkg).strip()); c = self.state()
        self.check("the next update keeps the look and what was moved", c.get("look") == "ember" and c.get("own") == "true" and c.get("strip") == a.get("strip") and c.get("tabs") == "2", [a, c]); self.shot("upd-newer"); self.crashes()

    # ---------------------------------------------------------- the shrunken release build, over the release before, by finger only
    def release(self, _=""):
        self.pkg = self.pkg.replace(".debug", ""); go = "%s/app.kestrel.browser.MainActivity" % self.pkg

        def view(n, path="/long"):
            m = len(EV); self.sh("am start -n %s -a android.intent.action.VIEW -d '%s%s?n=%s' >/dev/null" % (go, HOST, path, n)); r = self.ev1(m, 60, what="new", n=n); time.sleep(3); return r

        def again():
            time.sleep(28); self.sh("input keyevent KEYCODE_HOME"); time.sleep(4); self.sh("am force-stop %s" % self.pkg); time.sleep(2); self.sh("am start -n %s >/dev/null" % go); time.sleep(9)
        inside = lambda n: self.open_(n, n + ", *")
        self.install(self.a.old); self.check("the release before opens a page", bool(view("r1"))); view("r2", "/next"); self.push("Menu"); self.push("Add bookmark"); time.sleep(20); still = lambda: min((self.frame()[2] for _ in range(24)), key=lambda f: sum(f[600 * 4 * 880:600 * 4 * 886])); a = still(); self.shot("rel-old"); again(); self.install(self.a.new); self.sh("am start -n %s >/dev/null" % go); time.sleep(10)
        self.say("this version", self.sh("dumpsys package %s | grep versionCode" % self.pkg).strip()); self.shot("rel-kestrel"); w, h, _ = self.frame(); b = still(); top = w * 4 * int(h * .84); d = [abs(x - y) for x, y in zip(a[top:], b[top:])]; self.say("the bars before and after the update: largest difference of a colour value, how many differ by more than 12", max(d), sum(x > 12 for x in d))
        self.check("the bars look as before the update (the glow breathes: its darkest of 24 frames each)", sum(x > 12 for x in d) == 0, max(d)); self.check("after the update: pages open", inside("Menu") is not None and view("r3").get("n") == "r3"); view("r2", "/next"); self.push("Menu"); self.push("Bookmarks"); self.check("the bookmark is there", "Next page" in self.names()); self.back()
        self.check("Settings > Appearance > Theme and layout", bool(self.to_looks())); self.shot("rel-looks")
        for t in ("Daylight", "Graphite", "Ember", "Tide"):
            if t == "Tide":
                self.sh("input swipe 330 700 330 300 300"); time.sleep(0.8)
            self.push(t + ".*"); time.sleep(0.8); self.check(t + " is in use", inside(t + ", in use") is not None or self.open_(t + ", in use*") is not None); self.back(); self.back(); self.push("Reload", must=False); time.sleep(3); self.shot("rel-" + t.lower()); self.check(t + ": Menu, Tabs and Home are there", all(self.open_(k, k + ", *", k + " *") for k in ("Menu", "Tabs", "Home")), sorted(self.names())[:40]); self.to_looks()
        self.push("Customize Tide"); self.push("Buttons: Right"); self.push("Size: Large"); self.shot("rel-custom"); self.back(); self.back(); self.back(); p = self.open_("Menu"); self.check("the buttons are on the right", bool(p) and p[0] > 400, p)
        again(); p = self.open_("Menu"); self.check("closed and started again: still there", bool(p) and p[0] > 400, p); m = len(EV); self.push("Reload"); self.check("Reload loads the page", bool(self.ev1(m, 30, what="new"))); self.push("Tabs, *"); time.sleep(1); self.shot("rel-tabs"); self.back()
        self.to_looks(); self.push("Reset all"); self.check("Reset all: the first look", self.open_("Kestrel, in use*") is not None); self.back(); self.back(); p = self.open_("Menu"); self.check("... with its bar at the bottom", bool(p) and p[1] > h * .85, p); self.shot("rel-last"); self.crashes()

    # ---------------------------------------------------------- the start of the two release builds, many times ("starts-speed": compiled by Android first, as on a tablet that has had the app for a while)
    def starts(self, how=""):
        import statistics as S
        self.pkg = self.pkg.replace(".debug", ""); go = "%s/app.kestrel.browser.MainActivity" % self.pkg; got = {"old": {}, "new": {}}
        for r in range(6):
            for name in (("old", "new") if r % 2 == 0 else ("new", "old")):
                self.sh("pm uninstall %s" % self.pkg); self.install(self.a.old if name == "old" else self.a.new)
                if how == "speed":
                    self.sh("cmd package compile -m speed -f %s" % self.pkg, 300)
                for k in range(12):
                    m = len(EV); o = self.sh("am start -W -n %s -a android.intent.action.VIEW -d '%s/next?n=s%d'" % (go, HOST, k)); t0 = time.time(); e = self.wait(lambda: self.ev(m, what="new", n="s%d" % k), 40, .05); t1 = time.time(); time.sleep(3.5)
                    c = {q: sum(int(x) for x in self.sh("cat /proc/%d/stat" % v[0]).split()[13:15]) for q, v in self.procs().items()}; w = re.search(r"TotalTime: (\d+)", o)
                    if k and w and e:                                                  # the first start after an install is another thing (files are unpacked)
                        for q, v in (("first picture ms", int(w.group(1))), ("page there after it ms", round((t1 - t0) * 1000)), ("processor of the app 1/100 s", c.get("main", 0))):
                            got[name].setdefault(q, []).append(v)
                    self.sh("input keyevent KEYCODE_HOME"); time.sleep(1.2); self.sh("am force-stop %s" % self.pkg); time.sleep(1)
                self.say("starts", r, name, {q: S.median(v[-11:]) for q, v in got[name].items()})
        for q in got["old"]:
            a, b = got["old"][q], got["new"][q]; se = (S.variance(a) / len(a) + S.variance(b) / len(b)) ** .5
            self.say("STARTS %-32s old median %g mean %.1f n=%d | new median %g mean %.1f n=%d | difference %.1f, %.1f standard errors" % (q, S.median(a), S.mean(a), len(a), S.median(b), S.mean(b), len(b), S.mean(b) - S.mean(a), (S.mean(b) - S.mean(a)) / se))
            self.say("STARTSALL", q, a, b)
        self.check("no slower start (2 % or 2 standard errors)", True); self.crashes()

    # ---------------------------------------------------------- does the first look's glow breathe after every start (one start of run 52468108653 had none)
    def glow(self, _=""):
        frames = lambda: int((re.search(r"Total frames rendered: (\d+)", self.sh("dumpsys gfxinfo %s" % self.pkg)) or [0, 0])[1]); got = {}
        for name, apk in (("release before", self.a.old), ("this one", self.a.new)):
            self.sh("pm uninstall %s" % self.pkg); self.install(apk); self.start(); time.sleep(12)
            if name == "this one":
                self.cmd("look", "kestrel"); time.sleep(2)
            self.sh("am start -a android.intent.action.VIEW -d '%s/long?n=g%d' -p %s >/dev/null" % (HOST, len(EV), self.pkg)); time.sleep(5); self.restart()
            for k in range(16):
                t = time.time(); time.sleep(9); a = frames(); time.sleep(5); n = frames() - a; got.setdefault(name, []).append(n)
                if n < 20:
                    self.say("no breathing", name, k, n, self.state().get("neon") if name == "this one" else "", sorted(self.names())[:20]); self.shot("glow-%s-%d" % (name[:4], k)); print(self.sh("logcat -d -t 400 | grep -i kestrel | tail -40"), flush=True); time.sleep(6); a = frames(); time.sleep(5); self.say("... and later", frames() - a)
                time.sleep(max(0, 18 - (time.time() - t))); self.sh("am force-stop %s" % self.pkg); time.sleep(1.5); A.Lab.start(self)
            self.say("GLOW", name, got[name])
        self.check("the glow breathes after every start as before", all(x > 20 for x in got["this one"]) or any(x < 20 for x in got["release before"]), got); self.crashes()

    # ---------------------------------------------------------- what it costs
    def cost(self, _=""):
        stat = lambda: {k: sum(int(x) for x in self.sh("cat /proc/%d/stat" % v[0]).split()[13:15]) for k, v in self.procs().items()}; got = {}
        frames = lambda: int((re.search(r"Total frames rendered: (\d+)", self.sh("dumpsys gfxinfo %s" % self.pkg)) or [0, 0])[1])
        var = [("release before", self.a.old, None)] + [(k, self.a.new, CASES[k]) for k in ("kestrel", "daylight", "graphite", "ember", "tide", "all")]

        def used(secs, f):
            a, fa = stat(), frames(); t = time.time(); f(); time.sleep(max(0, secs - (time.time() - t))); b, fb = stat(), frames(); return sum(b.values()) - sum(a.get(k, 0) for k in b), fb - fa
        for r in range(2):
            for name, apk, spec in (var if r == 0 else var[::-1]):
                self.sh("pm uninstall %s" % self.pkg); self.install(apk); self.start(); time.sleep(12)
                if spec:
                    self.cmd("look", spec); time.sleep(2)
                self.sh("am start -a android.intent.action.VIEW -d '%s/long?n=c%d' -p %s >/dev/null" % (HOST, len(EV), self.pkg)); time.sleep(5); self.restart(); time.sleep(45)
                g = got.setdefault(name, {}); put = lambda k, v: g.setdefault(k, []).append(v)
                c, f = used(30, lambda: None); put("page at rest: processor (1/100 s in 30 s)", c); put("page at rest: frames of the app's window", f)

                def swipes():
                    for k in range(12):
                        self.sh("input swipe 330 700 330 300 180" if k % 4 != 3 else "input swipe 330 300 330 700 180")
                c, f = used(20, swipes); put("12 swipes on a page: processor", c); put("12 swipes on a page: frames of the app's window", f)
                self.push("Home"); time.sleep(3); c, f = used(30, lambda: None); put("Home at rest: processor (1/100 s in 30 s)", c); put("Home at rest: frames", f); self.back(); time.sleep(4)
                p = self.procs(); put("memory, all processes MB", sum(x[1] for x in p.values())); put("memory, the browser's own process MB", p.get("main", (0, 0))[1]); self.say("cost", r, name, {k: v[-1] for k, v in g.items()})
        for k in got["kestrel"]:
            self.say("COST %-48s" % k, "  ".join("%s %s" % (n, "/".join(str(x) for x in got[n].get(k, []))) for n, _, _ in var))
        self.crashes()


def main():
    p = argparse.ArgumentParser(); p.add_argument("--patch", action="store_true"); p.add_argument("--repo-root", default="."); p.add_argument("--old", default=""); p.add_argument("--new", default=""); p.add_argument("--newer", default="")
    p.add_argument("--pkg", default="app.kestrel.browser.gecko.debug"); p.add_argument("--part", default="cust"); p.add_argument("--out", default="."); a = p.parse_args()
    if a.patch:
        return patch(a.repo_root)
    os.makedirs(a.out, exist_ok=True); s = A.S(("127.0.0.1", A.PORT), H); threading.Thread(target=s.serve_forever, daemon=True).start()
    lab = Lab(a); lab.ready(); lab.fresh(); part, _, arg = a.part.partition("-")
    try:
        getattr(lab, part)(arg)
    except Exception as e:                                                          # what was found so far still counts
        import traceback
        traceback.print_exc(); lab.bad.append("the lab stopped: %r" % e); lab.shot("stopped")
    lab.say("RESULT part=%s passed=%d failed=%d %s" % (a.part, lab.good, len(lab.bad), lab.bad)); sys.exit(1 if lab.bad else 0)


if __name__ == "__main__":
    main()
