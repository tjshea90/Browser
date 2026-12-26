# LV1: the page that is left stops at once, and a page opened from Home never shows the old one (owner messages 2026-12-25 23:41Z, 23:46Z, 23:48Z; words in TASKS.md, section LV1)

Tags: [S] read in the Firefox 162 source (tag FIREFOX_162_0_RELEASE), [C] read in our code, [L] measured in the lab suite `lv1`.

## 1. What the code does today (alpha171) [C]
| Way of leaving | What happens to the old page |
| :- | :- |
| Home button | Home is laid over the page; the page stays the active page of its session: scripts, timers, requests, drawing all go on, and a page that was still loading goes on loading |
| Home, then a new page (address, search, tile, history, suggestion) | `loadUrl`: Home goes away FIRST, then the engine is asked for the new page. Same session, so no curtain (CurtainRule is asked only when the view gets another session): the old page is on the screen until the new one draws. This is the flash |
| Home while the page's process has died | `sessionGone` puts up the cover "Page freed to save memory - bringing it back" with the old page's picture, also when the tab is on Home (under Home, up to 20 s); a page opened from Home in that time shows that cover until it paints |
| Back / Forward, new address, still loading | stopped first (NAV1), except for a Back within 10 s of the last one |
| App switch | `onStop` makes the page inactive, also in the middle of a load |
| Closed (swiped away) | `onDestroy` closes every session, the process ends 2 s later unless a download runs |

## 2. What "inactive" means in this engine [S]
- `dom.suspend_inactive.enabled` is true on Android: an inactive page is SUSPENDED (`BrowsingContextGroup::UpdateToplevelsSuspendedIfNeeded` -> `nsGlobalWindowInner::Suspend`): timers, workers, idle callbacks and web audio stand still. Not touched: requests that are open, and script that runs because an answer or a socket message arrives. So a page that is still loading when the app is left can stall: its scripts wait for timers.
- A suspended page may NOT go into the back/forward cache: `Suspend()` sets BFCacheStatus::SUSPENDED, and `Document::CanSavePresentation` refuses it when the next load starts. So a page that was made inactive under Home has to be made active again before the next page is asked for, or Back would load it again (IB2 would be broken).
- GeckoView keeps the drawn page of an inactive session (`browser.preserveLayers(true)` in geckoview.js): coming back needs no new drawing first.
- The page process of an inactive page loses its priority (`active || priorityHint`): under Home it needs the priority hint, or Android may take it while Kestrel is in front.
- `onFirstComposite` comes when the first frame of a NEW document has been drawn (WebRenderBridgeParent, `mIsFirstPaint` of the transaction, after the render); `onFirstContentfulPaint` can come BEFORE that frame (the event is posted while the page is being painted). A cover that must hide the old page has to wait for both.

## 3. alpha171 in the lab [L] (suite `lv1`, x86 emulator, page server on the same machine; run 51868117217, 2026-12-26)
| What | alpha171 |
| :- | :- |
| Home over a finished but busy page (two polls, a worker, a socket, live messages, a canvas) | 13, then about 7 to 9 requests a second for as long as Home is up, page process 15 to 28 % |
| Home over an app page that is fetching its contents | goes on: 114 KB in the first second, 440 KB in 8 s |
| Home over a page whose html is still coming | goes on to the end |
| Home, then a new page; a typed address; a tapped link | the old page goes on until the new page's first bytes are there (busy page: about 13 small requests in 1.5 s), then nothing. Every browser does this; the engine needs the page awake to keep it for Back |
| Back, Back twice quickly | almost nothing: 0 requests, 1.2 KB. (So the 10 s rule of NAV1 for quick Back presses costs nothing and stays) |
| Back from Home | the same live page, typed text kept, also after 14 s and in a private tab |
| Home, new page, Back | the same live page in 42 to 104 ms |
| Back while a page opened from Home is still on its way | the tab becomes an empty new tab: the page behind Home is LOST |
| A page left while its html was still coming (typed address or from Home), then Back | comes back from the kept pages and stays half for ever: NAV1's stop leaves nothing open, so the engine keeps it in the middle of its text |
| An app page left while it fetched, then Back | sometimes ends at the step it was in (IB2 cancels what is open, tells the page, and keeps it): IB2's choice, not touched here |
| Home to a new page: request / first content (server answers after 0.6 s) | 11 / 695 ms (finished page), 11 / 721 ms (busy page) |
| "first frame" (`onFirstComposite`) after the tap | 72 to 90 ms, whatever the server does: the engine reports it when it draws again after Home has gone, so it does NOT mean the new page. A cover may only count it after the new page has landed |

## 4. The change (second version, after the first separate review)
1. **Behind Home** (core `HomeRule`, `BrowserActivity.restBehindHome`): what the page still loads is stopped, then the page is made inactive (timers, drawing, sound stand still); its process keeps the rank of a page in front (`setPriorityHint`), so Android does not take it sooner than before.
   What an inactive page still does [L]: requests that are open go on, their answers run script, workers run (the engine only holds their messages back). So a page that polls from its answers or from a worker goes on with that: the busy lab page sends 4 to 5 small requests a second (alpha171: 7 to 9, and 19 to 28 % processor; now 2 %). There is no engine call that stops this and keeps the page alive; refusing such requests would break uploads.
   Not stopped: a page whose text field was used or that was handed files, one that has a player, the answer to a form (the background script names every page request that is not a plain GET), a link or form that has not been answered yet (it is stopped when it lands), a page that hands a running download over piece by piece (it does not rest at all until that is done). A FINISHED page is not stopped either: an upload or an answer that is being written has its request open and ends by itself.
2. **A page whose load the app stopped is made whole when the person comes back** (`content.js`, `stoppedPages`, `HomeRule.Cut`). The engine KEEPS such a page for Back (nothing is open any more; [L]: "pictures missing, Home, new page, Back" stayed at 0 of 24 pictures in the first version, and in alpha171 for a page whose text was cut). The page itself knows what is missing: a stopped page has `readyState` complete and never gets `load`; the end-of-text event of a text that was cut comes AFTER that (nsHtml5TreeOpExecutor::DidBuildModel posts it). Only pictures or adverts missing = the page stays live and asks for the pictures again in place; text, style, script or player missing = loaded again. Scripts and styles that had not come 10 s after the text count as adverts. Without a connection what is there stays.
   The Back helper's own cancels (tapped link) are left as they were: a page is loaded again only when it was the APP that had stopped it.
3. **A page opened from Home** (`loadUrl`, `coverForNewPage`, core `HomeExit`): the engine is asked first, and the page behind Home goes on resting until the engine puts the new one in its place (section 5); then a cover in the page colour is up before Home goes and stays until the new page has landed, has something to show and has been drawn.
   No page came (download, empty answer, Stop, Back pressed while waiting): Home comes back, with the page behind it as it was.
   A refresh of the old page that fell due while it rested runs as soon as its timers are released (inside the engine's load step) and would take the new page's place: such a request is refused and the person's address is asked for again (`pushedIn`).
4. **GeckoView wakes and rests the page by itself** when its surface comes and goes (`GeckoView.Display.onSurfaceChanged / onSurfaceDestroyed`): after every return to the app the page behind Home was awake again, and a page that should finish while another app is in front was put to rest. `KestrelGeckoView.surfaceListener` is called right after it and the app says again what it wants (`pageSurface`).
5. **App switch** (core `AwayRule`): the page in front rests as before, but not while it is loading, nor in the 10 s after its load or a change of its address; 2 minutes at the most; at once when it plays something, and not while Kestrel's own film screen is in front.

## 5. After the second separate review (2026-12-26; `git diff 8c102dbf 7b0397c6`, by a reader who had not written it)
No serious fault. Seven findings built (all small), the rest recorded.
- **The old page was woken a moment too early** [S][L]. The Back helper made the tab active one turn after the new page's answer. Kestrel Shields holds every page answer for a moment (webRequest), so the engine decides about the old page only several turns later: the old page ran again before that. Lab, page that asks for something when it becomes visible: 1 request of the OLD page after the new address, and one time in three it was not kept for Back. Now the helper waits for the engine's own word that the pages have been changed (`DidChangeBrowserRemoteness`, sent inside `ReplacedBy`, after the old page has been put away and before the new load goes on).
  Checked in the 162 source: the event comes before `resumeRedirectedLoad`; a page that is swapped in gets the "explicitly active" of the old tab, and its timers stay balanced (`WasSuspendedByGroup`; a `Resume()` without a suspend does nothing). No swap (page not kept, same process): the app makes the tab active when the page has landed.
- **Home pressed a second time while missing pictures were being asked for** left them missing for good: "stopped" was read as "has come". The page now looks only while it is visible, and the app knows that something loads (`filledAt`), so Home stops it again. Test: `leavestop.test.js` ("Home pressed again ..."; fails without the fix), lab rows "cut twice".
  The lab row then found the second half of it (18 of 24 pictures): in this engine a stop leaves a picture in one of three states, and only the first was looked for [S: `imgRequestProxy::Cancel / DoCancel` drop the element's listener without telling it, `HTMLImageElement::Complete`, `nsImageLoadingContent::OnLoadComplete`]:
  `complete` without a size; `complete` WITH a size when the first bytes were there (the engine notices the hole only when it tries to draw the picture: one far below stays half a picture); and never `complete` again when the picture was to replace another one (a placeholder of a page that loads its pictures late, or a picture that was asked for a second time).
  Now all three are asked for again: what counts is the picture's own `load` event. At `pageshow` the third kind is left to the Back helper, which has them already. And the page's late `load` event waits for the app's answer (what Home has stopped looks as if it had come). Lab rows "cut twice" and "pictures over placeholders and far below".
- `wakeNow` took away the high rank that the keep-ready hold gives while Kestrel is away. It leaves it now.
- A page that lands in a tab the person has left meanwhile finishes loading there, as before LV1. A page that lands in the same moment as Home's stop is put to rest.
**Known limits, left on purpose:** (a) a page cut while a script was fetching (an app page) can stay at the step it was at: the same as for a cancelled fetch since IB2; (b) releasing a page's timers also releases its workers and its sound graph for the moment until the next page is there: the engine has one call for all of it; (c) a busy page behind Home may go on with what its answers and workers ask for (section 4, point 1); (d) a cut page is compared by its address as text: a site name with letters outside a to z that the engine writes in two ways is loaded again rather than filled in.

## 6. Numbers of the second version
Runs on 8c102dbf and 7b0397c6 (the session that was cut off) and on 3747d3b0 / a30a3286 (same app code as 7b0397c6). x86 emulator, page server on the same machine, "old" = alpha172.
- **Old page seen between Home and the new page** (film, a frame each 50 ms): alpha172 350 to 2000 ms (5.7 s when no page comes: download, empty answer); new build 0 ms in 36 of 36 rows.
- **Time until the new page shows something** (ms, alpha172 | new; the page behind Home is finished and busy / finished and still / full of timers): quick server 351 | 330, 309 | 219, 248 | 196; server with 0.6 s 851 | 888, 765 | 747, 765 | 739. On film the page appears at the same moment (the cover goes about 100 ms after the first content).
- **After Home:** pictures still loading, half a text: 0 requests afterwards. Busy page: 4 to 5 small requests a second, 2 % processor (alpha171: 7 to 9, 19 to 28 %).
- **App switch:** a page that was still loading is whole after about 4 s while another app is in front (alpha172: never while away). **Swiped away:** nothing is asked for after 8 s.
- **Back** (matrix of IB2): 64 of 70 live, the same six as in alpha171 (live message stream, a lock, private no-store, a film that plays). Real sites 11 of 15 and 10 of 15 (not testable there: reddit, cnn, espn, vpsbenchmarks).
- **Nothing slower** (suite `reg`, 8 + 7 rounds, alpha172 | new): cold start 2030 | 1962 and 2005 | 2042 ms, warm start 1911 | 1985 and 2099 | 1997 ms, page load 1167 | 1175 and 1184 | 1215 ms, change of tab 58 | 56 and 61 | 59 ms, own memory 528 | 511 and 530 | 532 MB. No crash in 71 scenes of `daily`.
- A boot of the emulated Android that gives every app 16 MB of memory (it dies at the start) is the emulator's fault: the lab now sees it and starts Android's part again.
