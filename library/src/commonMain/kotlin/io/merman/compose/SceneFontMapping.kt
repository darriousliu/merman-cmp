package io.merman.compose

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

/**
 * Resolves one CSS family name to an installed platform font.
 *
 * Returns `null` when the platform cannot address system fonts by name, or when it can but has no
 * face under that name. Guessing is worse than falling through: the answer decides both the widths
 * Merman lays out with and the glyphs the canvas paints, so a name that silently resolves to an
 * arbitrary fallback would move label geometry for no stated reason.
 */
internal expect fun installedFontFamily(
    name: String,
    weight: FontWeight,
    style: FontStyle,
): FontFamily?

/**
 * Resolves a CSS font-family stack to the Compose family used for both measurement and drawing.
 *
 * Merman's layout only matches what Compose paints when the host answers text-measurement requests
 * with the very family it later draws with, so every caller must route through this one mapping.
 *
 * The stack is walked in author order, exactly as CSS resolves it: the first installed face wins,
 * and a generic keyword ends the search because everything after it is unreachable.
 */
internal fun List<String>.sceneFontFamily(weight: FontWeight, style: FontStyle): FontFamily {
    forEach { entry ->
        val name = entry.trim().trim('"', '\'')
        if (name.isEmpty()) return@forEach
        genericFontFamily(name)?.let { return it }
        installedFontFamily(name, weight, style)?.let { return it }
    }
    return FontFamily.SansSerif
}

/** Resolves a raw CSS `font-family` declaration, which Merman sends as one comma-joined string. */
internal fun String.sceneFontFamily(weight: FontWeight, style: FontStyle): FontFamily =
    split(',').sceneFontFamily(weight, style)

/** Resolves a CSS `font-weight` keyword or numeric value to a Compose weight. */
internal fun String.sceneFontWeight(): FontWeight {
    val normalized = trim().lowercase()
    normalized.toIntOrNull()?.let { return FontWeight(it.coerceIn(1, 1000)) }
    return when (normalized) {
        "bold", "bolder" -> FontWeight.Bold
        "lighter" -> FontWeight.Light
        else -> FontWeight.Normal
    }
}

/** Resolves a CSS `font-style` keyword to a Compose style. */
internal fun String.sceneFontStyle(): FontStyle = when (trim().lowercase()) {
    "italic", "oblique" -> FontStyle.Italic
    else -> FontStyle.Normal
}

/** Maps the CSS generic families onto Compose's, or `null` for a concrete face name. */
private fun genericFontFamily(name: String): FontFamily? = when (name.lowercase()) {
    "monospace", "ui-monospace" -> FontFamily.Monospace
    "serif", "ui-serif" -> FontFamily.Serif
    "cursive" -> FontFamily.Cursive
    // Compose has no `fantasy`, and CSS lets a UA pick anything for it.
    "sans-serif", "ui-sans-serif", "system-ui", "-apple-system", "fantasy" -> FontFamily.SansSerif
    else -> null
}
