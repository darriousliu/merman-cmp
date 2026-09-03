package io.merman.compose

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Typeface
import org.jetbrains.skia.FontSlant
import org.jetbrains.skia.FontWidth
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle as SkiaFontStyle

/**
 * Asks Skia's font manager, which is the very registry Compose shapes and paints with on every
 * Skiko target: the desktop system fonts, CoreText on iOS, and whatever the page registered in the
 * browser. A name that resolves here is a name whose glyphs will really be drawn.
 *
 * Skia is asked for the exact face this run needs, so the returned family holds one face and
 * Compose never has to synthesise a weight or a slant it could have loaded.
 */
internal actual fun installedFontFamily(
    name: String,
    weight: FontWeight,
    style: FontStyle,
): FontFamily? {
    val slant = if (style == FontStyle.Italic) FontSlant.ITALIC else FontSlant.UPRIGHT
    val skiaStyle = SkiaFontStyle(weight.weight, FontWidth.NORMAL, slant)
    return FontMgr.default.matchFamilyStyle(name, skiaStyle)?.let { FontFamily(Typeface(it)) }
}
