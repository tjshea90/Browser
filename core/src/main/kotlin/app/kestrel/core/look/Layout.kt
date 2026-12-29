package app.kestrel.core.look

/**
 * THM1 (owner 2026-12-29: "allow me to move features of the browser around, add or remove features"): WHERE the browser's own buttons are and which of them show. Plain data without Android, so every rule here is
 * unit tested. What a button DOES is not in here: a layout only says where it is.
 */
enum class Edge(val code: String) { TOP("t"), BOTTOM("b"), LEFT("l"), RIGHT("r") }

enum class BarSize(val code: String, val dp: Int) { SMALL("s", 48), NORMAL("n", 56), LARGE("l", 64) }

/** Parts of the Home screen that can be hidden (the search field itself cannot). */
enum class HomePart(val code: String) { BRAND("brand"), PINS("pins"), BLOCKED("blocked"), ART("art") }

/**
 * Everything of the browser that can sit on a bar or in the menu. [code] is what is saved: never change one. [short] is the name under a button.
 * [ADDRESS] is the address field itself as a place in the button list: with everything in one row the buttons before it are left of the address, the others right of it.
 */
enum class Feature(val code: String, val label: String, val short: String, val onBar: Boolean = true) {
    BACK("back", "Back", "Back"),
    FORWARD("fwd", "Forward", "Forward"),
    HOME("home", "Home", "Home"),
    ADDRESS("addr", "Address bar", ""),
    NEW_TAB("new", "New tab", "New tab"),
    TABS("tabs", "Tabs", "Tabs"),
    VIDEO("video", "Download video", "Video"),
    MENU("menu", "Menu", "Menu"),
    RELOAD("reload", "Reload", "Reload"),
    SHIELDS("shields", "Shields", "Shields"),
    PRIVATE_TAB("private", "New private tab", "Private"),
    FIND("find", "Find in page", "Find"),
    SHARE("share", "Share", "Share"),
    ADD_BOOKMARK("star", "Add bookmark", "Add"),
    DESKTOP("desktop", "Desktop site", "Desktop"),
    BOOKMARKS("marks", "Bookmarks", "Saved"),
    HISTORY("history", "History", "History"),
    DOWNLOADS("downloads", "Downloads", "Files"),
    SETTINGS("settings", "Settings", "Settings"),
    ACCOUNTS("accounts", "Accounts on this site", "", onBar = false),
    PHONE("phone", "Phone helper", "", onBar = false),
    RELOAD_FRESH("fresh", "Reload without cache", "", onBar = false),
    REFRESH_SCREEN("redraw", "Refresh screen", "", onBar = false),
    MISSING_PARTS("paint", "Parts of the page are missing", "", onBar = false),
    DIAGNOSTICS("diag", "Diagnostics", "", onBar = false),
    UPDATES("updates", "Updates", "", onBar = false),
    CLOSE_ALL("closeall", "Close all tabs", "", onBar = false);

    companion object {
        private val byCode = values().associateBy { it.code }
        fun of(code: String): Feature? = byCode[code]

        /** The menu as it always was, top to bottom. */
        val MENU_ORDER: List<Feature> = listOf(NEW_TAB, PRIVATE_TAB, FIND, SHARE, ADD_BOOKMARK, DESKTOP, ACCOUNTS, BOOKMARKS, HISTORY, DOWNLOADS, PHONE, RELOAD_FRESH, REFRESH_SCREEN, MISSING_PARTS, SETTINGS, DIAGNOSTICS, UPDATES, CLOSE_ALL)

        /** Not in the menu as long as they are on a bar; when they are on none they come up in the menu by themselves, so nothing that was there is ever lost. */
        val AUTO_MENU: List<Feature> = listOf(BACK, FORWARD, HOME, TABS, RELOAD, SHIELDS)

        /** What may sit inside the address field. */
        val IN_ADDRESS: List<Feature> = listOf(SHIELDS, RELOAD)

        /** The bar as it always was. */
        val BAR_ORDER: List<Feature> = listOf(BACK, FORWARD, HOME, ADDRESS, NEW_TAB, TABS, VIDEO, MENU)
    }
}

data class Layout(
    val address: Edge = Edge.BOTTOM,
    val buttons: Edge = Edge.BOTTOM,
    /** Address and buttons share one row when they are on the same edge and there is room (a wide window always does). */
    val oneRow: Boolean = false,
    val size: BarSize = BarSize.NORMAL,
    /** The button's name under its icon. */
    val names: Boolean = false,
    val bar: List<Feature> = Feature.BAR_ORDER,
    val inAddress: Set<Feature> = Feature.IN_ADDRESS.toSet(),
    val menu: List<Feature> = Feature.MENU_ORDER,
    val menuOff: Set<Feature> = emptySet(),
    val homeOff: Set<HomePart> = emptySet(),
) {
    /** The buttons, without the mark for the address field. */
    val barButtons: List<Feature> get() = bar.filter { it != Feature.ADDRESS }
    val beforeAddress: List<Feature> get() = bar.takeWhile { it != Feature.ADDRESS }
    val afterAddress: List<Feature> get() = bar.drop(beforeAddress.size + 1)

    /** Features that would be nowhere otherwise: the menu shows them. */
    val autoMenu: List<Feature> get() = Feature.AUTO_MENU.filter { it !in bar && it !in inAddress }

    fun shows(p: HomePart): Boolean = p !in homeOff

    /** The menu is the one the app always had. */
    val menuAsBuilt: Boolean get() = menuOff.isEmpty() && menu == Feature.MENU_ORDER && autoMenu.isEmpty()

    /** The menu's entries in the chosen order. [there]: the ones that make sense now; [hot]: the ones among them that stand first whatever was chosen (an update that waits, a video to save). What is on no bar comes right before Settings. */
    fun menuFor(there: List<Feature>, hot: Set<Feature>): List<Feature> {
        val out = ArrayList(there.filter { it in hot })
        for (f in menu) {
            if (f == Feature.SETTINGS) out.addAll(autoMenu.filter { it in there })
            if (f in there && f !in hot && f !in menuOff) out.add(f)
        }
        return out
    }

    /**
     * The same layout with everything put right that a damaged or hand-made one could have wrong: the Menu button is always on the bar, Settings is always in the menu, the address has its place exactly once,
     * nothing twice, nothing on a bar that cannot be there, at most [MAX_BUTTONS] buttons, the address field at the top or the bottom only.
     */
    fun fixed(): Layout {
        val seen = LinkedHashSet<Feature>()
        for (f in bar) if (f.onBar) seen.add(f)
        val b = ArrayList(seen)
        if (Feature.MENU !in b) b.add(Feature.MENU)
        if (Feature.ADDRESS !in b) b.add(b.takeWhile { it == Feature.BACK || it == Feature.FORWARD || it == Feature.HOME || it == Feature.RELOAD }.size, Feature.ADDRESS)
        while (b.size > MAX_BUTTONS + 1) b.removeAt(b.indexOfLast { it != Feature.MENU && it != Feature.ADDRESS })
        val m = ArrayList(LinkedHashSet(menu.filter { it in Feature.MENU_ORDER }))
        // an entry this list does not know (a newer version of the app has one more) goes where it stands by default: after the nearest entry before it
        for ((i, f) in Feature.MENU_ORDER.withIndex()) if (f !in m) {
            val before = Feature.MENU_ORDER.subList(0, i).lastOrNull { it in m }
            m.add(if (before == null) 0 else m.indexOf(before) + 1, f)
        }
        return copy(
            address = if (address == Edge.TOP || address == Edge.BOTTOM) address else Edge.BOTTOM,
            bar = b, inAddress = inAddress.filter { it in Feature.IN_ADDRESS }.toSet(),
            menu = m, menuOff = menuOff.filter { it in Feature.MENU_ORDER && it != Feature.SETTINGS }.toSet(),
        )
    }

    // ---- what the editor does

    fun canAdd(): Boolean = barButtons.size < MAX_BUTTONS
    fun addButton(f: Feature): Layout = if (!f.onBar || f in bar || !canAdd()) this else {
        val at = bar.indexOf(Feature.MENU)
        copy(bar = if (at == bar.size - 1) bar.dropLast(1) + f + Feature.MENU else bar + f).fixed()
    }
    fun canRemove(f: Feature): Boolean = f != Feature.MENU && f != Feature.ADDRESS && f in bar
    fun removeButton(f: Feature): Layout = if (!canRemove(f)) this else copy(bar = bar - f).fixed()
    fun moveButton(from: Int, to: Int): Layout = copy(bar = moved(bar, from, to)).fixed()
    fun moveMenu(from: Int, to: Int): Layout = copy(menu = moved(menu, from, to)).fixed()
    fun showInMenu(f: Feature, on: Boolean): Layout = copy(menuOff = if (on) menuOff - f else menuOff + f).fixed()
    fun showInAddress(f: Feature, on: Boolean): Layout = copy(inAddress = if (on) inAddress + f else inAddress - f).fixed()
    fun showOnHome(p: HomePart, on: Boolean): Layout = copy(homeOff = if (on) homeOff - p else homeOff + p)

    /** What can still be put on the bar. */
    val addable: List<Feature> get() = Feature.values().filter { it.onBar && it !in bar }

    companion object {
        const val MAX_BUTTONS = 10
        private fun moved(l: List<Feature>, from: Int, to: Int): List<Feature> {
            if (from !in l.indices || to !in l.indices || from == to) return l
            val out = ArrayList(l); out.add(to, out.removeAt(from)); return out
        }
    }
}

/** How the bars are stacked for a window of a given width. */
object BarMath {
    enum class Stack { /** address row and button row on one edge */ TWO_ROWS, /** everything in one row */ ONE_ROW, /** address and buttons on different edges */ APART }

    /** From this window width on everything shares one row (as since the first version). */
    const val WIDE_DP = 760
    /** A button in a narrow one-row bar, and the least the address keeps there. */
    const val TIGHT_DP = 44
    const val MIN_ADDRESS_DP = 220
    const val WIDE_BUTTON_DP = 52
    const val WIDE_NAMED_DP = 66

    fun stack(l: Layout, widthDp: Int): Stack = when {
        l.address != l.buttons -> Stack.APART
        widthDp >= WIDE_DP -> Stack.ONE_ROW
        l.oneRow && widthDp - l.barButtons.size * TIGHT_DP - 16 >= MIN_ADDRESS_DP -> Stack.ONE_ROW
        else -> Stack.TWO_ROWS
    }

    /** Names need width: not in a narrow one-row bar. */
    fun namesShown(l: Layout, widthDp: Int): Boolean = l.names && (widthDp >= WIDE_DP || stack(l, widthDp) != Stack.ONE_ROW)

    /** Height of the row (width of the side strip) that holds the buttons. */
    fun buttonBarDp(l: Layout, widthDp: Int): Int = if (!namesShown(l, widthDp)) l.size.dp else maxOf(l.size.dp + 8, 60)
    fun addressDp(l: Layout): Int = l.size.dp

    fun oneRowButtonDp(l: Layout, widthDp: Int): Int = if (widthDp < WIDE_DP) TIGHT_DP else if (l.names) WIDE_NAMED_DP else WIDE_BUTTON_DP

    /** Height of one button in the side strip: they share the height, never larger than 68 dp (76 with names). A very low window (a small split screen, the keyboard up while the tablet is held sideways) makes them lower, so that every one of them, the Menu button above all, stays on the screen. */
    fun sideButtonDp(l: Layout, heightDp: Int): Int = (heightDp / maxOf(1, l.barButtons.size)).coerceIn(22, if (l.names) 76 else 68)
}
