# SPD2 - are the three speed fixes real, and are they worth building? (2026-12-22)

Owner, verbatim: "Research and verify your claims, and if they are worth building, build them into a new release now. Be very careful not to cause regressions in the browser or break or slow anything down. The goal of this browser is speed first."
The claims were made to him in the chat at 08:29Z. Tags: [V] read in code (Firefox 162.0.1 source, our code), [M] measured (tablet uploads or the emulator lab), [E] estimate.

## 1. Claim 3, Calmer redrawing: TRUE as measured, and already off on the tablet
- [M] Auto-tune rejected it in both runs that tried it: 2026-11-25 (score -29.8 %, "Looping clip strip smoothness 53 % worse") and 2026-11-28 (-13.7 %, "Gradient and blur smoothness 53 % worse"). Typing: median answer 43 ms with it (`input_p50`), +43 % (research/OPT4_ACTIONS.md).
- [M] `lab_fps30` reads **false in every upload since 2026-12-12 06:31Z**, also in alpha168's first upload (2026-12-22 05:29Z: `lab_fps30=false`, drawing = graphics chip with fixes, page accessibility = off). So there is nothing for the owner to switch and nothing to build.

## 2. Claim 1, the script memory cache (`dom.script_loader.experimental.navigation_cache`)
What is true [V, dom/script/ScriptLoader.cpp, SharedScriptCache.cpp, ModuleLoader.cpp]:
- It covers modules (both ModuleLoader paths call TryUseCache), https only, only answers with a cache lifetime, one site partition at a time; it is emptied by a memory warning, by a Safe Browsing list update and when the last page of that site in the process is gone; a reload uses it too (only a forced reload bypasses it).
- It is still `@IS_NIGHTLY_BUILD@` on Firefox main (164.0a1, 2026-12-22): Mozilla ships it to nobody on a release build. The name is even hidden outside Nightly (bug 2024971).
What was not said and matters [V, commit log of Firefox main]:
- Two faults of the version in OUR engine (162) were fixed only days ago, on main (164), and are not in 162.0.1 or 162.0.2: **bug 2056124** (2026-12-15): a cached script skips the CORP check, a security rule between sites; **bug 2100087** (2026-12-18): `<link rel=preload as=script>` answered from the cache starts a second download and fires an ERROR event on the page, which sites use to decide "a file is missing, reload".
- It was switched on and reverted on Nightly five times between March and June 2026.
- A script answered from this cache never reaches `webRequest`, so the ad blocker does not see it: a script loaded while Shields were off would still run after they are switched on, until the cache is emptied (`webRequest.handlerBehaviorChanged()` exists for that, 20 calls in 10 minutes).

## 3. Claim 2, scripts skip the ad blocker's handover on sites where the lists never blocked one
What is true [V]: `WebRequest.sys.mjs` compares the tab first, then `channel.matches` tests the type, both before the request is serialised or held, so a listener without `script` costs scripts nothing. About 3 ms of the browser process per request [E from one symbolicated profile, PROFILE_CLAUDE_AI.md 8.3] and 0.5-0.9 ms of judging [M, `judgeAvgUs` of the last six uploads].
What the tablet says about the gain [M, 1,080 page loads since alpha161]: since CPF1 a site with Shields OFF has no sub-resource listener at all, so "Shields down" is the most this idea could ever give:
| Site (loads up / down) | first paint up / down | load up / down |
| :- | :- | :- |
| console.cloud.google.com (21 / 18) | 2.7 s / 3.3 s | 28.8 s / 31.8 s |
| chatgpt.com (6 / 10) | 1.2 s / 2.3 s | 6.8 s / 7.7 s |
- claude.ai (Shields off) before and after CPF1 took its handover away: waiting per request 1,162 ms -> 171 ms (median), load 16.2 s -> 16.8 s (15 and 5 big loads: few, and the site changed too). The queue got shorter; the page did not get faster, because its own thread is the limit (busy 60-90 % of every load in the digest).

## 4. The emulator lab (suite `spd2`, tools/emu/spd2lab.py), run 51018099684, 5 rounds x 9 loads per arm [M]
295 small modules (2.6 MB) over https, one-year lifetime, "Compile scripts" on as on the tablet, everything in the disk cache after the first load (0 module requests reached the server). Medians; `up` and `up2` are the same arm (noise 1-5 %).
| | Shields up | Shields up again | Shields down (no handover at all) | up + memory cache | down + memory cache |
| :- | -: | -: | -: | -: | -: |
| last module run, repeat visit | 1449 ms | 1472 | 1089 (-25 %) | **207 (-86 %)** | 217 (-85 %) |
| the same after a reload | 1331 | 1362 | 1045 (-22 %) | **153 (-89 %)** | 161 |
| one module request, on average | 650 | 651 | 399 (-39 %) | 0 | 0 |
| first contentful paint (of this page: text before the scripts) | 174 | 172 | 172 | 176 | 186 |
| first load after a start | 2839 | 2937 | 2623 | 3041 (inside the noise of the two up arms) | 2455 |
| processor time per load, browser process | 1713 | 1757 | 1427 (-17 %) | **380 (-78 %)** | 413 |
| processor time per load, page process | 793 | 820 | 787 | **250 (-69 %)** | 253 |
| page process memory after the last load | 237 MB | 249 | 238 | 226 | 223 |
Correctness, cache OFF: a script the lists block ran while Shields were down and was blocked once they were up; a preload link said `load` every time.
Correctness, cache ON as the engine ships it: **the blocked script still RAN after Shields went up** (from memory, the blocker never saw it), and **the preload link said `error`** on every repeat load (bug 2100087).
An x86 emulator with two cores: the differences count, not the milliseconds. The tablet's page thread does more of the work of a real page, so its gain is smaller than 86 %.

## 5. Decision (SPD2c)
- **Claim 1: build it, as a switch that is OFF** (Settings > Network lab, "Keep scripts in memory"). The gain on repeat visits is the largest of any lever measured in this project, on processor time and memory too, and it makes the handover (claim 2) disappear on those loads without judging less.
  Why not on for everybody at once: Mozilla ships it to no release build, our engine (162) still has the preload fault, which only an engine update repairs (fixed on 164), and nothing is measured on the tablet yet. Turn it on by default when the engine is 164 or newer AND the tablet's uploads show a gain.
  Condition: the blocking gap is closed first (section 6).
- **Claim 2: do not build.** The most it can give is 25 % on a page made only of modules; on the tablet's real pages 3 ms x the scripts of a page is 1.8 % of the load time (median of 797 loads, 90th percentile 9.6 %), on a thread that is not the limit, and sites seen with Shields up and down load no faster with them down (section 3).
  It can only learn that a site has begun to serve an ad script by running it once, so blocking would get weaker: the owner's rule says no.
- **Claim 3: nothing to build**, the switch is off already.
- A verdict cache for the judge (PERF19) was looked at again as an alternative: 50 ms of the browser process per page on the tablet [M, judged x average / pages of the last seven uploads]: not worth it.
