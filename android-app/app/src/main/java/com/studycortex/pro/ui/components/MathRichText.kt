package com.studycortex.pro.ui.components

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studycortex.pro.domain.engine.LatexSegmentParser
import com.studycortex.pro.ui.theme.CortexColors
import com.studycortex.pro.ui.theme.MonoFontFamily
import ru.noties.jlatexmath.JLatexMathAndroid
import ru.noties.jlatexmath.JLatexMathDrawable

private data class RenderedFormulaBitmap(
    val imageBitmap: ImageBitmap,
    val widthPx: Int,
    val heightPx: Int
)

private object OfflineLatexBitmapCache {
    private val lock = Any()
    @Volatile
    private var initialized = false

    private val cache = object : LruCache<String, RenderedFormulaBitmap>(240) {}

    fun ensureInitialized(context: android.content.Context) {
        if (!initialized) {
            synchronized(lock) {
                if (!initialized) {
                    runCatching { JLatexMathAndroid.init(context.applicationContext) }
                    initialized = true
                }
            }
        }
    }

    fun getOrRender(
        context: android.content.Context,
        rawLatex: String,
        textSizePx: Float,
        colorArgb: Int,
        isDisplay: Boolean
    ): RenderedFormulaBitmap? {
        val prepared = LatexSegmentParser.prepareLatexForTeX(rawLatex)
        if (prepared.isEmpty()) return null
        val safePx = textSizePx.coerceIn(18f, 120f)
        val key = "$prepared|${safePx.toInt()}|$colorArgb|$isDisplay"

        synchronized(lock) {
            cache.get(key)?.let { return it }
        }

        ensureInitialized(context)

        return synchronized(lock) {
            cache.get(key)?.let { return@synchronized it }
            runCatching {
                val texExpr = if (isDisplay) "\\displaystyle $prepared" else prepared
                val drawable = JLatexMathDrawable.builder(texExpr)
                    .textSize(safePx)
                    .color(colorArgb)
                    .background(0x00000000)
                    .padding(1)
                    .build()
                val w = drawable.intrinsicWidth.coerceIn(2, 4096)
                val h = drawable.intrinsicHeight.coerceIn(2, 2048)
                drawable.setBounds(0, 0, w, h)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bmp)
                drawable.draw(canvas)
                RenderedFormulaBitmap(
                    imageBitmap = bmp.asImageBitmap(),
                    widthPx = w,
                    heightPx = h
                ).also { cache.put(key, it) }
            }.getOrNull()
        }
    }
}

/**
 * Offline LaTeX-aware rich text renderer for StudyCORTEX Pro.
 * Renders plain prose with zero overhead, inline `$...$` / `\(...\)` math smoothly
 * inside paragraph text, and `$$...$$` / `\[...\]` (or wide equations) in horizontally
 * scrollable math blocks — completely offline with crash-proof fallback.
 */
@Composable
fun MathRichText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = CortexColors.Text,
    fontSize: TextUnit = 14.sp,
    fontWeight: FontWeight = FontWeight.Normal,
    lineHeight: TextUnit = 21.sp
) {
    val hasMath = remember(text) { LatexSegmentParser.containsMath(text) }
    if (!hasMath) {
        Text(
            text = text,
            modifier = modifier,
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            lineHeight = lineHeight
        )
        return
    }

    val blocks = remember(text) { LatexSegmentParser.parseBlocks(text) }
    val context = LocalContext.current
    val density = LocalDensity.current
    val colorArgb = color.toArgb()
    val inlineMathPx = with(density) { (fontSize * 1.06f).toPx() }
    val displayMathPx = with(density) { (fontSize * 1.18f).toPx() }

    BoxWithConstraints(modifier = modifier) {
        val maxContainerWidthPx = if (maxWidth.value.isFinite()) {
            with(density) { maxWidth.toPx() }.coerceAtLeast(160f)
        } else {
            with(density) { 320.dp.toPx() }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            blocks.forEach { block ->
                when (block) {
                    is LatexSegmentParser.MathTextBlock.DisplayMath -> {
                        val rendered = remember(block.latex, displayMathPx.toInt(), colorArgb) {
                            OfflineLatexBitmapCache.getOrRender(
                                context = context,
                                rawLatex = block.latex,
                                textSizePx = displayMathPx,
                                colorArgb = colorArgb,
                                isDisplay = true
                            )
                        }
                        DisplayFormulaBox(
                            rawLatex = block.latex,
                            rendered = rendered,
                            color = color,
                            fontSize = fontSize
                        )
                    }

                    is LatexSegmentParser.MathTextBlock.Paragraph -> {
                        if (block.segments.size == 1 &&
                            block.segments[0] is LatexSegmentParser.InlineSegment.Text &&
                            (block.segments[0] as LatexSegmentParser.InlineSegment.Text).content.isEmpty()
                        ) {
                            Box(modifier = Modifier.size(2.dp))
                        } else {
                            ParagraphWithInlineMath(
                                segments = block.segments,
                                context = context,
                                inlineMathPx = inlineMathPx,
                                maxWidthPx = maxContainerWidthPx,
                                color = color,
                                colorArgb = colorArgb,
                                fontSize = fontSize,
                                fontWeight = fontWeight,
                                lineHeight = lineHeight
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DisplayFormulaBox(
    rawLatex: String,
    rendered: RenderedFormulaBitmap?,
    color: Color,
    fontSize: TextUnit
) {
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(CortexColors.BgSubtle.copy(alpha = 0.65f))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        if (rendered != null) {
            val wDp = with(density) { rendered.widthPx.toDp() }
            val hDp = with(density) { rendered.heightPx.toDp() }
            Image(
                bitmap = rendered.imageBitmap,
                contentDescription = rawLatex,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(wDp, hDp)
            )
        } else {
            Text(
                text = LatexSegmentParser.toReadableUnicodeFallback(rawLatex),
                color = color,
                fontSize = fontSize,
                fontFamily = MonoFontFamily,
                fontStyle = FontStyle.Italic
            )
        }
    }
}

private sealed interface ParagraphChunk {
    data class InlineFlow(
        val items: List<Pair<LatexSegmentParser.InlineSegment, RenderedFormulaBitmap?>>
    ) : ParagraphChunk

    data class WideMath(
        val latex: String,
        val rendered: RenderedFormulaBitmap
    ) : ParagraphChunk
}

@Composable
private fun ParagraphWithInlineMath(
    segments: List<LatexSegmentParser.InlineSegment>,
    context: android.content.Context,
    inlineMathPx: Float,
    maxWidthPx: Float,
    color: Color,
    colorArgb: Int,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    lineHeight: TextUnit
) {
    val density = LocalDensity.current

    // Pre-render inline math segments and split out any oversized formula wider than 90% of card width
    val chunks = remember(segments, inlineMathPx.toInt(), colorArgb, maxWidthPx.toInt()) {
        val out = mutableListOf<ParagraphChunk>()
        val currentInline = mutableListOf<Pair<LatexSegmentParser.InlineSegment, RenderedFormulaBitmap?>>()

        fun flushInline() {
            if (currentInline.isNotEmpty()) {
                out.add(ParagraphChunk.InlineFlow(currentInline.toList()))
                currentInline.clear()
            }
        }

        for (seg in segments) {
            when (seg) {
                is LatexSegmentParser.InlineSegment.Text -> {
                    currentInline.add(seg to null)
                }
                is LatexSegmentParser.InlineSegment.Math -> {
                    val bmp = OfflineLatexBitmapCache.getOrRender(
                        context = context,
                        rawLatex = seg.latex,
                        textSizePx = inlineMathPx,
                        colorArgb = colorArgb,
                        isDisplay = false
                    )
                    if (bmp != null && bmp.widthPx > maxWidthPx * 0.90f) {
                        flushInline()
                        out.add(ParagraphChunk.WideMath(seg.latex, bmp))
                    } else {
                        currentInline.add(seg to bmp)
                    }
                }
            }
        }
        flushInline()
        out
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        chunks.forEach { chunk ->
            when (chunk) {
                is ParagraphChunk.WideMath -> {
                    DisplayFormulaBox(
                        rawLatex = chunk.latex,
                        rendered = chunk.rendered,
                        color = color,
                        fontSize = fontSize
                    )
                }

                is ParagraphChunk.InlineFlow -> {
                    val inlineContentMap = mutableMapOf<String, InlineTextContent>()
                    var inlineIdx = 0
                    val annotated = buildAnnotatedString {
                        for ((seg, bmp) in chunk.items) {
                            when (seg) {
                                is LatexSegmentParser.InlineSegment.Text -> {
                                    append(seg.content)
                                }
                                is LatexSegmentParser.InlineSegment.Math -> {
                                    if (bmp != null) {
                                        val id = "m_${inlineIdx++}"
                                        val wSp = with(density) { (bmp.widthPx + 1).toSp() }
                                        val hSp = with(density) { (bmp.heightPx + 2).toSp() }
                                        appendInlineContent(id, seg.latex)
                                        inlineContentMap[id] = InlineTextContent(
                                            placeholder = Placeholder(
                                                width = wSp,
                                                height = hSp,
                                                placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                                            )
                                        ) {
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                val imgW = with(density) { bmp.widthPx.toDp() }
                                                val imgH = with(density) { bmp.heightPx.toDp() }
                                                Image(
                                                    bitmap = bmp.imageBitmap,
                                                    contentDescription = seg.latex,
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier.size(imgW, imgH)
                                                )
                                            }
                                        }
                                    } else {
                                        withStyle(
                                            SpanStyle(
                                                fontFamily = MonoFontFamily,
                                                fontStyle = FontStyle.Italic,
                                                color = CortexColors.PrimaryText
                                            )
                                        ) {
                                            append(LatexSegmentParser.toReadableUnicodeFallback(seg.latex))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Adjust lineHeight dynamically if tall fractions/integrals appear inline
                    val tallestPx = chunk.items.maxOfOrNull { it.second?.heightPx ?: 0 } ?: 0
                    val tallestSp = with(density) { (tallestPx + 8).toSp() }
                    val effectiveLineHeight = if (tallestSp.value > lineHeight.value) tallestSp else lineHeight

                    Text(
                        text = annotated,
                        inlineContent = inlineContentMap,
                        style = TextStyle(
                            color = color,
                            fontSize = fontSize,
                            fontWeight = fontWeight,
                            lineHeight = effectiveLineHeight
                        )
                    )
                }
            }
        }
    }
}
