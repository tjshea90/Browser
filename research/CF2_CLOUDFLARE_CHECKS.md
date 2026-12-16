# CF2 - Cloudflare human checks still slow or never passing (2026-12-16)

Owner, 2026-12-16 (verbatim): "On my browser repo, the browser app still either takes a very long time to pass cloudflare bot checks in websites or it doesn't work at all"

Follows FL1c (research/FL1_FLASH_AND_CLOUDFLARE.md: page scripts skip 403/503 top pages, alpha119) and ANS58 (no content scripts in the check frames).

## What the tablet's own diagnostics show (private uploads, summarised here without their contents)
- Every "Just a moment..." interstitial in the uploads of 2026-11-29 .. 12-15 happened with the network profile **fast-wifi-tunnel** (the LinkMeter Fast Wi-Fi VPN, i.e. a datacenter
  address). Cloudflare scores datacenter addresses as more suspicious, so it shows the interstitial more often and is harder to convince. Not Kestrel code, but the biggest outside factor.
- Some interstitials passed after one round, some were challenged again after a reload and were never passed in that run (the owner waited ~40 s).
- The check's own JavaScript blocked the main thread 1.5 .. 7.6 s in total on the 4 x Cortex-A53 (hardware cost; the tablet is slow, not broken, for that part).
- At an early cold start Firefox's URL-classifier list update used ~95 % of a core while the first page loaded (hardware/start-up cost, not changed here).
- No Cloudflare host was blocked by Firefox's tracking protection or by Kestrel's lists (DefaultListsRegressionTest already pins that).
- content.js still injected its 18 KB of generic ad-hiding CSS into the interstitial (the FL1c skip covered the page-side scripts but not content.js).

## The Kestrel-side cause
Kestrel turns Firefox's **fingerprinting protection (FPP)** on in normal tabs (Settings > Block fingerprinting, default ON; private tabs always). FPP adds random noise to canvas reads
and evens out hardware details. In 2026 Cloudflare's Turnstile (the frame from challenges.cloudflare.com that every interstitial and widget loads) reads the canvas and WebGL details and
treats a randomized canvas or a spoofed renderer as a faked browser: public reports show "Canvas Randomization Detected" / "WebGL renderer info is spoofed" failures, with Cloudflare's own
advice being to allow fingerprinting for the site. Result: a much harder check, repeated rounds, or no pass at all. This fits "slow or never" better than any blocker in Kestrel's lists.
Not proven on the tablet (no device here); inferred from the code + public reports + the pattern above.

## The fix (alpha163)
1. `privacy.fingerprintingProtection.granularOverrides` = `[{"firstPartyDomain":"*","thirdPartyDomain":"cloudflare.com","overrides":"-AllTargets"}]` (core `ChallengeFpp`, set on the default
   branch by `GeckoEngine.applyChallengeFpp` at every start). FPP stays on for every page and every other frame; only frames from cloudflare.com (base domain, covers challenges.cloudflare.com)
   see the real browser. "-AllTargets" because Turnstile checks more than the canvas. Trade-off: Cloudflare's check frame can read the tablet's real canvas/hardware details; it is the site's own
   security vendor and the site's traffic already goes through Cloudflare. Firefox 162 re-reads the setting when it changes (bug 2088634).
2. content.js skips 403/503 top pages like the other scripts (FL1c): no ad-hiding CSS or name watching on the interstitial. Test: web-tests/challenge.test.js.
3. Diagnostics read back `privacy.fingerprintingProtection.granularOverrides`, `...remoteOverrides.enabled` and `privacy.fingerprintingProtection`, so an upload proves the setting reached the engine.

## Limits (not fixed, said plainly)
- On an interstitial the site's own top page also runs Cloudflare's script ("/cdn-cgi/challenge-platform" on the site's origin). FPP still applies there; it cannot be exempted for all sites
  without switching FPP off everywhere. If a site still fails: Settings > Block fingerprinting off for a test (normal tabs only) tells whether the top-page part matters.
  Possible follow-up (not built, not asked for): a per-site FPP exception tied to Shields off.
- The Fast Wi-Fi tunnel's datacenter address cannot be fixed in the browser.
- Whether this GeckoView gets Mozilla's own remote FPP exception list is unknown (the readback of remoteOverrides.enabled answers it from the next upload).

## Owner checks on the tablet
1. Same site, tunnel off (plain Wi-Fi or hotspot) vs Fast Wi-Fi tunnel on: does the interstitial appear at all, how long until it passes.
2. A site that never passed before: does it pass now in 1 round.
3. If it still loops: Settings > Block fingerprinting off, try again (tells whether the top-page part matters), then turn it back on.
4. Settings > Live diagnostics > Send now right after a failing check (the readback line shows the override value).
