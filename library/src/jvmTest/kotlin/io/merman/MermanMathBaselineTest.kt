package io.merman

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import io.merman.compose.MermanDiagramConfig
import io.merman.compose.composeFontStyle
import io.merman.compose.drawFontFamily
import io.merman.compose.drawTextTop
import io.merman.compose.toComposePath
import io.merman.drawlist.DrawItem
import io.merman.drawlist.DrawPoint
import io.merman.drawlist.DrawRole
import io.merman.drawlist.MermanDrawList
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTextApi::class)
class MermanMathBaselineTest {
    @Test
    fun inlineMathVectorGlyphsSitInsideTheSameNodeVerticalBandAsHostText() {
        val drawList = MermanDrawList.decode(
            Merman.drawListJson(
                "flowchart LR\n    Math[\"RaTeX \$\$E=mc^2\$\$\"]",
                MermanDiagramConfig.Default.toDrawListOptionsJson(),
            ),
        )

        val nodeGroup = drawList.groups.first { group ->
            group.role == DrawRole.Node &&
                group.items.any { it is DrawItem.Text && it.text.contains("RaTeX") }
        }
        val textItem = nodeGroup.items.filterIsInstance<DrawItem.Text>()
            .first { it.text.contains("RaTeX") }
        val measurer = TextMeasurer(
            defaultFontFamilyResolver = createFontFamilyResolver(),
            defaultDensity = Density(density = 1f, fontScale = 1f),
            defaultLayoutDirection = LayoutDirection.Ltr,
            cacheSize = 8,
        )
        val weight = FontWeight((textItem.style.weight ?: 400).coerceIn(1, 1000))
        val fontStyle = textItem.style.style.composeFontStyle()
        val layout = measurer.measure(
            text = textItem.text,
            style = TextStyle(
                fontSize = textItem.style.size.toFloat().sp,
                fontWeight = weight,
                fontStyle = fontStyle,
                fontFamily = textItem.style.families.drawFontFamily(weight, fontStyle),
            ),
            softWrap = false,
            maxLines = 1,
        )
        val originY = (textItem.position.y + textItem.dy).toFloat()
        val textTop = drawTextTop(originY, textItem.baseline, layout)
        val textCenterY = textTop + layout.size.height / 2f

        val groupTx = nodeGroup.effects?.transform
        val glyphYs = drawList.groups
            .flatMap { group ->
                val tx = group.effects?.transform
                group.items.filterIsInstance<DrawItem.Path>().mapNotNull { pathItem ->
                    if (pathItem.path.paint.fill == null) return@mapNotNull null
                    val b = pathItem.path.commands.toComposePath().getBounds()
                    if (b.isEmpty || b.height > 40f) return@mapNotNull null
                    val localCenter = DrawPoint(b.center.x.toDouble(), b.center.y.toDouble())
                    (tx?.map(localCenter)?.y ?: localCenter.y).toFloat()
                }
            }
        assertTrue(glyphYs.isNotEmpty(), "Expected RaTeX filled glyph paths")
        val diagramTextCenterY = groupTx
            ?.map(DrawPoint(textItem.position.x, textCenterY.toDouble()))
            ?.y
            ?.toFloat()
            ?: textCenterY
        val minGlyphY = glyphYs.min()
        val maxGlyphY = glyphYs.max()
        assertTrue(
            diagramTextCenterY in (minGlyphY - 12f)..(maxGlyphY + 12f),
            "Text center Y ($diagramTextCenterY) should align with RaTeX glyph band [$minGlyphY, $maxGlyphY]",
        )
    }
}
