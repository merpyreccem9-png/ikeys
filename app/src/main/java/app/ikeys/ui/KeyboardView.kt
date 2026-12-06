package app.ikeys.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DIGITS = "1234567890"
private const val RU_ROW_1 = "йцукенгшщзх"
private const val RU_ROW_2 = "фывапролджэ"
private const val RU_ROW_3 = "ячсмитьбю"

private enum class ShiftState { Off, Once, Caps }

/** Этап 2: ряд цифр и три буквенных ряда русской раскладки. */
@Composable
fun KeyboardView(
    onText: (String) -> Unit,
    onBackspace: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val m = remember(maxWidth) { KeyMetrics(maxWidth) }
        var shift by remember { mutableStateOf(ShiftState.Off) }
        var lastShiftTap by remember { mutableLongStateOf(0L) }

        val typeLetter: (Char) -> Unit = { ch ->
            val upper = shift != ShiftState.Off
            onText(if (upper) ch.uppercaseChar().toString() else ch.toString())
            if (shift == ShiftState.Once) shift = ShiftState.Off
        }

        val onShiftTap: () -> Unit = {
            val now = SystemClock.uptimeMillis()
            shift = when {
                shift == ShiftState.Caps -> ShiftState.Off
                shift == ShiftState.Once && now - lastShiftTap < 350L -> ShiftState.Caps
                shift == ShiftState.Once -> ShiftState.Off
                else -> ShiftState.Once
            }
            lastShiftTap = now
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Palette.Background)
                .padding(
                    start = m.edge,
                    end = m.edge,
                    top = m.topPad,
                    bottom = m.bottomPad,
                ),
            verticalArrangement = Arrangement.spacedBy(m.rowGap),
        ) {
            DigitRow(m, onText)
            LetterRow(RU_ROW_1, m, shift, typeLetter)
            LetterRow(RU_ROW_2, m, shift, typeLetter)

            Row(horizontalArrangement = Arrangement.spacedBy(m.gap)) {
                Key(
                    modifier = Modifier.width(m.keyWidth),
                    m = m,
                    function = true,
                    onTap = onShiftTap,
                ) { ShiftIcon(shift, m) }

                RU_ROW_3.forEach { ch ->
                    LetterKey(ch, m, shift, typeLetter)
                }

                Key(
                    modifier = Modifier.width(m.keyWidth),
                    m = m,
                    function = true,
                    repeating = true,
                    onTap = onBackspace,
                ) { BackspaceIcon(m) }
            }
        }
    }
}

@Composable
private fun DigitRow(
    m: KeyMetrics,
    onText: (String) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(m.digitGap)) {
        DIGITS.forEach { ch ->
            Key(
                modifier = Modifier.width(m.digitWidth),
                m = m,
                height = m.digitHeight,
                onTap = { onText(ch.toString()) },
            ) {
                KeyLabel(ch.toString(), m)
            }
        }
    }
}

@Composable
private fun KeyLabel(text: String, m: KeyMetrics) {
    val fontSize = with(LocalDensity.current) { m.labelSize.toSp() }
    BasicText(
        text = text,
        maxLines = 1,
        style = TextStyle(
            color = Palette.Label,
            fontSize = fontSize,
            fontWeight = FontWeight.Light,
            fontFamily = FontFamily.SansSerif,
        ),
    )
}

@Composable
private fun LetterRow(
    letters: String,
    m: KeyMetrics,
    shift: ShiftState,
    onLetter: (Char) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(m.gap)) {
        letters.forEach { ch -> LetterKey(ch, m, shift, onLetter) }
    }
}

@Composable
private fun LetterKey(
    ch: Char,
    m: KeyMetrics,
    shift: ShiftState,
    onLetter: (Char) -> Unit,
) {
    val label = if (shift == ShiftState.Off) ch.toString() else ch.uppercaseChar().toString()
    Key(
        modifier = Modifier.width(m.keyWidth),
        m = m,
        onTap = { onLetter(ch) },
    ) {
        KeyLabel(label, m)
    }
}

/**
 * Клавиша: скруглённая, с мягкой тенью снизу.
 * Обычная — срабатывает при отпускании; [repeating] срабатывает сразу
 * и повторяется, пока клавиша удерживается.
 */
@Composable
private fun Key(
    modifier: Modifier,
    m: KeyMetrics,
    function: Boolean = false,
    repeating: Boolean = false,
    height: Dp = m.keyHeight,
    onTap: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val currentOnTap by rememberUpdatedState(onTap)
    val shape = RoundedCornerShape(m.corner)

    val color = when {
        pressed -> Palette.KeyPressed
        function -> Palette.KeyFunction
        else -> Palette.Key
    }

    Box(
        modifier = modifier
            .height(height)
            .drawBehind {
                drawRoundRect(
                    color = Palette.KeyShadow,
                    topLeft = Offset(0f, m.shadowOffset.toPx()),
                    size = size,
                    cornerRadius = CornerRadius(m.corner.toPx()),
                )
            }
            .clip(shape)
            .background(color)
            .pointerInput(repeating) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        if (repeating) {
                            currentOnTap()
                            coroutineScope {
                                val job = launch {
                                    delay(400)
                                    while (true) {
                                        currentOnTap()
                                        delay(45)
                                    }
                                }
                                tryAwaitRelease()
                                job.cancel()
                            }
                        } else {
                            if (tryAwaitRelease()) currentOnTap()
                        }
                        pressed = false
                    },
                )
            },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
private fun ShiftIcon(state: ShiftState, m: KeyMetrics) {
    Canvas(modifier = Modifier.size(m.iconSize)) {
        val s = size.width / 24f
        val arrow = Path().apply {
            moveTo(12f * s, 3.5f * s)
            lineTo(3.5f * s, 12.5f * s)
            lineTo(8.5f * s, 12.5f * s)
            lineTo(8.5f * s, 19f * s)
            lineTo(15.5f * s, 19f * s)
            lineTo(15.5f * s, 12.5f * s)
            lineTo(20.5f * s, 12.5f * s)
            close()
        }
        if (state != ShiftState.Off) {
            drawPath(arrow, Palette.Label, style = Fill)
        }
        drawPath(
            arrow,
            Palette.Label,
            style = Stroke(width = 1.7f * s, join = StrokeJoin.Round),
        )
        if (state == ShiftState.Caps) {
            drawLine(
                color = Palette.Label,
                start = Offset(8.5f * s, 22f * s),
                end = Offset(15.5f * s, 22f * s),
                strokeWidth = 1.7f * s,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun BackspaceIcon(m: KeyMetrics) {
    Canvas(modifier = Modifier.size(m.iconSize)) {
        val s = size.width / 24f
        val outline = Path().apply {
            moveTo(9f * s, 5f * s)
            lineTo(20.5f * s, 5f * s)
            lineTo(20.5f * s, 19f * s)
            lineTo(9f * s, 19f * s)
            lineTo(2.5f * s, 12f * s)
            close()
        }
        drawPath(
            outline,
            Palette.Label,
            style = Stroke(width = 1.6f * s, join = StrokeJoin.Round),
        )
        drawLine(
            color = Palette.Label,
            start = Offset(12.5f * s, 9f * s),
            end = Offset(17f * s, 15f * s),
            strokeWidth = 1.6f * s,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Palette.Label,
            start = Offset(17f * s, 9f * s),
            end = Offset(12.5f * s, 15f * s),
            strokeWidth = 1.6f * s,
            cap = StrokeCap.Round,
        )
    }
}
