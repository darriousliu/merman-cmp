package io.merman.compose

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

/**
 * Resolves a CSS font-family stack to the Compose family used for both measurement and drawing.
 *
 * Merman's layout only matches what Compose paints when the host answers text-measurement requests
 * with the very family it later draws with, so every caller must route through this one mapping.
 */
internal fun List<String>.sceneFontFamily(): FontFamily {
    val normalized = joinToString(",").lowercase()
    return when {
        "mono" in normalized || "typewriter" in normalized -> FontFamily.Monospace
        "serif" in normalized && "sans-serif" !in normalized -> FontFamily.Serif
        "cursive" in normalized || "script" in normalized -> FontFamily.Cursive
        else -> FontFamily.SansSerif
    }
}

/** Resolves a raw CSS `font-family` declaration, which Merman sends as one comma-joined string. */
internal fun String.sceneFontFamily(): FontFamily = listOf(this).sceneFontFamily()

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
