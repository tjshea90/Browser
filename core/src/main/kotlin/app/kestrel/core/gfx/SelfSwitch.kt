package app.kestrel.core.gfx

import app.kestrel.core.a11y.PageA11y

/**
 * DSW1a (owner 2026-12-12: "I never changed drawing to the processor. It must have been either an auto tune test or update"; research/SELF_SWITCH_2026-12-12.md).
 *
 * Two of Kestrel's start safety nets change a choice by themselves: the graphics chip is switched off (DrawTrial / GeckoPrefs.trialSwitchedOff, landing on the PROCESSOR) and the engine's accessibility is
 * put back to Always on (PageA11y.atStart gave up). Both are meant for a graphics driver or an engine preference that stops the app from opening. On 2026-12-12 both fired together between 05:05 and 05:43 UTC
 * and the owner never learned of it: animations ran at half speed for 10 hours and looked like a regression. This object decides the ONE message the browser shows about such a switch, and what its
 * button puts back. Pure Kotlin so the rules are tested on the JVM; the Android side reads and writes the saved values.
 */
object SelfSwitch {
    /** [key] is remembered once the person has answered, so the same switch is never asked about twice; a new switch has a new time ([notice]'s switchedAt) and asks again, even with the same reason. */
    data class Notice(val key: String, val title: String, val lines: List<String>, val drawing: Boolean, val a11y: Boolean)

    /** What the button puts back: the graphics chip with the fixes (Kestrel's default) and the accessibility choice from before the switch (Automatic when it is not known). */
    data class PutBack(val labSoft: Boolean, val trial: Int, val a11yMode: Int?)

    /** The drawing reason: the trial's own sentence, else the note Settings shows (the paint-report fall back writes only the note). Empty = drawing did not change by itself. */
    fun drawReason(labSoft: Boolean, trial: Int, drawWhy: String, drawNote: String): String =
        if (DrawGuard.mode(labSoft, trial) != DrawGuard.Mode.PROCESSOR) "" else drawWhy.ifEmpty { drawNote }

    fun a11yReason(a11yMode: Int, a11yWhy: String): String = if (a11yMode == PageA11y.ON) a11yWhy else ""

    fun notice(labSoft: Boolean, trial: Int, drawWhy: String, drawNote: String, a11yMode: Int, a11yWhy: String, switchedAt: Long, toldKey: String): Notice? {
        val d = drawReason(labSoft, trial, drawWhy, drawNote)
        val a = a11yReason(a11yMode, a11yWhy)
        if (d.isEmpty() && a.isEmpty()) return null
        val key = Integer.toHexString(("$d|$a|$switchedAt").hashCode())
        if (key == toldKey) return null
        val lines = ArrayList<String>()
        if (d.isNotEmpty()) lines.add("How pages are drawn: Kestrel switched to the PROCESSOR by itself. Moving pages are about half as smooth this way (Auto-tune measured 33 against 64 pictures a second). Why: " + sentence(d))
        if (a.isNotEmpty()) lines.add("Page accessibility: Kestrel put it back to Always on by itself. The engine then builds a second copy of every page for accessibility apps, which costs time. Why: " + sentence(a))
        lines.add("This is a safety net for a graphics driver or setting that stops Kestrel from opening. Kestrel opens normally now, so you can put your choices back: Kestrel restarts once (your tabs come back).")
        val title = if (d.isNotEmpty() && a.isNotEmpty()) "Kestrel changed two settings by itself" else "Kestrel changed a setting by itself"
        return Notice(key, title, lines, d.isNotEmpty(), a.isNotEmpty())
    }

    /** [before] = the accessibility choice saved when the switch happened (-1 = not known: switched by an older version). Always on is never put back as "before": the person had another choice or none. */
    fun putBack(n: Notice, before: Int): PutBack {
        val (soft, trial) = DrawGuard.valuesOf(1)
        val a11y = if (!n.a11y) null else if (before in PageA11y.AUTO..PageA11y.MAX && before != PageA11y.ON) before else PageA11y.AUTO
        return PutBack(soft, trial, a11y)
    }

    /** The diagnostics line (the upload's snapshot): which choices are saved now and, when one changed by itself, why. */
    fun diagLine(labSoft: Boolean, trial: Int, drawWhy: String, drawNote: String, a11yMode: Int, a11yWhy: String): String {
        val d = drawReason(labSoft, trial, drawWhy, drawNote)
        val a = a11yReason(a11yMode, a11yWhy)
        return "Choices: drawing=" + DrawGuard.mode(labSoft, trial).label + (if (d.isNotEmpty()) " (switched by itself: $d)" else "") +
            "; page accessibility=" + PageA11y.modeName(a11yMode) + (if (a.isNotEmpty()) " (switched by itself: $a)" else "")
    }

    private fun sentence(s: String): String { val t = s.trim().replaceFirstChar { it.uppercase() }; return if (t.endsWith(".")) t else "$t." }
}
