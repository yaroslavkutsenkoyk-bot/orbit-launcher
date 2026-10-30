package dev.orbit.launcher.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Run with: ./gradlew test */
class SearchLogicTest {

    private fun calc(s: String) = Calculator.evaluate(s)?.value

    @Test fun calculator() {
        assertEquals("168", calc("24*7"))
        assertEquals("1024", calc("2^10"))
        assertEquals("12", calc("15% of 80"))
        assertEquals("55", calc("50 + 10%"))
        assertEquals("0.5", calc("sin(30°)"))
        assertEquals("120", calc("5!"))
        assertEquals("6", calc("1,5 × 4"))
        assertEquals("12", calc("3x4"))
        assertEquals("0.3", calc("0.1+0.2"))
        assertEquals("-4", calc("-2^2"))
        assertEquals("512", calc("2^3^2"))
        assertEquals("15", calc("3(4+1)"))
    }

    @Test fun calculatorIgnoresAppNames() {
        for (s in listOf("2048", "1password", "e", "excel", "x5", "7-", "12/0")) assertNull(s, calc(s))
    }

    @Test fun conversions() {
        assertEquals("3.10686 mi", UnitConverter.convert("5 km to mi")?.to)
        assertEquals("37.7778 °C", UnitConverter.convert("100 f in c")?.to)
        assertEquals("5.51156 lb", UnitConverter.convert("2.5 kg в lb")?.to)
        assertEquals("12.7 cm", UnitConverter.convert("5 in in cm")?.to)
        assertEquals("180 min", UnitConverter.convert("3 hours to minutes")?.to)
        assertNull(UnitConverter.convert("5 km to kg"))
        assertNull(UnitConverter.convert("10 apples to oranges"))
    }

    @Test fun matching() {
        assertTrue(Matcher.score("maps", "Google Maps") > 0)
        assertTrue(Matcher.score("ytm", "YouTube Music") > 0)
        assertTrue(Matcher.score("telegarm", "Telegram") > 0)   // typo
        assertTrue(Matcher.score("mfp", "myFitnessPal") > 0)    // camelCase initials
        assertTrue(Matcher.score("you", "YouTube") > Matcher.score("you", "YouTube Music"))
        assertEquals(0, Matcher.score("xyz", "Settings"))
    }
}
