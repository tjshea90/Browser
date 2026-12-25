#!/usr/bin/env python3
"""SND2 (owner 2026-12-25): "remove all sound notifications". Does an app that ALREADY has the sounding notification channels go silent with the update, on a real Android 10, and does every notice still show?

  python3 -I tools/emu/snd2lab.py --patch --repo-root DIR          on the runner, before a debug APK is built: a debug command posts each notice of the app through the app's own code
  python3 -u -I tools/emu/snd2lab.py --old A.apk --new B.apk --pkg app.kestrel.browser.gecko.debug

Four rounds: (1) the old build posts every notice (the control: Android must play a sound), (2) the new build is installed OVER it and posts the same, (3) the same upgrade after the person switched one channel off and
changed the other one in Android's own settings screen, (4) a fresh install of the new build. What Android did is read from its own records: the event log line notification_alert (buzz, beep, blink), the
pop-up line sysui_heads_up_status and `dumpsys notification` (which notices are shown, each channel's importance and sound). Printed between "==SND2" markers.
"""
import argparse, http.server, os, re, socketserver, subprocess, sys, threading, time

PORT = 8090
NOTICES = ["done", "failed", "paused", "ready", "confirm", "installed", "available", "updfailed", "nospace"]      # the six that sounded first
SOUNDED = 6
IDS = {"paused": 4712, "ready": 4715, "confirm": 4715, "installed": 4714, "available": 4715, "updfailed": 4715, "nospace": 4715, "done": 14001, "failed": 14002}

CMD = '''            "notice" -> { val arg = i.getStringExtra("kestrel_arg") ?: ""; i.removeExtra("kestrel_arg"); Io.main.post {   // SND2 lab only
                fun v(id: Long, s: app.kestrel.core.download.DlState) = app.kestrel.core.download.DownloadView(id, s, app.kestrel.core.download.Reason.NONE, 0, "lab.bin", null, "h", 1, 1, 0, -1, 0, false, null, 0, 0, emptyList())
                val o = app.kestrel.core.update.UpdateOffer("kestrel-g-v9.9.9", "9.9.9", 9999L, "a.apk", "https://example.invalid/a.apk", 100L, null, "", "")
                val n = app.kestrel.browser.download.Notifier; val u = app.kestrel.browser.update.UpdateNotifier
                when (arg) {
                    "done" -> n.finished(this, v(9001, app.kestrel.core.download.DlState.COMPLETED)); "failed" -> n.finished(this, v(9002, app.kestrel.core.download.DlState.FAILED)); "paused" -> n.timeLimit(this)
                    "ready" -> u.ready(this, o); "confirm" -> u.confirm(this, Intent("lab")); "installed" -> u.installed(this, "9.9.9"); "available" -> u.available(this, o)
                    "updfailed" -> u.failed(this, "lab"); "nospace" -> u.needsSpace(this, 5L)
                    "clear" -> getSystemService(android.app.NotificationManager::class.java)?.cancelAll()
                    "cost" -> { val t = System.nanoTime(); for (k in 0 until 200) { n.channels(this); u.channels(this) }; Health.log("lab", "notice-cost", "us=${(System.nanoTime() - t) / 200_000L}") }
                }
                Health.log("lab", "notice", arg) } }
'''


def patch(root):
    b = os.path.join(root, "geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt"); t = open(b).read()
    old = '            "closetabs" -> Io.main.post {'
    assert t.count(old) == 1, "the closetabs line moved"
    open(b, "w").write(t.replace(old, CMD + old)); print("SND2 lab patch applied in " + root)


class H(http.server.BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def do_GET(self):
        d = b"k" * 65536 if self.path.startswith("/dl/") else b"<!doctype html><title>SND2</title><h1>SND2</h1>"
        self.send_response(200); self.send_header("Content-Length", str(len(d)))
        if self.path.startswith("/dl/"):
            self.send_header("Content-Type", "application/octet-stream"); self.send_header("Content-Disposition", "attachment")
        else:
            self.send_header("Content-Type", "text/html")
        self.end_headers(); self.wfile.write(d)


class S(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True


def adb(*a, t=180):
    try:
        r = subprocess.run(["adb", *a], capture_output=True, timeout=t); return (r.stdout + r.stderr).decode("utf-8", "replace")
    except subprocess.TimeoutExpired:
        return "TIMEOUT"


class Lab:
    def __init__(self, pkg):
        self.pkg, self.bad, self.good = pkg, [], 0

    def sh(self, c, t=60):
        return adb("shell", c, t=t)

    def check(self, ok, what, more=""):
        if ok:
            self.good += 1
        else:
            self.bad.append(what)
        print("==SND2   %s %s%s" % ("ok  " if ok else "FAIL", what, "  [%s]" % more if more else ""), flush=True)

    def start(self):
        self.sh("am start -W -a android.intent.action.VIEW -d http://127.0.0.1:%d/ -p %s" % (PORT, self.pkg)); time.sleep(12)

    def debug(self, what, arg=""):
        self.sh("am start -n %s/app.kestrel.browser.MainActivity --es kestrel_debug %s --es kestrel_arg '%s'" % (self.pkg, what, arg))

    def channels(self):
        """{id: (importance, sound or None, deleted, changed by the person)} of the app, from Android's own list."""
        out, mine, res = self.sh("dumpsys notification --noredact", 60), False, {}
        for ln in out.splitlines():
            if "AppSettings:" in ln:
                mine = "AppSettings: %s " % self.pkg in ln
            m = re.search(r"NotificationChannel\{mId='([^']+)'", ln)
            if m and mine and "NotificationRecord" not in ln:
                g = lambda k: (re.search(k + r"=([^,}]*)", ln) or [None, "?"])[1]
                snd = g("mSound"); res[m.group(1)] = (int(g("mImportance")), None if snd == "null" else snd, g("mDeleted") == "true", int(g("mUserLockedFields") or "0", 16))
        return res

    def shown(self):
        """{notification number: importance} of the notices of the app that are on the tablet now."""
        out = self.sh("dumpsys notification --noredact", 60)
        return {int(a): int(b) for a, b in re.findall(r"NotificationRecord\(\S+ pkg=%s user=\S+ id=(\d+) tag=\S+ importance=(-?\d+)" % re.escape(self.pkg), out)}

    def events(self):
        """[(number, buzz, beep)] and the set of numbers that popped up, since the last clear."""
        out = adb("logcat", "-b", "events", "-d", "-v", "brief"); al, up = [], set()
        for ln in out.splitlines():
            m = re.search(r"notification_alert\s*\(\s*\d+\): \[\d+\|%s\|(\d+)\|[^,]*,(\d),(\d)" % re.escape(self.pkg), ln)
            if m:
                al.append((int(m.group(1)), int(m.group(2)), int(m.group(3))))
            m = re.search(r"sysui_heads_up_status\s*\(\s*\d+\): \[\d+\|%s\|(\d+)\|[^,]*,1" % re.escape(self.pkg), ln)
            if m:
                up.add(int(m.group(1)))
        return al, up

    def post(self, name):
        self.debug("notice", "clear"); time.sleep(0.8); adb("logcat", "-b", "events", "-c"); self.debug("notice", name); time.sleep(2.6)      # Android plays at most one sound a second for one app
        if not getattr(self, "raw", 0):
            self.raw = 1; print("==SND2 raw events of the first notice: " + " || ".join(x for x in adb("logcat", "-b", "events", "-d", "-v", "brief").splitlines() if re.search("notif|heads", x))[:900], flush=True)
        al, up = self.events(); n = IDS[name]; imp = self.shown().get(n)
        return {"shown": imp is not None, "importance": imp, "beep": any(a[0] == n and a[2] for a in al), "buzz": any(a[0] == n and a[1] for a in al), "popup": n in up}

    def all_notices(self, tag):
        res = {}
        for k in NOTICES:
            res[k] = self.post(k); r = res[k]
            print("==SND2 %-22s %-10s shown=%s importance=%s sound=%s vibration=%s pop-up=%s" % (tag, k, r["shown"], r["importance"], r["beep"], r["buzz"], r["popup"]), flush=True)
        return res

    def download(self, tag):
        """A real file through the whole app: page address -> question -> download service -> "Download complete"."""
        before = set(self.shown()); adb("logcat", "-b", "events", "-c")
        self.sh("am start -a android.intent.action.VIEW -d http://127.0.0.1:%d/dl/snd2-%d.bin -p %s" % (PORT, int(time.time()), self.pkg)); time.sleep(5); self.debug("answer", "yes")
        n = None
        for _ in range(20):
            time.sleep(1); new = [k for k in self.shown() if k >= 5000 and k not in before and k not in (14001, 14002)]
            if new:
                n = new[0]; break
        time.sleep(1); al, _ = self.events(); beep = any(a[2] for a in al if a[0] == n)
        print("==SND2 %-22s a real download: notice %s, sound=%s" % (tag, "shown" if n else "NOT shown", beep), flush=True)
        return n is not None, beep

    def cost(self, tag):
        adb("logcat", "-c"); self.debug("notice", "cost"); time.sleep(6)
        m = re.search(r"notice-cost us=(\d+)", adb("logcat", "-d", "-v", "raw")); print("==SND2 %-22s making sure the channels exist, once for each notice: %s us" % (tag, m.group(1) if m else "?"), flush=True)

    def say(self, tag):
        for k, v in sorted(self.channels().items()):
            print("==SND2 %-22s channel %-20s importance %s sound %s%s%s" % (tag, k, v[0], v[1], " DELETED" if v[2] else "", " changed by the person (%d)" % v[3] if v[3] else ""), flush=True)

    def settings_switch(self, channel, taps):
        """Android's own settings page of one channel: press its On/Off switch `taps` times, as the person would."""
        self.sh("am force-stop com.android.settings"); time.sleep(1)
        self.sh("am start -f 0x10008000 -a android.settings.CHANNEL_NOTIFICATION_SETTINGS --es android.provider.extra.APP_PACKAGE %s --es android.provider.extra.CHANNEL_ID %s" % (self.pkg, channel)); time.sleep(4)
        for _ in range(taps):
            self.sh("uiautomator dump /sdcard/u.xml", 40); x = self.sh("cat /sdcard/u.xml", 20)
            m = re.search(r'resource-id="(?:com\.android\.settings:id/switch_widget|com\.android\.settings:id/switch_bar|android:id/switch_widget)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
            if not m:
                print("==SND2 no switch on the settings page: " + " | ".join(re.findall(r'text="([^"]+)"', x))[:300]); return False
            a = [int(v) for v in m.groups()]; self.sh("input tap %d %d" % ((a[0] + a[2]) // 2, (a[1] + a[3]) // 2)); time.sleep(2)
        self.sh("input keyevent KEYCODE_HOME"); time.sleep(1); return True

    def install(self, apk):
        out = adb("install", "-r", "-t", apk, t=300); assert "Success" in out, out[-300:]


def main():
    p = argparse.ArgumentParser(); p.add_argument("--patch", action="store_true"); p.add_argument("--repo-root", default="."); p.add_argument("--old"); p.add_argument("--new"); p.add_argument("--pkg", default="app.kestrel.browser.gecko.debug"); a = p.parse_args()
    if a.patch:
        patch(os.path.abspath(a.repo_root)); return 0
    threading.Thread(target=S(("0.0.0.0", PORT), H).serve_forever, daemon=True).start()
    adb("root"); time.sleep(3); adb("wait-for-device"); adb("reverse", "tcp:%d" % PORT, "tcp:%d" % PORT)
    lab = Lab(a.pkg); lab.sh("svc power stayon true"); lab.sh("input keyevent KEYCODE_WAKEUP"); lab.sh("wm dismiss-keyguard")
    for k in ("global device_provisioned 1", "secure user_setup_complete 1", "global heads_up_notifications_enabled 1", "system notification_light_pulse 0"):
        lab.sh("settings put " + k)      # a bare emulator image counts as "still being set up": Android then plays no sound and shows no pop-up for anybody
    print("==SND2 facts: " + ", ".join("%s=%s" % (k, lab.sh("settings get " + k).strip()) for k in ("global device_provisioned", "secure user_setup_complete", "global heads_up_notifications_enabled", "system notification_sound", "global zen_mode")), flush=True)
    print("==SND2 status bar before: " + " | ".join(x.strip() for x in lab.sh("dumpsys statusbar").splitlines() if re.search("isable|pkg=", x))[:600], flush=True)
    for c in ("cmd statusbar disable-for-setup false", "cmd statusbar send-disable-flag none", "cmd statusbar collapse", "locksettings set-disabled true"):
        o = lab.sh(c).strip(); print("==SND2   %s -> %s" % (c, o[:160] or "ok"), flush=True)
    if "mDisableNotificationEffects=true" in lab.sh("dumpsys notification"):       # SystemUI holds the flag since the boot: start it again, now that the device counts as set up
        lab.sh("pkill -f com.android.systemui"); time.sleep(15); lab.sh("input keyevent KEYCODE_WAKEUP"); lab.sh("wm dismiss-keyguard"); lab.sh("input keyevent KEYCODE_HOME"); time.sleep(2)
    print("==SND2 status bar after: " + " | ".join(x.strip() for x in lab.sh("dumpsys statusbar").splitlines() if re.search("isable|pkg=", x))[:600], flush=True)
    print("==SND2 the notification service: " + " ".join(re.findall(r"m(?:DisableNotificationEffects|ListenerHints|SoundNotificationKey|CallState|InterruptionFilter)=\S*", lab.sh("dumpsys notification")))[:300], flush=True)
    lab.sh("media volume --stream 5 --set 5"); lab.sh("media volume --stream 2 --set 5"); lab.sh("cmd notification set_dnd off")
    print("==SND2 ringer: " + " ".join(re.findall(r"Ringer mode.*?mode \(external\) = \w+|- STREAM_NOTIFICATION:.*?streamVolume:\d+", lab.sh("dumpsys audio"), re.S))[:200].replace("\n", " "), flush=True)

    print("==SND2 ---- round 1: the old build (alpha171)", flush=True)
    adb("uninstall", a.pkg); lab.install(a.old); lab.start(); old = lab.all_notices("old build"); odl = lab.download("old build"); lab.cost("old build"); lab.say("old build")
    lab.check(all(r["shown"] for r in old.values()), "control: the old build shows every notice")
    lab.check(all(old[k]["beep"] for k in NOTICES[:SOUNDED]), "control: Android plays a sound for the six notices on the two sounding channels", ", ".join(k for k in NOTICES[:SOUNDED] if not old[k]["beep"]))
    lab.check(odl[0], "control: a real download shows its notice")
    oc = lab.channels()

    print("==SND2 ---- round 2: the new build installed over it", flush=True)
    lab.install(a.new); lab.start(); new = lab.all_notices("updated"); ndl = lab.download("updated"); lab.cost("updated"); lab.say("updated"); nc = lab.channels()
    lab.check(all(r["shown"] for r in new.values()), "after the update every notice still shows")
    lab.check(not any(r["beep"] or r["buzz"] for r in new.values()), "after the update no notice makes a sound or vibrates")
    lab.check(all(new[k]["importance"] == old[k]["importance"] and new[k]["popup"] == old[k]["popup"] for k in NOTICES), "every notice has the same place and the same pop-up as before", ", ".join("%s %s/%s" % (k, old[k]["popup"], new[k]["popup"]) for k in NOTICES[:SOUNDED]))
    lab.check(ndl[0] and not ndl[1], "a real download shows its notice, silent")
    lab.check(all(nc.get(k, (0, 0, True))[2] for k in ("dl_done", "update_ready")), "the two old channels are gone from Android's list")
    lab.check(all(v[2] or v[1] is None or v[0] < 3 for v in nc.values()), "no channel of the app can sound")
    lab.check(all(nc.get(k) == oc.get(k) for k in ("dl_progress", "update_status")), "the other channels are as they were")

    print("==SND2 ---- round 3: one channel switched off, the other one touched, in Android's settings; then the update", flush=True)
    adb("uninstall", a.pkg); lab.install(a.old); lab.start(); lab.post("done"); lab.post("ready")
    s1 = lab.settings_switch("dl_done", 1); s2 = lab.settings_switch("update_ready", 2); lab.say("old, changed"); b = lab.channels()
    lab.check(s1 and b.get("dl_done", (9,))[0] == 0, "control: 'Finished downloads' is switched off"); lab.check(s2 and b.get("update_ready", (0, 0, 0, 0))[3] != 0, "control: the update channel carries the person's own change")
    lab.start(); off = lab.post("done"); lab.check(not off["shown"], "control: switched off, the old build shows no 'finished' notice")
    lab.install(a.new); lab.start(); d = lab.post("done"); r = lab.post("ready"); lab.say("updated, changed"); c = lab.channels()
    lab.check(c.get("dl_done_silent", (9,))[0] == 0 and not d["shown"] and not d["beep"], "a channel that was off stays off")
    lab.check(c.get("update_ready_silent", (9,))[0] == b.get("update_ready", (8,))[0] and r["shown"] and not r["beep"], "a channel the person had changed keeps that level, silent", "importance %s -> %s" % (b.get("update_ready", (None,))[0], c.get("update_ready_silent", (None,))[0]))

    print("==SND2 ---- round 4: a fresh install of the new build", flush=True)
    adb("uninstall", a.pkg); lab.install(a.new); lab.start(); fr = lab.all_notices("fresh install"); lab.say("fresh install")
    lab.check(all(x["shown"] for x in fr.values()) and not any(x["beep"] or x["buzz"] for x in fr.values()), "a fresh install shows every notice, silent")
    print("==SND2 SUMMARY %d ok, %d failed: %s" % (lab.good, len(lab.bad), "; ".join(lab.bad)), flush=True)
    return 1 if lab.bad else 0


if __name__ == "__main__":
    sys.exit(main())
