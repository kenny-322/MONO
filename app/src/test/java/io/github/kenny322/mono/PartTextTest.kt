package io.github.kenny322.mono

import org.junit.Assert.*
import org.junit.Test

class PartTextTest {
    @Test fun roundTripPreservesIndependentOverrides() {
        val style = WidgetStyle(font = WidgetFont.SERIF, typography = mapOf(
            WidgetPart.DATE to PartText(150, 50, ink = 0xff123456.toInt()),
            WidgetPart.TIME to PartText(font = WidgetFont.SYSTEM)
        ))
        val restored = WidgetStyle.read(style.serialize())
        assertEquals(style, restored)
        val date = restored.partStyle(WidgetPart.DATE)
        assertEquals(0x80123456.toInt(), date.ink)
        assertEquals(23, date.bodySize)
        assertEquals(WidgetFont.SERIF, date.font)
        assertEquals(WidgetFont.SYSTEM, restored.partStyle(WidgetPart.TIME).font)
        assertEquals(style.ink, restored.partStyle(WidgetPart.TIME).ink)
        assertEquals(restored, restored.partStyle(WidgetPart.BATTERY))
    }

    @Test fun legacyPlacementSplitsOnlyOnce() {
        val old = WidgetStyle.read("""{"kind":"WEATHER","placement":{"WEATHER":{"x":4}}}""")
        assertTrue(old.typography.isEmpty())
        assertEquals(WidgetOffset(4), old.placement[WidgetPart.CITY])
        val reset = old.copy(placement = old.placement - WidgetPart.CITY)
        assertEquals(reset, WidgetStyle.read(reset.serialize()))
    }

    @Test fun unknownAndInvalidValuesAreSafe() {
        val style = WidgetStyle.read("""{"typography":{"DATE":{"scale":-5,"opacity":900,"font":"future"},"X":{}}}""")
        assertEquals(mapOf(WidgetPart.DATE to PartText(scale = 50)), style.typography)
        assertEquals(0x123456, PartText(opacity = 0).color(0xff123456.toInt()))
    }
}
