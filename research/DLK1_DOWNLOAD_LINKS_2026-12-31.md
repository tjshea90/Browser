# DLK1: copied video links that answer 403 or 404 elsewhere (2026-12-31)

**The report (owner):** links from the copy symbol of the Save video sheet (new in alpha178, AH3-F38) answer 403 or 404 when they are pasted in a new tab or in the owner's own downloader on a server, while the videos play on their sites and Kestrel saves them.

## Cause (one for both numbers)
- The copied address is exactly the site's own. But many video servers hand a video only to a request that names its player page (`Referer`, often `Origin`). Kestrel's downloader sends both, as the page does (core `MediaHeaders`); an address alone cannot say it.
- 403: the server says no openly. 404: the server hides the refusal as "not there" (or the address was a ticket that has run out).
- It began with alpha178, because the copy symbol is new there. Saving a video inside Kestrel was never affected.
- Seen in the private diagnostics of alpha178: both lists behind the copied links were read with 200 by Kestrel itself.

## What was changed in Kestrel
- `core/media/CopiedLink.kt`: the copied text is the exact address, followed by `#kestrel=1&...`: the player's SITE (Referer and Origin reduced to scheme and host), the page's address without anything named like a sign-in or a ticket, the film's name, its length, the sound's own list when picture and sound are apart, and the kind. A `#` part is never sent to a server, so the text still works everywhere the bare address works. Never a cookie, a password or an Authorization header.
- The copy symbol gives that text; HOLDING the symbol gives the bare address (toast says so). "Copy video address" in the long-press menu stays bare.
- A copied link pasted in Kestrel's address bar opens: a file or an `.m3u8` list in Kestrel's own player with the note's headers; anything that player cannot play opens the page it came from. Only the address bar does this, never a page or another app.
- A DASH picture whose sound is a file of its own is copied as the manifest (the picture's file alone would be a silent film).

## The other half
The owner's downloader reads the note, asks the way the page does, and opens the page itself in a small browser when the address still does not work there. It is another, private repository; nothing of it belongs here.

## Links that can work nowhere else
- tied to the tablet's own connection (IP address) or to a sign-in: the page has to be opened by whoever downloads; a sign-in cannot be handed over on purpose
- a ticket that has run out: copy again, or let the page be opened
- DRM: not at all

## Tests
- `CopiedLinkTest` (build, parse, what is left out of a page's address), `VideoPanelTest` (hold = bare, tap = with note, nothing is downloaded by it)
- lab suite `vs`: the copy symbol on three kinds of player; ANOTHER program on ANOTHER machine (the runner) asks the lab's video server with the bare address (must be refused) and as the note says (must get the list and a part); a copied file link typed in a new tab plays in the player although its server wants the Referer; a disguised stream opens its page
- not tested: the owner's sites themselves

## Results on alpha179 (code 280)
- whole test set (JVM, lint, web tests): run 53027836754, green
- lab `vs` 53029424918: 10 of 10 scenes, no issue: three kinds of player, the bare address refused to the runner, the noted one gives list and part; typed links open
- lab `vdl` 53027842005: all 9 kinds of web video saved whole; lab `dm` 53027844270: ordinary downloads, 5 of 5
- lab `reg` 53027839434 against the release before (4 rounds): cold start 1979 ms (was 2018), page loaded 3436 (3423), memory 571 MB (576), tab switch 60 ms (56), all inside the usual spread; the lists still block
