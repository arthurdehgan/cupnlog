package app.cupnlog

import app.cupnlog.data.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ThemeModeTest {

    @Test
    fun fromWireValueDecodesKnownModes() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromWireValue("system"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromWireValue("light"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromWireValue("dark"))
    }

    @Test
    fun fromWireValueFallsBackToSystemForNullOrUnknown() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromWireValue(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromWireValue(""))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromWireValue("sepia"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromWireValue("DARK"))
    }

    @Test
    fun wireValuesAreUniqueAndLabelsNonBlank() {
        assertEquals(ThemeMode.entries.size, ThemeMode.entries.map { it.wireValue }.distinct().size)
        assertTrue(ThemeMode.entries.all { it.label.isNotBlank() })
    }
}
