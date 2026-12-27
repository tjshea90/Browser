# ACC1: several logins per website (plan, findings, results)
Started 2026-12-27. The owner's order stands word for word in TASKS.md (section ACC1). FIRM RULE: switching never signs any account out.
Branch claude/kestrel-several-logins-a7c4w2, made from the finished video release (alpha174, ddb2c02b); every other branch is contained in it.
"Read in source" means the engine's (mozilla-firefox/firefox, tag FIREFOX-ANDROID_162_0_RELEASE) or Kestrel's own code was read. Line numbers are from f2ac635a, before the last video changes. Results are added at the end.

## 1. Can it be done? Yes, with GeckoView 162 (source tag FIREFOX-ANDROID_162_0_RELEASE)
- GeckoSessionSettings.Builder.contextId gives a tab its own cookies, site storage, cache, service workers and permissions. Fixed when the tab's engine session is made, so a switch needs a new session in the same tab. It is saved on storage as long as the same id is used again after a restart.
- StorageController.clearDataForSessionContext deletes exactly one account. It gives no "finished" signal.
- NOT covered by the lookup in the order: GeckoWebExecutor.fetch (Kestrel's downloads, GeckoFetcher.kt) always uses the default login. This needs its own piece of work, see 4.3.

## 2. Costs
- RAM, account not open in a tab: no page, no process, no CPU. An account's page process ends with its last tab (ContentParent keep-alive only covers the ordinary process). What stays: its line in the names list and its cookies, because the engine reads the whole cookie table into memory at start, as it does today. That is some KB per account, not MB; measure it.
- RAM, account OPEN in a tab: every account with a live tab gets its own page process (RemoteType includes the context), as private tabs already do. Tablet median for a tab process 87 MB; claude.ai was 220-250 MB in the lab. Three claude.ai accounts live at once is too much for 2 GB: the sleep rule must see that (4.1).
- With only account tabs open, one empty ordinary process stays (keepProcessesAlive.web=1). Measure it; only touch that pref if it matters.
- CPU: none while closed. The download helper runs only while an account's download starts.
- Storage: each account keeps its own site data. HTTP cache entries are separate but share the same total cap.
- Start: one more small preference read, no engine work. The helper extension is NOT started at app start, only on the first download from an account tab.
- People who never add an account: no contextId is set anywhere, so tabs are made exactly as today. This is the main guard against regressions: test that the settings are identical.

## 3. Design
Data (core/, unit tested): Account(id, site, name). id = random lowercase hex, first char a-f, 12 long, never reused; it is the contextId. site = registrable domain. First account = no id, today's logins, may be renamed, not removed. List in the app's private preferences. Logs and diagnostics: only "account=first|other" and counts, never a name, id or site.
Tab: GeckoTabData.account (null = first). SessionCodec flags get "@<id>"; old versions read such a line as an ordinary tab. A saved id no longer in the list: open as a normal page of the first account? NO: that would show the wrong account; open the tab with the notice "This account was removed".
Switch in a tab (changed 00:32Z because of the firm rule; the first draft closed the page that was left):
 - One tab on screen can hold one page per account used in it. Each page is a normal Tab object in the existing list, tied together by a group id, with one of them in front. The tab grid, the tab count and the mini panel show the group as ONE tab. So sleeping, waking, crash recovery, saving, saved pictures, silence of background sound all work through the code that exists (show(), hibernate(), restore(), sessionGone()), not through a second copy of it.
 - Tap an account: its page in this tab comes to the front if there is one, else a new page opens the site's start page as that account.
 - The page that was left becomes a background page under the SAME sleep rules as a background tab: the page in front and the one before it stay ready, older ones sleep when memory is short. Nothing special keeps it awake. Closing the tab closes all its pages, and then no account of it uses a process.
 - Why not close it at once: (1) a site can keep its sign-in only in the open page (sessionStorage). The engine's saved page state holds history, scroll and form text, NOT sessionStorage (GeckoSession.SessionState.updateSessionState, GeckoViewContentParent.restoreState), so closing it could sign that account out. (2) claude.ai took 13 to 23 s to paint again on the tablet; ready pages switch at once. (3) unsent text stays.
 - Back at the start of a page's history goes to the account page that was left (a trail, each account at most once).
 - Two accounts side by side in two separate tabs stays possible (open a second tab, switch there).
Where a page opens:
- link, popup, "open in new tab", form target: the opener's account, always.
- typed address, bookmark, Home pin, history: same site keeps the tab's account; another site opens as the first account; Back returns.
- new empty tab, link from another app: first account.
- "already open" jump (tabWithUrl): only to a tab of the same account.
Screen: section 8.
Remove: ask first ("signs you out and deletes this account's data for <site> on this tablet"), close or convert its tabs, drop parked pages, wait for the sessions to be gone, clearDataForSessionContext, put the id on a "wipe again at next start" list because there is no finished signal. Then the id is dropped.

## 4. Every point of "CHECK THESE"
4.1 Restore, sleeping tabs, crash, popups
 Today: createSession (1729) is the one place where a session is built; restore (1493), ensureSession (1755), hibernate (2411), sessionGone (4158) all go through it. Popups: newPopupSession (2431) and newTabInternal (1541).
 Change: contextId from the tab in createSession; inherit in newTabInternal/newPopupSession (a popup MUST have the opener's context, else window.opener breaks). LastLook picture (1461-1482) is keyed by tab id; every account page is its own Tab object, so pictures can't mix. Keep a test for it. LiveBudget.sleepPlan counts tabs, not processes: count each further account process as one more tab against the memory limit only.
 Test: kill app, kill page process, reboot, sleep and wake with 3 accounts; OAuth-style popup.
4.2 Page address -> tab
 Today: tabForPage, tabWithUrl, tabOfTouch, VideoFlow.tabOf find a tab by address. Two accounts on the same address are ambiguous.
 Change: the extension adds the tab's context to its messages (with the "cookies" permission tab.cookieStoreId is "firefox-container-<id>"; check that the permission shows no prompt for a built-in extension), and the look-ups take it. VideoFlow's caches get the account in their keys.
4.3 Downloads and video saving
 Today: GeckoFetcher uses the default login always. First bytes handed over by the page are right (HandedOver), resume and segments are not. HandedStreams is keyed by address only.
 Change: a typed account field in Source, FetchRequest, Rec, StreamSource, StreamRec and both stores (downloads.db version +1, new column, null = first). Fetch for an account: FETCH_FLAGS_ANONYMOUS plus a one-time marker header; a small privileged helper (same kind as kestrel-back) sees the request before cookies are attached, removes the marker and puts it in the account's context. If the helper is missing the request goes out with NO login and fails visibly: never with another account's. Armed per request, off again after use, 60 s safety stop. HandedStreams key includes the account. PhoneBackend refuses account downloads, as it does private ones.
 Must be proven first, as step 1 of the build: if the marker trick doesn't work in the real engine, stop and tell Tj before building the rest.
 Own player: uses no browser cookies today; stays so for every account.
 Test: a file only account B may read, started/paused/resumed/after app restart; redirect; a stream with a login; two accounts, same address, at once.
4.4 Clear data + keep-these-sites
 Today: clearDataFromBaseDomain and clearData(ALL) already reach all accounts; ProfileSites reads host names for every context.
 Change: "clear everything" also clears parked pages; the names stay (the accounts are then signed out), and the text says so. Kept sites keep all their accounts.
4.5 Backup and restore
 Today: whitelisted settings, no cookies. Change: names, ids and sites go in the user's own backup file, checked on reading, merged on restore. Logins are not in it, today neither. Say so on the screen.
4.6 Site permissions: kept per context by the engine, so an account asks again; Kestrel's remembered DRM answer is per host: add the account.
4.7 Shields: per site, shared by all accounts. No change. The blocker runs once for all.
4.8 claude.ai log-out fix (CPF2)
 PROBLEM FOUND: background.js (about 1340-1395) tells ALL claude.ai tabs to switch to an empty memory store on a log-out. With accounts, logging out of one would hit the others' tabs. Change: only tabs with the same cookieStoreId. A request with no tab id: only tabs of an account that can be shown to be the one, otherwise none.
 The Clear-Site-Data header itself only clears the account it came from (read in source; prove on the emulator).
4.9 Preloading: the app's own preconnect opens a connection without cookies: skip it in account tabs (useless there). Page-made prefetch runs in the page's own account.
4.10 App update: the id list and session file are kept; test over the last public release, then downgrade-read of the session file by unit test.
4.11 Private tabs: no chip, no contextId, code path unchanged.

## 5. Order of work, each its own checkpoint
A request + boxes + branch. B lab proof of the engine facts with a debug hook (isolation, own process ends, marker fetch, delete one account): GO/NO-GO. C core model + codecs + tests. D tab wiring. E screen. F downloads. G messages/VideoFlow/CPF2. H clear, backup, permissions, remove. I full tests, labs. J fresh separate review with the diff, the order and the rules; every finding checked in code first. K release per repo rules, record, handoff, report.

## 6. Tests
- core/ unit tests local; :app and :geckoapp only on GitHub Actions (this container can't reach Google's and Mozilla's Maven).
- New emulator lab acclab.py (modelled on cpf2lab.py/lv1lab.py): made-up sites with a login cookie, localStorage, IndexedDB, service worker, a popup sign-in, a log-out with Clear-Site-Data, login-only files with ranges, a login-only stream. Accounts "Red", "Green", "Blue".
- reglab.py old against new: start, page load, tab switch, RAM per process, blocking; plus 0 accounts, 3 accounts closed (must equal 0 accounts), 3 open.
- Not testable here: the real tablet, real sites' logins (claude.ai, Google sign-in in a second account).

## 7. Open risks
Marker fetch (4.3) unproven. cookieStoreId permission unproven. See section 9 for what could sign an account out. RAM with several heavy accounts live on 2 GB.

## 8. The switch screen
Built from Kestrel's own parts: address pill (BottomDock, 44 dp high), SheetHost (rises from the bottom, close by the thumb), label(), iconButton(), chamferSurface(), Pal colours. Framework Views, no animation added, nothing drawn while it is closed. New icon: ic_person.

One account on the site: nothing new on the address bar, exactly as today. Way in: menu tile "Accounts for this site".

Two or more accounts, or a page of an added account (also on other sites reached from it, such as a sign-in page): the account button sits right after the lock.
```
 [lock] (W) Work v   claude.ai/chat/...            [shield 3] [reload]
```
 Round badge with the first letter, then the name. The badge has a colour per account, always together with the name, never colour alone. Name cut at 96 dp (72 dp on narrow windows, 140 dp in the one-row layout). Touch area 44 x at least 48 dp. Hidden while an address is typed (room for typing) and on Home. Never in private tabs. Its look is part of the Shown data class, so nothing is redrawn unless it changed.

Tap it: the sheet.
```
 Accounts on claude.ai                                  X
 Switching doesn't sign anyone out.
 (P) Personal                                        ...
     Ready
 (W) Work                                     tick   ...
     Using now
 (T) Third                                           ...
     Opens where you left off
 +   Add account
```
 Rows 56 dp, the whole row is the button, "..." is its own 48 dp button. Order = the order they were added, always the same place, so the finger learns it. Second line: "Using now", "Ready" (awake), "Opens where you left off" (asleep), or empty (not open in this tab). Kestrel can't know whether a site considers an account signed in, so it never says "signed in" or "signed out".
Many accounts: the sheet grows to 84 % of the screen height and then scrolls; it opens scrolled to the current account. Limit 20 per site, checked in core.

Taps: switch = 2 (button, name), the same with 2 or 20 accounts. No tap-to-toggle with two accounts: the same button must always do the same. Tapping the current account only closes the sheet.

Add account: a small dialog, field "Name for the new account" (filled in with "Account 2"), buttons Add / Cancel. The first time it also has "Name for the account you use now" ("Account 1"). Add opens the site's start page as the new account with the message "Sign in here. Your other accounts stay signed in."
"..." = Rename and Remove account. The first account has only Rename. Names: 1 to 24 characters, trimmed, no control characters; a name twice on one site: "You already use that name on this site."
Remove: title "Remove Work?", text "This signs Work out on this tablet and deletes what claude.ai saved for it here. The account itself isn't deleted. Your other accounts stay signed in.", buttons Remove / Keep.

Getting back to the page you left: tap the name again (it is where it was), or Back when the new page has nothing to go back to.

While it loads
 - Awake page: there at once, like switching tabs.
 - Asleep: its own saved picture first (as sleeping tabs do now), then the page.
 - Never opened here: a plain cover "Opening claude.ai as Work". The old account's page is NEVER left on screen under the new name: button and page change in the same step.
 - Slow: the bar shows the usual progress and the stop button. The account button works all the time; switching back while it loads is immediate, and the last tap wins.
 - No network: awake pages stay usable. Others show Kestrel's normal "no connection" screen, still with the account's name, and load when the network is back. Nothing is deleted and nobody is signed out by a failed load.
 - The engine can't open the account's page: stay where you were, message "Couldn't open Work. Try again." Never open the site as another account instead.
Tab grid card and mini panel: the name of the account in front, under the title.
Reading aloud: button "Account Work on claude.ai. Switch account"; rows say name, state and "selected".

## 9. What could sign an account out on a switch, and what the plan does
| Cause | Found where | Answer |
|---|---|---|
| Sign-in kept only in the open page (sessionStorage) | engine source, section 3 | Page left stays ready like a background tab. LIMIT: once it sleeps (memory short), its process dies or Kestrel is closed, such a site asks again. Sleeping tabs do the same today. Sites that use cookies or local storage are not affected. |
| Cookies without an end date | live in memory for all accounts | Survive every switch and sleep; end when Android ends Kestrel, as today for normal tabs. Test that alpha173 does the same. |
| Engine keeps at most 3000 cookies for ALL accounts and, over 3300, drops the ones not used for 30 days, oldest first (CookieStorage, network.cookie.maxNumber and purgeAge) | engine source | Small risk: an account not opened for a month could lose its sign-in. Raise the limit only when accounts exist (3000 + 1000 per added account, at most 8000); unchanged for everyone else. Test: fill it, oldest account must stay. |
| claude.ai log-out fix hits all tabs | section 4.8 | Same account only. |
| Storage nearly full: the engine may drop the least used site data | to be read: QuotaManager eviction | Cookies are not part of it. Same rule as today; note if accounts make it more likely. |
| Code calls a delete on a switch | - | The switch function may only call show/new page. Unit test plus review point: clear functions are reachable only from Remove account and Clear data. |
| The site itself limits sessions | - | Not in Kestrel's hands. |

## 10. Tests that prove the firm rule (acclab.py, part "switch")
Made-up site with three accounts Red, Green, Blue. Each sign-in leaves its own token in: a lasting cookie, a cookie without an end date, localStorage, IndexedDB, sessionStorage and a service worker. Every page and every request says which account it believes it is; the server writes down address, cookie and claimed account of EVERY request (pages, pictures, fetch, service worker, icon, preload, download).
After each step all three accounts are asked "who am I" by the server and by the page's own storage. Pass = all three right, 0 requests with another account's token, 0 with two, 0 without one after sign-in.
1. 150 switches in a seeded random order. 2. 30 fast switches under 200 ms apart, last tap wins. 3. After sleep (memory short), each account. 4. After the page process is killed, front and background. 5. After the app is closed and after it is killed. 6. After a restart of the emulator. 7. After an update over the installed app: last public release to this one (first account keeps its login), and this one to a rebuilt higher version (all three). 8. Slow server (10 s), switching away and back in the middle. 9. No network, switching among all three, network back. 10. Sign out of Green on the site: Red and Blue stay. 11. Remove Green: Red and Blue stay, Green's storage is gone, also after a restart. 12. Popup and link from each account. 13. 4000 cookies on other sites with Green unused for 31 days (clock moved): all three stay.
For sessionStorage: must hold in 1, 2, 8, 9 while pages are awake; in 3 to 7 write down what alpha173 does for a normal tab and require the same.
Control: a lab build with the account id left out on purpose MUST fail part 1; otherwise the test proves nothing.
Screen checks: 1, 2, 3 and 20 accounts, long names, light and dark, portrait and landscape at the tablet's size, taps counted, button and page never disagree (screenshot at each switch).
Cost: memory of all processes with 1, 2 and 3 accounts awake, then tab closed (back to the start value, account processes gone); CPU over 5 minutes with three accounts asleep or closed against alpha173; time of an awake switch against a normal tab switch.

## 11. Results
### 11.1 Engine proof (run 52043535232, part proof, 2026-12-27 02:30Z, x86_64 emulator, Android 10): GO
36 checks passed. Separate per account: lasting cookie, session cookie, localStorage, sessionStorage, IndexedDB, Cache, service worker. Every account has its own page process (63 to 68 MB PSS for the small lab page); closing an account's tabs ends its process.
Downloads through AccountJar: whole, range and redirect right for all four; 20 at once all right; the mark never reached the site; an account that never signed in got 403; the helper started in 20 ms.
A log-out with Clear-Site-Data in one account and clearDataForSessionContext on one account left the others alone. A private tab knows no account. The extension sees "firefox-container-<our id>" as cookieStoreId (needs the "cookies" permission; no prompt for the built-in extension).
5 checks failed, and all five are the lab's or a missing piece of the app, not the engine's: (1) this build did not save a tab's account yet, so after the kill the saved tab "sign in as green" was loaded again with the ordinary login and signed that in as green (4 of the 5; ACC1c is the fix, the check is run again then); (2) green's localStorage was gone because the app was killed 3 s after the sign-in: the engine writes localStorage to disk with a delay, for every tab. The lab waits longer from now on.

### 11.2 What the emulator lab showed (tools/emu/acclab.py, suite `acc`, runs of 2026-12-27, before the review fixes)
proof 42/42 (a closed account's page process is gone about 28 s after its last page), switch 38/38 (150 random switches, none loaded a page again; 30 in 1.4 s; asleep; every page process killed; app killed; device started again), control: without contextId
the lab sees the logins mix (as it must), clear 39/39, update 16/16 (alpha174 with a login, then this version, then the next one), cost: three added accounts that are not open = the memory of no accounts (345 MB against 341 to 350 MB).
Found and fixed on the way: a site on its own port opened without the port; the Add button of the name dialog could close it without adding; another website typed in an account's tab now opens in a tab of its own.

### 11.3 The separate review (two fresh reviewers, 2026-12-27), every point checked in the code, all real, all fixed
1. BLOCKER: a webRequest event never names the account (`cookieStoreId` there knows Firefox's own containers only, WebRequest.sys.mjs), so the claude.ai log-out fix told the FIRST account's pages when an added account logged out. The account is now
   taken from the tab (`sender.tab.cookieStoreId`). The web tests had put the container into the requests, which the engine never does: corrected.
2. Blocked-request counts went to the first account's page: same cause, same cure.
3. The "page was blocked" icon opened the page with the ordinary login. 4. A switch back to an account whose page stood on another site (a sign-in there) loaded the start page over it. 5. Back from an account's error page emptied its message.
6. A page under the Home screen stayed under it when its account was chosen. 7. A private tab in front when the app ended: the wrong account came to the front of the last tab. 8. An empty tab kept its account after a restart.
9. A video that a site's worker fetched was not offered in an account's tab (now: offered when only one page of the site is awake). 10. The video finder shared what it knew about an address between accounts. 11. Downloads of a removed account say so.
12. TalkBack text of the first account's button. Not settled by reading, now covered: on a slow line the cover went after 15 s and could show the page of the account that was left (it stays up to a minute now; part `extra` looks at the screen).
Known and left: a sign-in link from a mail opens with the first account (paste it into the account's tab instead); a tab emptied with Back closes the pages of its other accounts (their logins stay).

### 11.4 The code that is released (alpha175), after the review fixes
Whole test set green (run 52055273091). Emulator lab: proof 42/42, switch 38/38, control 2/2, links 33/33, clear 39/39, ui 13/13, update 16/16, extra 17/17 (runs 52055271310, 52056151997, 52057037115), cost 12/12: middle of three starts, no added account 369 MB and
2.87 s of processor time in a minute at rest, three added accounts that are not open 365 MB and 2.79 s. Against alpha174 (reg, run 52055298029, four rounds): cold start 2156 against 2199 ms, page loaded 3648 against 3804 ms, memory 583 against 588 MB, processor time of a
page load 1664 against 1647 ms (browser) and 718 against 724 ms (page), tab switch 64.5 against 65.5 ms: no difference beyond the spread.
Part release 7/7 (run 52060313947): the shrunken release build, not one line patched, only by finger: add an account, sign in, a login-only download (the marked request survives R8), app killed, switch. The first release run (52059388531) was cancelled for this before it published anything.
Not tested: the owner's tablet (32-bit ARM), real websites and real accounts; site permissions of two accounts and a backup with accounts only by unit tests and by reading the engine.
