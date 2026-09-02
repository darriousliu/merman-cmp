package io.merman

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import kotlin.test.Test

class ScratchTextWidthProbe {
    @OptIn(ExperimentalTextApi::class)
    @Test
    fun probe() {
        val measurer = TextMeasurer(
            defaultFontFamilyResolver = createFontFamilyResolver(),
            defaultDensity = Density(1f, 1f),
            defaultLayoutDirection = LayoutDirection.Ltr,
        )
        listOf(
            Triple("contains", 14.0, FontFamily.SansSerif),
            Triple("CUSTOMER", 16.0, FontFamily.SansSerif),
            Triple("LINE-ITEM", 16.0, FontFamily.SansSerif),
            Triple("ORDER", 16.0, FontFamily.SansSerif),
            Triple("Mermaid source", 16.0, FontFamily.SansSerif),
        ).forEach { (text, size, family) ->
            val annotated = buildAnnotatedString {
                append(text)
                addStyle(SpanStyle(fontSize = size.toFloat().sp, fontFamily = family), 0, text.length)
            }
            val layout = measurer.measure(annotated, softWrap = false, maxLines = 1)
            println("PROBE text=`$text` size=$size composeWidth=${layout.size.width} multiParagraphWidth=${layout.multiParagraph.width} em=${layout.multiParagraph.width / size}")
        }
    }
}
