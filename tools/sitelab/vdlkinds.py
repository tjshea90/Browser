#!/usr/bin/env python3
"""VDL1 lab: pages whose player gets its video in each of the ways web players do. The streams are test pictures and tones made here with ffmpeg; nothing is fetched from anywhere.
usage: vdlkinds.py PORT DIR [--gen]     (--gen: only make the streams)
/watch/<kind> is the page; its script asks for the playlists and the first parts the way a player does. Kinds: see KINDS."""
import http.server, os, re, subprocess, sys, threading

SECONDS = 24
# kind -> (folder, what the page's script asks for first, sound the saved file must have (ffprobe's codec name))
KINDS = {
    "fmp4":     ("fmp4", ["index.m3u8"], "aac"),                       # HLS in fragmented MP4, picture and sound together
    "ts":       ("ts", ["index.m3u8"], "aac"),                         # HLS in transport stream, as before
    "sep-aac":  ("sepaac", ["master.m3u8"], "aac"),                    # HLS with the sound in a list of its own
    "sep-eac3": ("sepeac3", ["master.m3u8"], "eac3"),                  # the same with Dolby sound
    "sep-ts":   ("septs", ["master.m3u8"], "aac"),
    "apart":    ("apart", ["v0.m3u8", "v1.m3u8"], "aac"),              # the page asks for the two lists itself: nothing names them together
    "dash-aac": ("dashaac", ["index.mpd"], "aac"),
    "dash-opus": ("dashopus", ["index.mpd"], "opus"),
    "file":     ("file", [], "aac"),                                   # one fragmented .mp4 in a <video>
}

def gen(d):
    v = "-f lavfi -i testsrc2=size=640x360:rate=24000/1001"
    a = "-f lavfi -i sine=frequency=440:sample_rate=48000:beep_factor=4"
    vc = "-c:v libx264 -preset ultrafast -crf 30 -g 96 -bf 2 -pix_fmt yuv420p"
    hls = "-f hls -hls_time 4 -hls_playlist_type vod"
    sep = "-master_pl_name master.m3u8 -var_stream_map"
    jobs = {
        "fmp4": "%s -c:a aac %s -hls_segment_type fmp4 -hls_segment_filename s%%d.m4s index.m3u8" % (vc, hls),
        "ts": "%s -c:a aac %s -hls_segment_filename s%%d.ts index.m3u8" % (vc, hls),
        "sepaac": "-map 0:v -map 1:a %s -c:a aac %s -hls_segment_type fmp4 %s @SEP -hls_segment_filename s%%v_%%d.m4s v%%v.m3u8" % (vc, hls, sep),
        "sepeac3": "-map 0:v -map 1:a %s -c:a eac3 -ac 2 %s -hls_segment_type fmp4 %s @SEP -hls_segment_filename s%%v_%%d.m4s v%%v.m3u8" % (vc, hls, sep),
        "septs": "-map 0:v -map 1:a %s -c:a aac %s %s @SEP -hls_segment_filename s%%v_%%d.ts v%%v.m3u8" % (vc, hls, sep),
        "dashaac": "-map 0:v -map 1:a %s -c:a aac -f dash -seg_duration 4 index.mpd" % vc,
        "dashopus": "-map 0:v -map 1:a %s -c:a libopus -strict -2 -dash_segment_type mp4 -f dash -seg_duration 4 index.mpd" % vc,
        "file": "%s -c:a aac -movflags frag_keyframe+empty_moov+default_base_moof film.mp4" % vc,
    }
    running = []
    for name, args in jobs.items():
        p = os.path.join(d, name)
        if os.path.exists(os.path.join(p, "ok")): continue
        os.makedirs(p, exist_ok=True)
        cmd = ["ffmpeg", "-hide_banner", "-loglevel", "error", "-y"] + v.split() + a.split() + ["-t", str(SECONDS)]
        cmd += ["v:0,agroup:a a:0,agroup:a,default:yes" if x == "@SEP" else x for x in args.split()]
        running.append((name, p, subprocess.Popen(cmd, cwd=p)))
        if len(running) % 3 == 0:
            for _, _, x in running[-3:]: x.wait()
    for name, p, x in running:
        if x.wait() != 0: raise SystemExit("ffmpeg failed for %s" % name)
        open(os.path.join(p, "ok"), "w").close()
    ap = os.path.join(d, "apart")                                      # the streams of sepaac without their master list
    if not os.path.isdir(ap): os.symlink("sepaac", ap)

PAGE = """<!doctype html><meta name=viewport content="width=device-width"><title>Lab film (%(kind)s)</title><h1>Lab film: %(kind)s</h1>%(tag)s<p id=s>waiting</p><script>
const first = %(first)s, base = '/m/%(dir)s/';
async function text(u) { const r = await fetch(u); return [r.url, await r.text()]; }
async function part(u) { await (await fetch(u)).arrayBuffer(); }
async function list(u) {
  const [at, t] = await text(u);
  if (t.includes('<MPD')) {
    const dir = at.slice(0, at.lastIndexOf('/') + 1);
    for (const id of [0, 1]) { await part(dir + 'init-stream' + id + '.m4s'); await part(dir + 'chunk-stream' + id + '-00001.m4s'); }
    return;
  }
  const lines = t.split('\\n').map(x => x.trim());
  if (t.includes('#EXT-X-STREAM-INF')) {
    for (const l of lines) { const m = l.match(/TYPE=AUDIO.*URI="([^"]+)"/); if (m) await list(new URL(m[1], at).href); }
    for (const l of lines) if (l && l[0] != '#') { await list(new URL(l, at).href); break; }
    return;
  }
  const m = t.match(/#EXT-X-MAP:URI="([^"]+)"/); if (m) await part(new URL(m[1], at).href);
  let n = 0; for (const l of lines) if (l && l[0] != '#' && n++ < 2) await part(new URL(l, at).href);
}
(async () => { for (const f of first) await list(base + f); document.getElementById('s').textContent = 'loaded'; })();
</script>"""
TYPES = {".m3u8": "application/vnd.apple.mpegurl", ".mpd": "application/dash+xml", ".ts": "video/mp2t", ".m4s": "video/iso.segment", ".mp4": "video/mp4"}

def server(port, d):
    class S(http.server.BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"
        def log_message(self, *a): pass
        def do_GET(self):
            path = self.path.split("?")[0]
            m = re.fullmatch(r"/watch/([a-z0-9-]+)", path)
            if m and m.group(1) in KINDS:
                dr, first, _ = KINDS[m.group(1)]
                tag = '<video controls preload=metadata width=320 src="/m/file/film.mp4"></video>' if m.group(1) == "file" else ""
                return self.send(200, "text/html", (PAGE % {"kind": m.group(1), "tag": tag, "first": str(first).replace("'", '"'), "dir": dr}).encode())
            if path.startswith("/m/") and ".." not in path:
                f = os.path.realpath(os.path.join(d, path[3:]))
                # AH3 F39: "/m//etc/passwd" makes path[3:] absolute, and join then drops d: serve only what really lies inside d
                if f.startswith(os.path.realpath(d) + os.sep) and os.path.isfile(f):
                    with open(f, "rb") as h: b = h.read()
                    return self.send(200, TYPES.get(os.path.splitext(f)[1], "application/octet-stream"), b)
            self.send(404, "text/plain", b"no")
        def send(self, code, kind, b):
            r = re.fullmatch(r"bytes=(\d+)-(\d*)", self.headers.get("Range", "")) if code == 200 else None
            if r and int(r.group(1)) < len(b):
                x = int(r.group(1)); y = min(int(r.group(2) or len(b) - 1), len(b) - 1)
                self.send_response(206); self.send_header("Content-Range", "bytes %d-%d/%d" % (x, y, len(b))); b = b[x:y + 1]
            else: self.send_response(code)
            self.send_header("Content-Type", kind); self.send_header("Accept-Ranges", "bytes"); self.send_header("Content-Length", str(len(b))); self.end_headers()
            try: self.wfile.write(b)
            except OSError: pass
    http.server.ThreadingHTTPServer(("0.0.0.0", port), S).serve_forever()

def look(path):
    """What a player sees in a saved file: (seconds, picture codec, sound codec, keyframes, first problem of a full decode)."""
    p = lambda *a: subprocess.run(["ffprobe", "-v", "error"] + list(a) + [path], capture_output=True, text=True, timeout=120).stdout.replace(",", " ").split()
    dur = p("-show_entries", "format=duration", "-of", "csv=p=0")
    v = p("-select_streams", "v", "-show_entries", "stream=codec_name", "-of", "csv=p=0"); a = p("-select_streams", "a", "-show_entries", "stream=codec_name", "-of", "csv=p=0")
    k = p("-select_streams", "v", "-show_entries", "packet=flags", "-of", "csv=p=0")
    e = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-f", "null", "-"], capture_output=True, text=True, timeout=240).stderr.strip().splitlines()
    try: s = float(dur[0])
    except (IndexError, ValueError): s = 0.0
    return s, (v or ["none"])[0], (a or ["none"])[0], sum(1 for x in k if x.startswith("K")), (e or [""])[0]

if __name__ == "__main__":
    os.makedirs(sys.argv[2], exist_ok=True)
    gen(sys.argv[2])
    if "--gen" not in sys.argv: server(int(sys.argv[1]), sys.argv[2])
