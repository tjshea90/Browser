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
