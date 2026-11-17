package com.patronhubdevs.modernclock.core

import com.patronhubdevs.modernclock.core.widget.WidgetOptions
import com.patronhubdevs.modernclock.core.widget.WidgetStyle
import com.patronhubdevs.modernclock.core.widget.WidgetVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetStyleTest {
    @Test fun system_followsDeviceDarkMode() {
        assertTrue(WidgetStyle.resolve(WidgetVariant.SYSTEM, 0, 0, false, systemDark = true).isDark)
        assertFalse(WidgetStyle.resolve(WidgetVariant.SYSTEM, 0, 0, false, systemDark = false).isDark)
    }

    @Test fun amoled_isPureBlack_withWhiteText() {
        val c = WidgetStyle.resolve(WidgetVariant.AMOLED, 0, 0, false, false)
        assertEquals(0xFF000000.toInt(), c.background); assertEquals(0xFFFFFFFF.toInt(), c.foreground)
    }

    @Test fun custom_usesStoredColors_andDerivesDarkness() {
        val dark = WidgetStyle.resolve(WidgetVariant.CUSTOM, 0xFFFFB347, 0xFF101010, false, false)
        assertEquals(0xFFFFB347.toInt(), dark.foreground); assertTrue(dark.isDark)
        assertFalse(WidgetStyle.resolve(WidgetVariant.CUSTOM, 0xFF000000, 0xFFFFFFFF, false, true).isDark)
    }

    @Test fun transparentFlag_isCarried() {
        assertTrue(WidgetStyle.resolve(WidgetVariant.DARK, 0, 0, transparent = true, systemDark = false).transparentBackground)
    }

    @Test fun contrast_ofBuiltInVariants_isAccessible() {
        // WCAG-style contrast ratio >= 4.5 between text and solid background.
        fun ratio(a: Int, b: Int): Double { val l1 = WidgetStyle.luminance(a) + 0.05; val l2 = WidgetStyle.luminance(b) + 0.05; return maxOf(l1, l2) / minOf(l1, l2) }
        for (v in listOf(WidgetVariant.LIGHT, WidgetVariant.DARK, WidgetVariant.AMOLED)) {
            val c = WidgetStyle.resolve(v, 0, 0, false, false)
            assertTrue("$v contrast ${ratio(c.foreground, c.background)}", ratio(c.foreground, c.background) >= 4.5)
        }
    }

    @Test fun textSize_scalesWithWidget_andIsBounded() {
        val small = WidgetStyle.timeTextSizeSp(110, 55, 5, false)
        val large = WidgetStyle.timeTextSizeSp(300, 150, 5, true)
        assertTrue(large > small)
        assertTrue(WidgetStyle.timeTextSizeSp(10, 10, 5, false) >= 14f)
        assertTrue(WidgetStyle.timeTextSizeSp(2000, 2000, 5, false) <= 96f)
        assertTrue(WidgetStyle.timeTextSizeSp(300, 100, 8, false) < WidgetStyle.timeTextSizeSp(300, 100, 5, false)) // seconds => longer string => smaller
    }

    @Test fun options_roundTrip_andDefaults() {
        val o = WidgetOptions().withBool(WidgetOptions.SECONDS, true).with(WidgetOptions.DESIGN, "bold")
        val back = WidgetOptions.parse(o.serialize())
        assertTrue(back.bool(WidgetOptions.SECONDS, false)); assertEquals("bold", back.str(WidgetOptions.DESIGN, "classic"))
        assertFalse(back.bool(WidgetOptions.DATE, false)); assertTrue(back.bool(WidgetOptions.DATE, true))
        assertEquals("classic", WidgetOptions.parse("").str(WidgetOptions.DESIGN, "classic"))
    }

    @Test fun options_parse_ignoresGarbage_andSanitizesValues() {
        val p = WidgetOptions.parse("a=1;;=x;novalue;b=2=3")
        assertEquals("1", p.map["a"]); assertEquals("2=3", p.map["b"]); assertEquals(2, p.map.size)
        assertEquals("k=ab", WidgetOptions().with("k", "a;=b").serialize())
    }
}
