package app.kestrel.core.look

/**
 * A [Layout] as one line of text for the app's own preferences and the backup file: `1;a=t;b=l;o=0;s=n;n=1;bar=back,fwd,...;in=shields;menu=...;off=...;home=...`.
 * Reading never fails: a part that is missing or not understood keeps the value of [base] (the look's own layout), an unknown name is left out, and [Layout.fixed] puts the rest right. Text that is not ours at all
 * (no version mark, far too long) gives [base] as it is.
 */
object LayoutCodec {
    private const val VERSION = "1"
    private const val MAX_CHARS = 2000

    fun encode(l: Layout): String = listOf(
        VERSION, "a=" + l.address.code, "b=" + l.buttons.code, "o=" + bit(l.oneRow), "s=" + l.size.code, "n=" + bit(l.names),
        "bar=" + l.bar.joinToString(",") { it.code }, "in=" + Feature.IN_ADDRESS.filter { it in l.inAddress }.joinToString(",") { it.code },
        "menu=" + l.menu.joinToString(",") { it.code }, "off=" + Feature.MENU_ORDER.filter { it in l.menuOff }.joinToString(",") { it.code },
        "home=" + HomePart.values().filter { it in l.homeOff }.joinToString(",") { it.code },
    ).joinToString(";")

    fun decode(text: String?, base: Layout): Layout {
        if (text.isNullOrEmpty() || text.length > MAX_CHARS) return base
        val parts = text.split(';')
        if (parts[0].trim() != VERSION) return base
        val m = HashMap<String, String>()
        for (p in parts.drop(1)) { val i = p.indexOf('='); if (i > 0) m[p.substring(0, i).trim()] = p.substring(i + 1).trim() }
        fun features(key: String): List<Feature>? = m[key]?.let { v -> v.split(',').mapNotNull { Feature.of(it.trim()) } }
        fun edge(key: String): Edge? = m[key]?.let { c -> Edge.values().firstOrNull { it.code == c } }
        fun flag(key: String): Boolean? = when (m[key]) { "1" -> true; "0" -> false; else -> null }
        return Layout(
            address = edge("a")?.takeIf { it == Edge.TOP || it == Edge.BOTTOM } ?: base.address,
            buttons = edge("b") ?: base.buttons,
            oneRow = flag("o") ?: base.oneRow,
            size = m["s"]?.let { c -> BarSize.values().firstOrNull { it.code == c } } ?: base.size,
            names = flag("n") ?: base.names,
            bar = features("bar")?.takeIf { l -> l.any { it.onBar && it != Feature.ADDRESS } } ?: base.bar,       // an empty bar is a damaged one
            inAddress = features("in")?.toSet() ?: base.inAddress,
            menu = features("menu") ?: base.menu,
            menuOff = features("off")?.toSet() ?: base.menuOff,
            homeOff = m["home"]?.let { v -> v.split(',').mapNotNull { c -> HomePart.values().firstOrNull { it.code == c.trim() } }.toSet() } ?: base.homeOff,
        ).fixed()
    }

    private fun bit(b: Boolean) = if (b) "1" else "0"
}
