package app.handy.phone.direct

import java.util.Locale

/** Only presentation changes. The safety checks always use the raw Celsius reading. */
internal fun motorReading(celsius: Double, locale: Locale = Locale.getDefault(Locale.Category.FORMAT)): String {
    val region = locale.getUnicodeLocaleType("rg")?.removeSuffix("zzzz") ?: locale.country
    val fahrenheit = when (locale.getUnicodeLocaleType("mu")) {
        "fahrenhe" -> true
        "celsius" -> false
        else -> region.equals("US", ignoreCase = true)
    }
    val value = if (fahrenheit) celsius * 1.8 + 32 else celsius
    return String.format(locale, "%.1f°%s", value, if (fahrenheit) "F" else "C")
}
