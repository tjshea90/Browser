package app.kestrel.core.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** THM1: the looks and the layout rules: nothing essential can be lost, a damaged saved layout never breaks the browser, colours can be read, buttons can be hit. */
class LookTest {
    @Test fun theFirstLookIsTheDefaultAndItsLayoutIsTheOldOne() {
        assertEquals("kestrel", Themes.DEFAULT.id)
        val l = Themes.DEFAULT.layout
        assertEquals(listOf("back", "fwd", "home", "new", "tabs", "video", "menu"), l.barButtons.map { it.code })
        assertEquals(listOf("back", "fwd", "home"), l.beforeAddress.map { it.code })
        assertEquals(listOf("new", "tabs", "video", "menu"), l.afterAddress.map { it.code })
        assertEquals(Edge.BOTTOM, l.address); assertEquals(Edge.BOTTOM, l.buttons)
        assertEquals(BarMath.Stack.TWO_ROWS, BarMath.stack(l, 564)); assertEquals(BarMath.Stack.TWO_ROWS, BarMath.stack(l, 759)); assertEquals(BarMath.Stack.ONE_ROW, BarMath.stack(l, 760))
        assertEquals(56, BarMath.buttonBarDp(l, 564)); assertEquals(56, BarMath.addressDp(l)); assertEquals(52, BarMath.oneRowButtonDp(l, 1024))
        assertTrue("nothing extra in the menu", l.autoMenu.isEmpty()); assertEquals(l, l.fixed())
    }

    @Test fun threeToFiveLooksEachWithItsOwnColoursShapeAndPlaces() {
        assertTrue(Themes.ALL.size in 3..5)
        assertEquals(Themes.ALL.size, Themes.ALL.map { it.id }.toSet().size)
        assertEquals(Themes.ALL.size, Themes.ALL.map { it.title }.toSet().size)
        assertEquals(Themes.ALL.size, Themes.ALL.map { it.shape }.toSet().size)
        assertEquals(Themes.ALL.size, Themes.ALL.map { it.colours.accent }.toSet().size)
        assertEquals("places differ", Themes.ALL.size, Themes.ALL.map { Triple(it.layout.address, it.layout.buttons, it.layout.oneRow) }.toSet().size)
        assertEquals("only the first look glows", listOf("kestrel"), Themes.ALL.filter { it.glow }.map { it.id })
        assertEquals(Themes.KESTREL, Themes.of(null)); assertEquals(Themes.KESTREL, Themes.of("no such look")); assertEquals(Themes.TIDE, Themes.of("tide"))
    }

    @Test fun everyLookStartsWithEveryFeatureThatIsThereToday() {
        for (t in Themes.ALL) {
            assertEquals(t.id, Feature.BAR_ORDER, t.layout.bar); assertEquals(t.id, Feature.IN_ADDRESS.toSet(), t.layout.inAddress)
            assertEquals(t.id, Feature.MENU_ORDER, t.layout.menu); assertTrue(t.id, t.layout.menuOff.isEmpty()); assertTrue(t.id, t.layout.homeOff.isEmpty())
            assertEquals(t.id, t.layout, t.layout.fixed())
        }
    }

    @Test fun colours_canBeRead() {
        for (t in Themes.ALL) {
            val c = t.colours
            fun need(what: String, a: Int, b: Int, min: Double) { val r = Themes.contrast(a, b); assertTrue("${t.id}: $what is ${"%.2f".format(r)}, needs $min", r >= min) }
            for ((n, bg) in listOf("window" to c.windowBg, "bar" to c.chromeBg, "card" to c.card, "field" to c.pill)) {
                need("text on $n", c.fg, bg, 7.0); need("quiet text on $n", c.muted, bg, 4.5); need("accent text on $n", c.accent, bg, 4.5); need("bright accent on $n", c.accentHi, bg, 4.5); need("danger on $n", c.danger, bg, 4.5)
            }
            need("text on the accent", c.accentOn, c.accent, 4.5)
            need("text on a key", c.fg, c.key, 7.0); need("text on a special key", c.fg, c.keySpecial, 4.5); need("quiet text on a key", c.muted, c.key, 4.5)
            if (t.id != "kestrel") need("text on the danger button", c.dangerOn, c.danger, 4.5)
            for (o in listOf(c.windowBg, c.chromeBg, c.fg, c.muted, c.pill, c.divider, c.accent, c.accentHi, c.deep, c.accentOn, c.danger, c.dangerOn, c.warn, c.ok, c.card, c.key, c.keySpecial, c.keyPicked)) assertEquals("${t.id}: opaque", 0xFF, o ushr 24)
            assertEquals(t.id, t.light, Themes.contrast(c.windowBg, 0xFF000000.toInt()) > 10)
        }
    }

    @Test fun buttonsAreNeverTooSmallToHit() {
        for (t in Themes.ALL) for (w in listOf(330, 411, 564, 700, 760, 1024)) {
            val l = t.layout; val n = l.barButtons.size
            assertTrue("${t.id} at $w", BarMath.buttonBarDp(l, w) >= 48); assertTrue(BarMath.addressDp(l) >= 48)
            when (BarMath.stack(l, w)) {
                BarMath.Stack.ONE_ROW -> {
                    assertTrue(BarMath.oneRowButtonDp(l, w) >= 44)
                    assertTrue("${t.id} at $w: the address keeps its room", w - n * BarMath.oneRowButtonDp(l, w) - 16 >= BarMath.MIN_ADDRESS_DP)
                }
                else -> if (l.buttons == Edge.TOP || l.buttons == Edge.BOTTOM) assertTrue("${t.id} at $w: ${w / n} dp per button", w / n >= 44 || w < 411)
            }
        }
        val full = Themes.TIDE.layout.copy(bar = Feature.values().filter { it.onBar }).fixed()
        assertEquals(Layout.MAX_BUTTONS, full.barButtons.size)
        assertTrue("ten in the side strip of the tablet held sideways", BarMath.sideButtonDp(full, 490) >= 44)
        assertTrue("ten in one row of the tablet held upright", 564 / full.barButtons.size >= 44)
    }

    @Test fun oneRowFallsBackToTwoWhenTheAddressWouldBeTooShort() {
        val l = Themes.DAYLIGHT.layout
        assertEquals(BarMath.Stack.ONE_ROW, BarMath.stack(l, 564)); assertEquals(BarMath.Stack.TWO_ROWS, BarMath.stack(l, 411)); assertEquals(BarMath.Stack.TWO_ROWS, BarMath.stack(l.addButton(Feature.SHARE), 564))
        assertEquals(BarMath.Stack.ONE_ROW, BarMath.stack(l.addButton(Feature.SHARE), 1024))
        assertFalse("no names in a narrow single row", BarMath.namesShown(l.copy(names = true), 564)); assertTrue(BarMath.namesShown(l.copy(names = true), 1024))
        assertEquals(BarMath.Stack.APART, BarMath.stack(Themes.TIDE.layout, 1024))
    }

    @Test fun theMenuButtonAndSettingsCannotBeLost() {
        val l = Layout()
        assertEquals(l, l.removeButton(Feature.MENU)); assertEquals(l, l.removeButton(Feature.ADDRESS)); assertEquals(l, l.showInMenu(Feature.SETTINGS, false))
        val bad = Layout(address = Edge.LEFT, bar = emptyList(), inAddress = setOf(Feature.HISTORY), menu = listOf(Feature.BACK), menuOff = Feature.values().toSet()).fixed()
        assertEquals(listOf(Feature.ADDRESS, Feature.MENU).toSet(), bad.bar.toSet()); assertEquals(Edge.BOTTOM, bad.address); assertTrue(bad.inAddress.isEmpty())
        assertFalse(Feature.SETTINGS in bad.menuOff); assertEquals(Feature.MENU_ORDER, bad.menu)
    }

    @Test fun whatIsOnNoBarComesUpInTheMenu() {
        var l = Layout()
        for (f in listOf(Feature.BACK, Feature.FORWARD, Feature.HOME, Feature.TABS)) { l = l.removeButton(f); assertTrue(f.name, f in l.autoMenu) }
        l = l.showInAddress(Feature.RELOAD, false).showInAddress(Feature.SHIELDS, false)
        assertEquals(Feature.AUTO_MENU, l.autoMenu)
        assertFalse("on the bar again: not in the menu", Feature.RELOAD in l.addButton(Feature.RELOAD).autoMenu)
        assertEquals("a feature is on a bar, in the address bar, in the menu, or can be put back", Feature.values().toSet(), l.bar.toSet() + l.inAddress + l.menu + l.autoMenu + l.addable)
    }

    @Test fun addingAndMoving() {
        val l = Layout().addButton(Feature.HISTORY)
        assertEquals("before the Menu button at the end", listOf("video", "history", "menu"), l.barButtons.takeLast(3).map { it.code })
        assertEquals(l, l.addButton(Feature.HISTORY)); assertEquals("not a bar button", l, l.addButton(Feature.DIAGNOSTICS))
        var full = l; for (f in Feature.values()) full = full.addButton(f)
        assertEquals(Layout.MAX_BUTTONS, full.barButtons.size); assertFalse(full.canAdd())
        val m = Layout().moveButton(7, 0)
        assertEquals("menu", m.bar.first().code); assertEquals(m, m.moveButton(3, 99)); assertEquals(Layout().bar.size, m.bar.size)
        assertEquals("added after a Menu button that is not last", "share", m.addButton(Feature.SHARE).bar.last().code)
        val menu = Layout().moveMenu(14, 0); assertEquals(Feature.SETTINGS, menu.menu.first()); assertEquals(Feature.MENU_ORDER.toSet(), menu.menu.toSet())
    }

    @Test fun aLayoutSurvivesBeingSavedAndRead() {
        for (t in Themes.ALL) assertEquals(t.layout, LayoutCodec.decode(LayoutCodec.encode(t.layout), Layout()))
        val r = Random(5)
        repeat(400) {
            fun <T> some(l: List<T>) = l.filter { r.nextBoolean() }
            val l = Layout(
                if (r.nextBoolean()) Edge.TOP else Edge.BOTTOM, Edge.values()[r.nextInt(4)], r.nextBoolean(), BarSize.values()[r.nextInt(3)], r.nextBoolean(),
                Feature.values().toMutableList().also { x -> x.shuffle(r) }, some(Feature.IN_ADDRESS).toSet(), Feature.MENU_ORDER.shuffled(r), some(Feature.values().toList()).toSet(), some(HomePart.values().toList()).toSet(),
            ).fixed()
            val text = LayoutCodec.encode(l)
            assertEquals(l, LayoutCodec.decode(text, Themes.TIDE.layout)); assertTrue(text.length < 1000); assertEquals("fixing twice changes nothing", l, l.fixed())
        }
    }

    @Test fun aDamagedLayoutNeverBreaksTheBrowser() {
        val base = Themes.EMBER.layout
        for (junk in listOf(null, "", ";", "garbage", "2;a=t", "{\"a\":1}", "\u0000\u0001", "1".repeat(5000), "=;=;=", "a=t;b=l")) assertEquals("$junk", base, LayoutCodec.decode(junk, base))
        assertEquals("nothing but the mark: the look's own layout", base, LayoutCodec.decode("1", base))
        assertEquals("an empty bar is a damaged one", base.bar, LayoutCodec.decode("1;bar=", base).bar)
        assertEquals("an address field at the side does not exist", Edge.TOP, LayoutCodec.decode("1;a=l", base).address)
        val part = LayoutCodec.decode("1;b=r;bar=back,back,unknown,diag,menu;s=x", base)
        assertEquals(Edge.RIGHT, part.buttons); assertEquals(base.size, part.size); assertEquals(listOf("back", "addr", "menu"), part.bar.map { it.code })
        val good = LayoutCodec.encode(Layout(names = true).addButton(Feature.SHARE)); val r = Random(9)
        repeat(3000) { // cut, doubled, overwritten characters: always a usable layout
            val sb = StringBuilder(good)
            repeat(1 + r.nextInt(6)) { if (sb.isNotEmpty()) when (r.nextInt(3)) { 0 -> sb.setLength(r.nextInt(sb.length + 1)); 1 -> sb.setCharAt(r.nextInt(sb.length), (32 + r.nextInt(95)).toChar()); else -> sb.insert(r.nextInt(sb.length), sb.substring(r.nextInt(sb.length))) } }
            val l = LayoutCodec.decode(sb.toString(), base)
            assertTrue(Feature.MENU in l.bar); assertEquals(1, l.bar.count { it == Feature.ADDRESS }); assertFalse(Feature.SETTINGS in l.menuOff); assertTrue(Feature.SETTINGS in l.menu)
            assertTrue(l.barButtons.size in 1..Layout.MAX_BUTTONS); assertTrue(l.address == Edge.TOP || l.address == Edge.BOTTOM); assertEquals(l, l.fixed())
        }
    }

    @Test fun aNewerVersionsMenuEntryTakesItsUsualPlaceInAnOldSavedOrder() {
        val old = "1;menu=" + Feature.MENU_ORDER.filter { it != Feature.ACCOUNTS }.joinToString(",") { it.code }
        assertEquals(Feature.MENU_ORDER, LayoutCodec.decode(old, Layout()).menu)
    }

    @Test fun theMenuKeepsItsEntriesInTheChosenOrderAndNothingIsEverLost() {
        val l = Themes.DEFAULT.layout
        assertTrue(l.menuAsBuilt)
        val there = Feature.MENU_ORDER - Feature.PHONE - Feature.CLOSE_ALL            // no phone paired, one tab
        assertEquals("the usual menu", there, l.menuFor(there, emptySet()))
        // an update that waits and a video to save stand first, as always, also when their ordinary entry is hidden
        val hot = listOf(Feature.UPDATES, Feature.VIDEO)
        val o = l.showInMenu(Feature.UPDATES, false).menuFor(hot + (there - Feature.UPDATES), hot.toSet())
        assertEquals(hot, o.take(2)); assertEquals(1, o.count { it == Feature.UPDATES })
        // moved and hidden
        val m = l.moveMenu(l.menu.indexOf(Feature.HISTORY), 0).showInMenu(Feature.PRIVATE_TAB, false)
        assertFalse(m.menuAsBuilt); val mm = m.menuFor(there, emptySet()); assertEquals(Feature.HISTORY, mm[0]); assertFalse(Feature.PRIVATE_TAB in mm); assertEquals(there.size - 1, mm.size)
        // what is on no bar comes up right before Settings, when there is something for it to do
        val b = l.removeButton(Feature.BACK).removeButton(Feature.TABS).showInAddress(Feature.RELOAD, false)
        assertFalse(b.menuAsBuilt)
        val bm = b.menuFor(there + Feature.BACK + Feature.TABS + Feature.RELOAD, emptySet())
        assertEquals(listOf(Feature.BACK, Feature.TABS, Feature.RELOAD, Feature.SETTINGS), bm.subList(bm.indexOf(Feature.BACK), bm.indexOf(Feature.BACK) + 4))
        assertFalse("nothing to go back to", Feature.BACK in b.menuFor(there + Feature.TABS, emptySet()))
        assertTrue(Feature.SETTINGS in Layout(menuOff = Feature.MENU_ORDER.toSet()).fixed().menuFor(there, emptySet()))
    }
}
