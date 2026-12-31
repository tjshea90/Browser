package app.kestrel.browser.data

import android.content.Context
import app.kestrel.core.account.SiteAccounts
import app.kestrel.core.clear.KeepSites
import app.kestrel.core.filter.Psl

/**
 * ACC1: the owner's list of website accounts (core [SiteAccounts]) in the app's private preferences. Read once per process, then a field read; changes come from the UI thread only. Nothing of it goes into a log, the diagnostics or
 * anything the app sends: names and sites are private. An empty list writes nothing at all.
 */
object Accounts {
    const val KEY = "site_accounts"
    @Volatile private var list: SiteAccounts? = null

    @Synchronized fun get(ctx: Context): SiteAccounts = list ?: SiteAccounts.decode(Prefs.get(ctx).siteAccounts).also { list = it }   // AH3 F20: a read on another thread must not put an older list over one just saved

    @Synchronized fun set(ctx: Context, l: SiteAccounts) { if (l === get(ctx)) return; list = l; Prefs.get(ctx).siteAccounts = l.encode() }

    /** The preferences were changed from outside (a restored backup). */
    @Synchronized fun reload() { list = null }

    /** A saved tab names account [id]: true when it is in the list; one the list has lost is taken in again (its logins are still in the engine), one that was removed is not. */
    fun known(ctx: Context, id: String, site: String?): Boolean {
        if (get(ctx).byId(id) != null) return true
        set(ctx, get(ctx).adopt(id, site))
        return get(ctx).byId(id) != null
    }

    /** What the account button, the tab card and the one-hand panel show for a page: the account's name, or null while the site has one account only. */
    fun shownName(ctx: Context, url: String, account: String?): String? {
        val l = get(ctx)
        if (account == null && l.isEmpty) return null
        return l.buttonName(KeepSites.siteOf(Psl.default, url), account)
    }

    /** The place of [account] in the list of its site (0 = the first account): its colour. */
    fun place(ctx: Context, url: String, account: String?): Int {
        if (account == null) return 0
        val l = get(ctx); val site = l.byId(account)?.site ?: return 0
        return l.linesFor(site).indexOfFirst { it.id == account }.coerceAtLeast(0)
    }
}
