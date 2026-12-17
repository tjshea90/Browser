# FAV1 - Pinned sites on Home and Google search suggestions (owner 2026-12-17)

## Pins (FAV1a/b)
- Up to 5 round tiles under the Home search field (Brave's "Favorites" row): site icon in a light disc, or a coloured first letter until an icon is known; name under it.
- "+" tile (Add) while fewer than 5: a dialog with Name (optional) and Address; it starts from the page under Home when Home is laid over a page. The address goes through Omnibox.resolve and must be http(s).
- Long press a tile: Edit, Move left, Move right, Remove.
- Storage: one setting `home_pins` (title TAB url per line, core `Pins.encode/decode`, tested), backed up with the other settings.
- Icons (`ui/PinIcons`): the site's /apple-touch-icon.png, else /favicon.ico, fetched once on the low-priority network lane when the pin appears, max 300 KB, scaled to 96 px, kept in files/pin-icons; a site with none is marked and never asked again; offline means try at the next app start.
- Private tab Home: pins show and open, nothing is added, changed or fetched.
- Hidden while the suggestion list is open (the list needs the room).

## Google suggestions (FAV1c)
- `https://suggestqueries.google.com/complete/search?client=firefox&ie=utf-8&oe=utf-8&hl=en&q=...` (JSON `["q",["s1",...]]`, core `GoogleSuggest.parse`, tested).
- Asked ~150 ms after the 70 ms typing pause (so ~220 ms after the last key), on its own normal-priority thread (`net/GoogleSuggestClient`), one request at a time, only the newest text (older ones are dropped before they are sent), 2.5 s timeouts, 64 KB cap. Failure = no Google rows, nothing shown.
- Cache: 32 queries for 10 minutes; a longer text shows the shorter text's rows that still fit at once.
- Never: in a private tab, with Settings > Search > "Search suggestions from Google" off, for text that looks like an address (`GoogleSuggest.worthAsking`).
- List order: typed text, best history/bookmark site, up to 5 Google searches (search icon, grey), up to 3 more sites.
- Nothing else changes: the history lookup still runs on Io.fast exactly as before and draws first.

## Not measured
- Not run on the MT8168 tablet by Claude: the before/after speed of typing and of Home has to be seen there. The code adds no work while a page loads (it only runs while a field has the keyboard, or when Home is shown).
