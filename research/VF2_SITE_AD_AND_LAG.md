# VF2: the tube site of VF1 - "extremely laggy", "videos don't load", "only an advertisement loads and I can't skip to the regular video"

Owner message (2026-12-04, after alpha130). Read 2026-12-04 from the site's public pages (fetched from the sandbox, scripts read, nothing run on the tablet) and from the owner's own upload `diag/2026-12-04/211614-*.json` (alpha130, Send now).
The site name is masked in diagnostics as `<site>` / `<sensitive-site>` on purpose; the name is in TASKS.md VF1/VF2 in the owner's words.

## 1. "Only an advertisement loads and I can't skip" - CAUSE FOUND (ad hand-over, same loop as ANS61)
How the site's player works (its own React bundle, read from the served chunks):
- The film page mounts an ad component over the player (`absolute inset-0 z-20 bg-black`) that calls `fetch('/api/vast?slot=preroll')` (6 s timeout). The answer is JSON from the site's own server:
  `{ok, media: https://<n>.tsyndicate.com/<token>/videos/.../850x480.mp4, duration 19, skipoffset 5, impressions[], tracking{...}, clickThrough}`.
- The ad is a muted autoplay `<video>` (`onClick` = click-through `window.open`). The overlay only goes away when the ad video fires `ended` or `error`, or when the Skip button shows: that button
  appears only when `skipoffset - currentTime` reaches 0, and `currentTime` is only read in `timeupdate`. A fetch error or the 6 s timeout also ends the ad. There is NO other timeout: an ad video that
  never plays and never errors keeps the black overlay (label "Ad", "Skip in 5s" frozen) over the film for ever.
- Kestrel G's press-to-play gate (gate-main.js) holds every video closed: `preload=none`, autoplay not applied, `play()` refused. So the ad is never requested, never errors, never plays: the overlay stays.
- The owner then taps the ad. Evidence, alpha130 upload, +357 s: `sec popup-blocked kind=open host=<site>` (the ad's click-through), `guard chip-show open pxl-eu.tsyndicate.com`, then
  `video hand-over play file from 0 s (the element's own address) on xvacdn77.tsyndicate.com 850x480.mp4` + `inline placed ... inline decoder ... ready` = KESTREL'S OWN PLAYER TOOK THE AD FILE and played it
  inside the page. The page's own ad element stayed closed (its play() was answered AbortError), so the page never saw the ad play or end: its overlay stays, the real video is out of reach. This is the ANS61 loop
  (research/ANS61_PREROLL_HANDOVER.md) again: the guards there (`Element.ad` page state, ad words in the PATH, `playedThrough`) do not fire for this address: no ad word in the path, no player class names.
- The file's HOST is on EasyList (`||tsyndicate.com^`, also `$popup`, `$document`): Shields would have cancelled the engine's own request for it (the page then gets a media error and moves on to the film, which every
  ad player has to handle). But Kestrel's player is the APP, not the engine: its own request never meets the lists, so the hand-over played what the lists block.

Fix (VF2a): (1) the hand-over never takes a file the block lists name (core/media `WebHandOver` + `VideoFlow.start` asks the same engine `ShieldsBridge` uses: media request type, third party to the page, Shields up, site not allow-listed):
the page plays it itself, the engine's request is cancelled, the page sees the error, the ad overlay goes away. (2) the gate lets a held element whose file the lists would block LOAD at once (no data: the request is cancelled)
so the ad disappears by itself without a tap on it (a tap would also fire the ad's click-through).

## 2. "Videos don't load" (embedded player)
The film page also holds an `<iframe id=embed_code...>` (a sister site's player: `media frame-gone docs=<sister site>`), and the alpha130 upload shows `video error code=9 / code=4 net=3 ready=0 src=http frame=sub`
at +310 s: the film inside the frame found no usable source (code 4) / was refused. See VF2b below.

## 3. Lag on everything, scrolling too (read of the site's own code; tablet profile NOT possible: no profile is recorded for sensitive sites)
The home page is one Next.js (React 19, Turbopack) document: about 288 KB HTML, 11 script chunks (~800 KB JS), 127 images and 22 hover-preview `<video preload=none>` elements, socket.io client, GTM, and per card
2-3 badges with `backdrop-blur-sm` (`backdrop-filter`). The film page adds an `rAF` loop that draws the playing video into a 64x36 canvas that is shown through `filter: blur(80px) saturate(1.5)` at `scale(1.18)` behind the player.
`backdrop-filter` and large `blur()` are the costly effects of the compositor on a PowerVR GE8320 class GPU (MT8168B). The tablet upload for the masked site: 63 loads, load 4.3 s, first paint 2.1 s, first byte 0.6 s, lateness 66 %
(CPU-bound: the page's own script keeps the main thread busy), Shields A/B equal (up 4.3 s vs down 4.3 s over 5 loads): Shields are not the cost.
See VF2a-lag in TASKS for what was done about it.

## 4. What was measured offline for the lag (2026-12-04, headless Chromium in the sandbox, NOT the tablet's engine or GPU)
- Scripts at CPU x6: long tasks 10, 1.5 s in all, longest 0.46 s; self time per file: two Next chunks 0.68 s + 0.48 s, gtag 0.33 s (Shields' lists block gtag on the tablet), our nothing. The site's JS is moderate; the heavy part is native layout / paint / decode.
- Scroll frames over 140 steps at CPU x4: mean 18.8 ms with the site as is, 16.5 ms with `backdrop-filter: none`, 16.4 ms with blur filters off too. Chromium composites on the compositor thread, so this says the page's main thread is not what keeps frames late; it cannot say what the tablet's PowerVR GE8320 does with 24 cards x 2-3 `backdrop-blur-sm` badges and a 24 px header blur.
- Touch on a card (`onTouchStart` starts a preview after 120 ms): cards with a clip call `play()` on a muted looping mp4 (the press-to-play gate refuses it: no activation before touchend), cards with 12 preview frames load them one by one only when `preview_base` and `preview_count >= 2` are in the data; 12 swipes started on cards produced 0 `/tmb/` requests in this run. Not the lag.
- Home page covers: 126 images, 444 to 1280 px wide JPEGs, 11 to 85 KB each; 22 hover-preview `<video preload=none>`; the in-feed ad component fetches a VAST from `tsyndicate.com` (blocked by `||tsyndicate.com^`, so it ends with no ad).
- Tablet upload (alpha130, +229 s): `page timing ... load=3341 fcp=1519 lcp=2741 kb=3636 img=46 xhr=13 lag=528/2365/7 nodes=997`; parent CPU 76 % just after the load with `HeapTaskDaemon` (Java GC) 11 % and `Gecko` 32 %. The longest page-script stall in that load was 2.4 s. No scroll-time frame measure exists for a page: `fm=` is the 2.5 s after the load only.
Next if the lag stays: (a) per-site / global "lighter effects" (backdrop-filter and blur off), compared by the diagnostics' own A/B; (b) a scroll-time frame-gap meter in pagetime.js (same checked numbers as fm=) so the next upload names the scroll lag.
