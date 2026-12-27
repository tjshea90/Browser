package app.kestrel.core.account

/** What [AccountPages] needs to know of a page (the app's Tab). */
interface AccountPage {
    val id: Long
    /** The added account this page is signed in with; null = the ordinary login. */
    var account: String?
    /** Pages with the same group are ONE tab on the screen, one page per account; 0 = a tab with one page (every tab, until an account is switched in it). */
    var group: Long
    /** Another page of its group is in front of it. */
    var behind: Boolean
    /** The page of this group that was left when this one was brought up (Back at the start of this page's history goes there); 0 = none. RAM only. */
    var backTo: Long
}

/**
 * ACC1 (owner 2026-12-27: "tap one, and the tab opens the site as that account", "Switching accounts should not log out of any account, only allow for switching back and forth"): one tab on the screen holds one page for each
 * account that was used in it. The page that is left on a switch is not closed: a site may keep its sign-in only in the open page (sessionStorage), and the engine's saved page state does not hold that. It becomes a background
 * page like any background tab and sleeps by the same rules (LiveBudget). Pure list logic, no Android; the list is the app's own tab list, pages of one tab need not stand next to each other in it.
 */
object AccountPages {
    /** What the person sees as tabs: one page for each tab, a tab keeps its place in the list whichever of its pages is in front. */
    fun <T : AccountPage> front(all: List<T>): List<T> {
        if (all.none { it.behind }) return all
        val out = ArrayList<T>(all.size); val done = HashSet<Long>()
        for (x in all) if (x.group == 0L) out.add(x) else if (done.add(x.group)) out.add(frontOf(all, x))
        return out
    }

    /** The page in front of the tab [p] belongs to. */
    fun <T : AccountPage> frontOf(all: List<T>, p: T): T = if (!p.behind) p else all.firstOrNull { it.group == p.group && !it.behind } ?: p

    /** All pages of the tab [p] belongs to, [p] included. */
    fun <T : AccountPage> pagesOf(all: List<T>, p: T): List<T> = if (p.group == 0L) listOf(p) else all.filter { it.group == p.group }

    /** The page of [account] in the same tab as [p], or null: it has to be made ([join]). */
    fun <T : AccountPage> pageOf(all: List<T>, p: T, account: String?): T? = pagesOf(all, p).firstOrNull { it.account == account }

    /** [fresh] becomes one more page of [p]'s tab, still behind. */
    fun <T : AccountPage> join(p: T, fresh: T) { if (p.group == 0L) p.group = p.id; fresh.group = p.group; fresh.behind = true }

    /** [p] comes to the front of its tab. Called for EVERY page that is shown; a tab with one page costs one comparison. */
    fun <T : AccountPage> toFront(all: List<T>, p: T) { if (p.group == 0L) return; for (x in all) if (x.group == p.group) x.behind = x !== p }

    /** The person went from [from] to [to] (same tab): Back at the start of [to] returns to [from]. Each page is in the trail once at most, so Back always comes to an end. */
    fun <T : AccountPage> switched(all: List<T>, from: T, to: T) {
        if (from === to || from.group == 0L || from.group != to.group) return
        for (x in all) if (x !== to && x.group == to.group && x.backTo == to.id) x.backTo = to.backTo.let { if (it == x.id) 0L else it }
        to.backTo = from.id
    }

    /** Where Back goes when [p] has nothing more to go back to; null = what Back always did. */
    fun <T : AccountPage> back(all: List<T>, p: T): T? = if (p.group == 0L || p.backTo == 0L) null else all.firstOrNull { it.id == p.backTo && it.group == p.group && it !== p }

    /** Back goes from [p] to [to]: the way is used up, so that Back does not go round in circles. */
    fun <T : AccountPage> wentBack(p: T, to: T) { p.backTo = 0L; if (to.backTo == p.id) to.backTo = 0L }

    /** [gone] was taken out of [all]: what is left of its tab. Returns the page that comes to the front of that tab instead, or null when [gone] was not in front or was the tab's only page. */
    fun <T : AccountPage> closed(all: List<T>, gone: T): T? {
        if (gone.group == 0L) return null
        val left = all.filter { it.group == gone.group && it !== gone }
        for (x in left) if (x.backTo == gone.id) x.backTo = gone.backTo.let { if (it == x.id) 0L else it }
        val next = if (gone.behind || left.isEmpty()) null else left.firstOrNull { it.id == gone.backTo } ?: left.last()
        if (next != null) for (x in left) x.behind = x !== next
        if (left.size == 1) { left[0].group = 0L; left[0].behind = false; left[0].backTo = 0L }
        return next
    }

    /** After a restore (the saved list may be damaged, or miss tabs): every tab has exactly one page in front, at most one page for each account, and a tab with one page is an ordinary tab. [selected] is in front of its tab. */
    fun <T : AccountPage> repair(all: List<T>, selected: Long) {
        for ((_, g) in all.filter { it.group != 0L }.groupBy { it.group }) {
            val seen = HashSet<String>(); val keep = ArrayList<T>()
            for (x in g.sortedByDescending { it.id == selected }) { if (seen.add(x.account ?: "")) keep.add(x) else { x.group = 0L; x.behind = false } }
            if (keep.size == 1) { keep[0].group = 0L; keep[0].behind = false; continue }
            val f = keep.firstOrNull { it.id == selected } ?: keep.firstOrNull { !it.behind } ?: keep[0]
            for (x in keep) x.behind = x !== f
        }
        for (x in all) if (x.group == 0L) x.behind = false
    }
}

/** Which account a page opens in. */
object AccountRules {
    /** A link, a form, a popup, "open in new tab": always the account of the page it is on (the engine demands it for a popup, and a sign-in that runs over several sites must stay together). */
    fun forLink(opener: String?): String? = opener

    /**
     * An address the person asked for themselves (typed, a bookmark, a pin, the history) in a tab of [account]: a page of the account's own site, or of the site that is showing, stays in the account; any other site opens with
     * the ordinary login, or every other website would look signed out in this tab.
     * @param accountSite the site the account was added on, [showing] the site of the page now, [target] the site of the new address (null = not a website)
     */
    fun forAddress(account: String?, accountSite: String?, showing: String?, target: String?): String? = when {
        account == null || target == null -> account
        accountSite != null && target in SignInFamily.of(accountSite) -> account
        showing != null && target in SignInFamily.of(showing) -> account
        else -> null
    }
}
