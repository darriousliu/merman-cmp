package io.merman.compose

import android.graphics.Typeface
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

/**
 * Resolves through the device font provider, which is the same registry the platform text stack
 * shapes with. Android ships a small font set, so most CSS stacks fall through to the generic
 * bucket here — which is the honest answer, not a shortcoming of the lookup.
 */
internal actual fun installedFontFamily(
    name: String,
    weight: FontWeight,
    style: FontStyle,
): FontFamily? {
    if (!isInstalledOnDevice(name)) return null
    return FontFamily(Font(DeviceFontFamilyName(name), weight, style))
}

/**
 * Android answers an unknown family with the fallback face rather than with an error, so the only
 * signal available is whether a name resolves to the same face as a name that cannot exist.
 */
private fun isInstalledOnDevice(name: String): Boolean =
    Typeface.create(name, Typeface.NORMAL) != Typeface.create(ABSENT_FAMILY, Typeface.NORMAL)

private const val ABSENT_FAMILY = "io.merman.absent-font-family"
