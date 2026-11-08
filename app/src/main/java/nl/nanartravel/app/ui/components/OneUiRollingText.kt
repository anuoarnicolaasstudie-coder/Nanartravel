package nl.nanartravel.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import nl.nanartravel.app.ui.theme.oneUiRollTransition

/**
 * Splits text into the parts that roll on their own: every digit separately, everything in between as
 * one run. "Over 12:04" becomes ["Over ", "1", "2", ":", "0", "4"], so a ticking clock moves one digit
 * while the words around it keep their kerning.
 */
internal fun rollingSegments(text: String): List<String> {
    val segments = ArrayList<String>()
    val run = StringBuilder()
    for (ch in text) {
        if (ch.isDigit()) {
            if (run.isNotEmpty()) segments += run.toString()
            run.clear()
            segments += ch.toString()
        } else {
            run.append(ch)
        }
    }
    if (run.isNotEmpty()) segments += run.toString()
    return segments
}

/**
 * Text whose digits roll (vertical slide + fade) when they change, for clocks and countdowns.
 * Shrinks to fit rather than wrapping or cutting off when the text is wider than the available space.
 */
@Composable
fun OneUiRollingText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
) {
    val segments = remember(text) { rollingSegments(text) }
    val tabular = remember(style) { style.merge(TextStyle(fontFeatureSettings = "tnum")) }
    Row(
        modifier = modifier
            .scaleDownToFitWidth()
            .clearAndSetSemantics { contentDescription = text },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        segments.forEachIndexed { index, segment ->
            key(index) {
                AnimatedContent(
                    targetState = segment,
                    transitionSpec = { oneUiRollTransition(upward = targetState > initialState) },
                    label = "rollingSegment",
                ) { shown ->
                    Text(text = shown, style = tabular, color = color, fontWeight = fontWeight, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

private fun Modifier.scaleDownToFitWidth(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
    val overflowing = constraints.hasBoundedWidth && placeable.width > constraints.maxWidth
    val scale = if (overflowing) constraints.maxWidth / placeable.width.toFloat() else 1f
    val width = (placeable.width * scale).roundToInt()
    val height = (placeable.height * scale).roundToInt()
    layout(width, height) {
        placeable.placeWithLayer((width - placeable.width) / 2, (height - placeable.height) / 2) {
            scaleX = scale
            scaleY = scale
        }
    }
}
