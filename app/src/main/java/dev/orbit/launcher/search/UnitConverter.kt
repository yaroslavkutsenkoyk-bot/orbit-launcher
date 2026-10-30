package dev.orbit.launcher.search

import java.math.BigDecimal
import java.math.MathContext

/**
 * "5 km to mi", "100 f in c", "2.5 kg в lb", "1 gb to mb", "3 hours to minutes".
 * Currency isn't handled offline; those queries fall through to Google.
 */
object UnitConverter {

    data class Result(val from: String, val to: String)

    private class U(
        val symbol: String,
        val category: String,
        val aliases: List<String>,
        val toBase: (Double) -> Double,
        val fromBase: (Double) -> Double,
    )

    private val units = ArrayList<U>()

    private fun linear(category: String, symbol: String, factor: Double, vararg aliases: String) {
        units += U(symbol, category, aliases.toList() + symbol.lowercase(), { it * factor }, { it / factor })
    }

    init {
        // Length (metres)
        linear("length", "mm", 0.001, "millimeter", "millimeters", "millimetre", "millimetres", "мм")
        linear("length", "cm", 0.01, "centimeter", "centimeters", "centimetre", "centimetres", "см")
        linear("length", "m", 1.0, "meter", "meters", "metre", "metres", "м")
        linear("length", "km", 1000.0, "kilometer", "kilometers", "kilometre", "kilometres", "км")
        linear("length", "in", 0.0254, "inch", "inches", "\"")
        linear("length", "ft", 0.3048, "foot", "feet", "'")
        linear("length", "yd", 0.9144, "yard", "yards")
        linear("length", "mi", 1609.344, "mile", "miles")
        linear("length", "nmi", 1852.0, "nautical mile", "nautical miles")
        // Mass (kilograms)
        linear("mass", "mg", 1e-6, "milligram", "milligrams", "мг")
        linear("mass", "g", 0.001, "gram", "grams", "gr", "г")
        linear("mass", "kg", 1.0, "kilogram", "kilograms", "kilo", "kilos", "кг")
        linear("mass", "t", 1000.0, "tonne", "tonnes", "ton", "tons", "т")
        linear("mass", "oz", 0.028349523125, "ounce", "ounces")
        linear("mass", "lb", 0.45359237, "lbs", "pound", "pounds")
        linear("mass", "st", 6.35029318, "stone", "stones")
        // Volume (litres)
        linear("volume", "ml", 0.001, "milliliter", "milliliters", "millilitre", "millilitres", "мл")
        linear("volume", "l", 1.0, "liter", "liters", "litre", "litres", "л")
        linear("volume", "m³", 1000.0, "m3", "cubic meter", "cubic meters")
        linear("volume", "gal", 3.785411784, "gallon", "gallons")
        linear("volume", "qt", 0.946352946, "quart", "quarts")
        linear("volume", "pt", 0.473176473, "pint", "pints")
        linear("volume", "cup", 0.2365882365, "cups")
        linear("volume", "fl oz", 0.0295735295625, "floz", "fluid ounce", "fluid ounces")
        linear("volume", "tbsp", 0.01478676478125, "tablespoon", "tablespoons")
        linear("volume", "tsp", 0.00492892159375, "teaspoon", "teaspoons")
        // Speed (m/s)
        linear("speed", "m/s", 1.0, "mps")
        linear("speed", "km/h", 1 / 3.6, "kmh", "kph", "kmph", "км/ч")
        linear("speed", "mph", 0.44704, "mi/h")
        linear("speed", "kn", 0.514444444, "knot", "knots", "kt")
        // Area (m²)
        linear("area", "m²", 1.0, "m2", "sq m", "square meter", "square meters")
        linear("area", "km²", 1e6, "km2", "sq km", "square kilometer", "square kilometers")
        linear("area", "cm²", 1e-4, "cm2", "sq cm")
        linear("area", "ft²", 0.09290304, "ft2", "sq ft", "sqft", "square foot", "square feet")
        linear("area", "ha", 10_000.0, "hectare", "hectares")
        linear("area", "acre", 4046.8564224, "acres", "ac")
        // Data (bytes)
        linear("data", "bit", 0.125, "bits")
        linear("data", "B", 1.0, "byte", "bytes")
        linear("data", "KB", 1e3, "kilobyte", "kilobytes")
        linear("data", "MB", 1e6, "megabyte", "megabytes")
        linear("data", "GB", 1e9, "gigabyte", "gigabytes")
        linear("data", "TB", 1e12, "terabyte", "terabytes")
        linear("data", "KiB", 1024.0)
        linear("data", "MiB", 1024.0 * 1024)
        linear("data", "GiB", 1024.0 * 1024 * 1024)
        linear("data", "Mbit", 125_000.0, "mbps", "megabit", "megabits")
        // Time (seconds)
        linear("time", "ms", 0.001, "millisecond", "milliseconds")
        linear("time", "s", 1.0, "sec", "secs", "second", "seconds")
        linear("time", "min", 60.0, "mins", "minute", "minutes")
        linear("time", "h", 3600.0, "hr", "hrs", "hour", "hours")
        linear("time", "days", 86_400.0, "d", "day")
        linear("time", "weeks", 604_800.0, "wk", "week")
        linear("time", "years", 31_556_952.0, "yr", "year")
        // Energy (joules)
        linear("energy", "J", 1.0, "joule", "joules")
        linear("energy", "kJ", 1000.0, "kilojoule", "kilojoules")
        linear("energy", "cal", 4.184, "calorie", "calories")
        linear("energy", "kcal", 4184.0, "kilocalorie", "kilocalories", "ккал")
        linear("energy", "kWh", 3.6e6)
        // Temperature (kelvin)
        units += U("°C", "temp", listOf("c", "°c", "celsius", "degc", "degrees c"), { it + 273.15 }, { it - 273.15 })
        units += U("°F", "temp", listOf("f", "°f", "fahrenheit", "degf", "degrees f"),
            { (it - 32) * 5 / 9 + 273.15 }, { (it - 273.15) * 9 / 5 + 32 })
        units += U("K", "temp", listOf("k", "kelvin"), { it }, { it })
    }

    private val pattern = Regex(
        """^\s*([-+]?(?:\d+(?:[.,]\d+)?|[.,]\d+))\s*(.+?)\s+(?:to|in|into|as|->|→|=|в)\s+(.+?)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    private fun find(name: String): U? {
        val n = name.trim().lowercase().replace(Regex("\\s+"), " ").trimEnd('.')
        return units.firstOrNull { u -> u.aliases.any { it.lowercase() == n } }
    }

    fun convert(input: String): Result? {
        val m = pattern.matchEntire(input) ?: return null
        val amount = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val from = find(m.groupValues[2]) ?: return null
        val to = find(m.groupValues[3]) ?: return null
        if (from.category != to.category || from === to) return null
        val value = to.fromBase(from.toBase(amount))
        if (value.isNaN() || value.isInfinite()) return null
        return Result("${fmt(amount)} ${from.symbol}", "${fmt(value)} ${to.symbol}")
    }

    private fun fmt(v: Double): String {
        if (v == 0.0) return "0"
        if (kotlin.math.abs(v) >= 1e15 || kotlin.math.abs(v) < 1e-6) return Calculator.format(v)
        return BigDecimal(v).round(MathContext(6)).stripTrailingZeros().toPlainString()
    }
}
