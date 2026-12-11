package io.merman.compose

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import io.merman.drawlist.DrawFontFamily
import io.merman.drawlist.DrawFontStyle
import io.merman.drawlist.DrawGenericFontFamily

/**
 * Resolves one CSS family name to an installed platform font.
 *
 * Returns `null` when the platform cannot address system fonts by name, or when it can but has no
 * face under that name.
 */
internal expect fun installedFontFamily(
    name: String,
    weight: FontWeight,
    style: FontStyle,
): FontFamily?

/**
 * Resolves a structured DrawList v1 font-family stack to the Compose [FontFamily] used for drawing.
 */
internal fun List<DrawFontFamily>.drawFontFamily(
    weight: FontWeight,
    style: FontStyle,
): FontFamily {
    forEach { entry ->
        when (entry) {
            is DrawFontFamily.Generic -> return entry.family.composeFontFamily()
            is DrawFontFamily.Named -> {
                val name = entry.name.trim().trim('"', '\'')
                if (name.isEmpty()) return@forEach
                genericFontFamily(name)?.let { return it }
                installedFontFamily(name, weight, style)?.let { return it }
            }
        }
    }
    return FontFamily.SansSerif
}

/**
 * Resolves a CSS font-family stack (used by Merman's host text-measurement callback requests) to
 * the exact same Compose [FontFamily] that [drawFontFamily] resolves for painting.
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

internal fun DrawFontStyle.composeFontStyle(): FontStyle = when (this) {
    DrawFontStyle.Normal -> FontStyle.Normal
    DrawFontStyle.Italic, DrawFontStyle.Oblique -> FontStyle.Italic
}

private fun DrawGenericFontFamily.composeFontFamily(): FontFamily = when (this) {
    DrawGenericFontFamily.Serif -> FontFamily.Serif
    DrawGenericFontFamily.SansSerif,
    DrawGenericFontFamily.Fantasy,
    DrawGenericFontFamily.SystemUi,
    -> FontFamily.SansSerif
    DrawGenericFontFamily.Monospace -> FontFamily.Monospace
    DrawGenericFontFamily.Cursive -> FontFamily.Cursive
}

/** Maps the CSS generic families onto Compose's, or `null` for a concrete face name. */
private fun genericFontFamily(name: String): FontFamily? = when (name.lowercase()) {
    "monospace", "ui-monospace" -> FontFamily.Monospace
    "serif", "ui-serif" -> FontFamily.Serif
    "cursive" -> FontFamily.Cursive
    "sans-serif", "ui-sans-serif", "system-ui", "-apple-system", "fantasy" -> FontFamily.SansSerif
    else -> null
}
