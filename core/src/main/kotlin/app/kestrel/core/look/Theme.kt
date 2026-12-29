package app.kestrel.core.look

/** The outline every button, field, card and sheet of the browser has ([Theme.shape]). [CUT] is the first look's. */
enum class Shape {
    /** 45 degree cut corners, top left and bottom right. */ CUT,
    /** Softly rounded on all sides. */ ROUND,
    /** Fully round ends on low things, large round corners on cards. */ PILL,
    /** Almost square. */ SQUARE,
    /** Two large round corners (top left, bottom right), the others small. */ LEAF;

    /** The corner radius that stands for a cut of [cut] (any unit). */
    fun radius(cut: Float): Float = when (this) { CUT -> cut; ROUND -> cut * 1.25f; PILL -> cut * 2.4f; SQUARE -> cut * 0.3f; LEAF -> cut * 1.9f }
}

/** ARGB numbers of a look's regular (not private) skin; the names are the ones of the app's palette. */
class Colours(
    val windowBg: Int, val chromeBg: Int, val fg: Int, val muted: Int, val pill: Int, val divider: Int,
    val accent: Int, val accentHi: Int, val deep: Int, val accentOn: Int, val danger: Int, val dangerOn: Int, val warn: Int, val ok: Int, val card: Int, val scrim: Int,
    /** The one-hand panel: its ground, its keys, its special keys, a picture's place holder. */
    val panel: Int, val key: Int, val keySpecial: Int, val keyPicked: Int,
)

/**
 * THM1: one look of the browser: colours, shape, and where its bars are to begin with. Numbers only: no picture, no font file, nothing that costs anything while it is not in use.
 * [glow]: gloss, breathing glow and Home's flames; only the first look has them, the others draw fewer frames.
 */
class Theme(
    /** What is saved: never change one. */ val id: String, val title: String, val about: String,
    val light: Boolean, val shape: Shape, val glow: Boolean, val colours: Colours, val layout: Layout,
    /** The wordmark on Home in spaced capitals (first look) or as a plain word. */ val spacedName: Boolean = false,
    /** Where the middle of Home's logo and field sits, as a part of the height. */ val homeAt: Float = 0.44f,
)

object Themes {
    private fun c(rgb: Long): Int = rgb.toInt()

    /** The look since the first version, to the last pixel. These numbers repeat the app's resources (a test compares them); they are used for the picker's little pictures only. */
    val KESTREL = Theme(
        "kestrel", "Kestrel", "Glossy black and neon blue with cut corners. Everything at the bottom. The look you know.", light = false, shape = Shape.CUT, glow = true, spacedName = true,
        colours = Colours(c(0xFF000000), c(0xFF04090C), c(0xFFE6F8FF), c(0xFF7FA3B3), c(0xFF0A1820), c(0xFF12384A), c(0xFF14D4F8), c(0xFF36E6F2), c(0xFF0284B0), c(0xFF001018),
            c(0xFFFF5C7A), c(0xFFFFFFFF), c(0xFFFFB84D), c(0xFF4DE3A5), c(0xFF07121A), c(0xCC000308), c(0xF2000000), c(0xFF0A1218), c(0xFF16232C), c(0xFF16303A)),
        layout = Layout(),
    )

    val DAYLIGHT = Theme(
        "daylight", "Daylight", "Light and calm, softly rounded. One bar at the top, like on a computer.", light = true, shape = Shape.ROUND, glow = false, homeAt = 0.34f,
        colours = Colours(c(0xFFF4F6F9), c(0xFFFFFFFF), c(0xFF17202B), c(0xFF55616F), c(0xFFE9EDF3), c(0xFFD2D9E2), c(0xFF2A59D1), c(0xFF1C45B0), c(0xFF8FA6DA), c(0xFFFFFFFF),
            c(0xFFB3261E), c(0xFFFFFFFF), c(0xFF875100), c(0xFF1B6B3A), c(0xFFFFFFFF), c(0x8010161F), c(0xF7FFFFFF), c(0xFFE9EDF3), c(0xFFD5DDE8), c(0xFFDCE6FA)),
        layout = Layout(address = Edge.TOP, buttons = Edge.TOP, oneRow = true),
    )

    val GRAPHITE = Theme(
        "graphite", "Graphite", "Quiet dark grey, flat and round. One slim bar at the bottom: the most room for the page.", light = false, shape = Shape.PILL, glow = false,
        colours = Colours(c(0xFF141517), c(0xFF1F2124), c(0xFFF0F1F3), c(0xFFA9AEB6), c(0xFF2E3136), c(0xFF3C4047), c(0xFFC2E56C), c(0xFFDDF59F), c(0xFF6E7F45), c(0xFF1A2006),
            c(0xFFFF8F86), c(0xFF2A0503), c(0xFFF2C063), c(0xFF8FD19E), c(0xFF1F2124), c(0xB3000000), c(0xF21A1C1F), c(0xFF2E3136), c(0xFF3C4047), c(0xFF3A4230)),
        layout = Layout(oneRow = true, size = BarSize.SMALL),
    )

    val EMBER = Theme(
        "ember", "Ember", "Warm black and amber, straight edges. Address at the top, big buttons with their names at the bottom.", light = false, shape = Shape.SQUARE, glow = false, homeAt = 0.38f,
        colours = Colours(c(0xFF17100B), c(0xFF23180F), c(0xFFFBEFE3), c(0xFFC7AB95), c(0xFF35261B), c(0xFF4D3828), c(0xFFFFA53D), c(0xFFFFC880), c(0xFFA8641F), c(0xFF241300),
            c(0xFFFF8576), c(0xFF2A0503), c(0xFFFFD166), c(0xFF9BD08A), c(0xFF271B12), c(0xCC0B0603), c(0xF21C130C), c(0xFF35261B), c(0xFF4D3828), c(0xFF573A1C)),
        layout = Layout(address = Edge.TOP, buttons = Edge.BOTTOM, names = true),
    )

    val TIDE = Theme(
        "tide", "Tide", "Deep sea blue and mint, leaf shapes. Address at the top, the buttons down the left side.", light = false, shape = Shape.LEAF, glow = false, homeAt = 0.40f,
        colours = Colours(c(0xFF06161F), c(0xFF0B222E), c(0xFFE4F6F4), c(0xFF93B9C0), c(0xFF143541), c(0xFF214957), c(0xFF5CE0B8), c(0xFFA5F3DC), c(0xFF2A8C78), c(0xFF03241B),
            c(0xFFFF8A8A), c(0xFF2A0503), c(0xFFFFC66B), c(0xFF7BE0A0), c(0xFF0D2733), c(0xCC020B10), c(0xF2081C26), c(0xFF143541), c(0xFF214957), c(0xFF1B4C4A)),
        layout = Layout(address = Edge.TOP, buttons = Edge.LEFT),
    )

    val ALL: List<Theme> = listOf(KESTREL, DAYLIGHT, GRAPHITE, EMBER, TIDE)
    val DEFAULT: Theme get() = KESTREL

    /** Unknown or missing = the first look. */
    fun of(id: String?): Theme = ALL.firstOrNull { it.id == id } ?: DEFAULT

    /** WCAG contrast of two opaque colours. */
    fun contrast(a: Int, b: Int): Double { val x = lum(a); val y = lum(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }
    private fun lum(c: Int): Double {
        fun ch(v: Int): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4) }
        return 0.2126 * ch((c shr 16) and 255) + 0.7152 * ch((c shr 8) and 255) + 0.0722 * ch(c and 255)
    }
}
