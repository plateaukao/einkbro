package info.plateaukao.einkbro.view.compose

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit

/**
 * Pure-Compose single-line text that truncates from the middle (`prefix…suffix`)
 * when [text] exceeds the available width, avoiding per-row `AndroidView { TextView }`
 * allocations in scrolling lists.
 */
@Composable
fun MiddleEllipsisText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign? = null,
    style: TextStyle = LocalTextStyle.current,
) {
    val textMeasurer = rememberTextMeasurer()
    val mergedStyle = style.merge(
        TextStyle(
            color = color,
            fontSize = fontSize,
            textAlign = textAlign ?: TextAlign.Unspecified,
        )
    )

    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = constraints.maxWidth
        val displayText = remember(text, maxWidthPx, mergedStyle) {
            if (text.isEmpty() || maxWidthPx <= 0) {
                text
            } else {
                ellipsizeMiddle(text) { candidate ->
                    textMeasurer.measure(
                        text = candidate,
                        style = mergedStyle,
                        maxLines = 1,
                        softWrap = false,
                    ).size.width <= maxWidthPx
                }
            }
        }
        Text(
            text = displayText,
            style = mergedStyle,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

internal fun ellipsizeMiddle(text: String, fits: (String) -> Boolean): String {
    if (text.isEmpty() || fits(text)) return text
    if (!fits(ELLIPSIS)) return ""

    var low = 0
    var high = text.length - 1
    var best = ELLIPSIS
    while (low <= high) {
        val mid = (low + high) ushr 1
        val candidate = buildMiddleTruncated(text, mid)
        if (fits(candidate)) {
            best = candidate
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    return best
}

private fun buildMiddleTruncated(text: String, keepChars: Int): String {
    if (keepChars <= 0) return ELLIPSIS
    var left = (keepChars + 1) / 2
    var right = keepChars / 2
    // Avoid splitting UTF-16 surrogate pairs at either boundary.
    if (left > 0 && left < text.length && Character.isHighSurrogate(text[left - 1])) {
        left--
    }
    val rightStart = text.length - right
    if (right > 0 && rightStart in 1 until text.length && Character.isLowSurrogate(text[rightStart])) {
        right--
    }
    val prefix = if (left > 0) text.substring(0, left) else ""
    val suffix = if (right > 0) text.substring(text.length - right) else ""
    return "$prefix$ELLIPSIS$suffix"
}

private const val ELLIPSIS = "\u2026"
