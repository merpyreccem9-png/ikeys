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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DIGITS = "1234567890"
private const val RU_ROW_1 = "йцукенгшщзх"
private const val RU_ROW_2 = "фывапролджэ"
private const val RU_ROW_3 = "ячсмитьбю"
private const val LANGUAGE_LABEL = "Русский"

private enum class ShiftState { Off, Once, Caps }
private enum class Screen { Letters, Clipboard }

/** Этап 3: цифры, русские буквы и нижний ряд (пробел, Enter, буфер/запятая). */
@Composable
fun KeyboardView(
    enterKind: EnterKind,
    clipboardItems: List<String>,
    initialSideKey: SideKey,
    onText: (String) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onSideKeyChange: (SideKey) -> Unit,
    onClearClipboard: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val m = remember(maxWidth) { KeyMetrics(maxWidth) }
        var shift by remember { mutableStateOf(ShiftState.Off) }
        var lastShiftTap by remember { mutableLongStateOf(0L) }
        var screen by remember { mutableStateOf(Screen.Letters) }
        var sideKey by remember { mutableStateOf(initialSideKey) }
        var pickerOpen by remember { mutableStateOf(false) }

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
            if (screen == Screen.Letters) {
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
            } else {
                ClipboardPanel(
                    items = clipboardItems,
                    m = m,
                    onPick = onText,
                    onClear = onClearClipboard,
                    modifier = Modifier.height(m.topAreaHeight),
                )
            }

            BottomRow(
                m = m,
                clipboardOpen = screen == Screen.Clipboard,
                sideKey = sideKey,
                enterKind = enterKind,
                onSymbols = {
                    // Символьные экраны появятся на этапе 4.
                    if (screen == Screen.Clipboard) screen = Screen.Letters
                },
                onGlobe = {
                    // Смена языка появится вместе с английской раскладкой (этап 5).
                },
                onSide = {
                    when (sideKey) {
                        SideKey.Comma -> onText(",")
                        SideKey.Clipboard -> {
                            screen = if (screen == Screen.Clipboard) Screen.Letters else Screen.Clipboard
                        }
                    }
                },
                onSideLong = { pickerOpen = true },
                onText = onText,
                onEnter = onEnter,
            )
        }

        if (pickerOpen) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(Unit) { detectTapGestures { pickerOpen = false } },
            )
            SideKeyPicker(
                m = m,
                selected = sideKey,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(
                        start = m.sideKeyX - m.gap,
                        bottom = m.bottomPad + m.keyHeight + m.pickerLift,
                    ),
                onSelect = { choice ->
                    sideKey = choice
                    onSideKeyChange(choice)
                    if (choice == SideKey.Comma && screen == Screen.Clipboard) screen = Screen.Letters
                    pickerOpen = false
                },
            )
        }
    }
}

// ───────────────────────────── Ряды ─────────────────────────────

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

@Composable
private fun BottomRow(
    m: KeyMetrics,
    clipboardOpen: Boolean,
    sideKey: SideKey,
    enterKind: EnterKind,
    onSymbols: () -> Unit,
    onGlobe: () -> Unit,
    onSide: () -> Unit,
    onSideLong: () -> Unit,
    onText: (String) -> Unit,
    onEnter: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(m.bottomGap)) {
        Key(
            modifier = Modifier.width(m.symbolsWidth),
            m = m,
            function = true,
            onTap = onSymbols,
        ) {
            KeyLabel(
                text = if (clipboardOpen) "АБВ" else "!#1",
                m = m,
                size = m.symbolsLabelSize,
                weight = FontWeight.Normal,
            )
        }

        Key(
            modifier = Modifier.width(m.smallKeyWidth),
            m = m,
            function = true,
            onTap = onGlobe,
        ) { GlobeIcon(m) }

        Key(
            modifier = Modifier.width(m.smallKeyWidth),
            m = m,
            function = true,
            onLongPress = onSideLong,
            onTap = onSide,
        ) {
            when (sideKey) {
                SideKey.Clipboard -> ClipboardIcon(m)
                SideKey.Comma -> KeyLabel(",", m)
            }
        }

        Key(
            modifier = Modifier.width(m.spaceWidth),
            m = m,
            onTap = { onText(" ") },
        ) {
            KeyLabel(LANGUAGE_LABEL, m, size = m.spaceLabelSize, weight = FontWeight.Normal)
        }

        Key(
            modifier = Modifier.width(m.smallKeyWidth),
            m = m,
            onTap = { onText(".") },
        ) { KeyLabel(".", m) }

        Key(
            modifier = Modifier.width(m.enterWidth),
            m = m,
            function = true,
            onTap = onEnter,
        ) { EnterIcon(enterKind, m) }
    }
}

// ───────────────────────────── Буфер обмена ─────────────────────────────

@Composable
private fun ClipboardPanel(
    items: List<String>,
    m: KeyMetrics,
    onPick: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(m.panelHeader),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                text = "Буфер обмена",
                style = TextStyle(
                    color = Palette.Label,
                    fontSize = rememberSp(m.panelTitleSize),
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.SansSerif,
                ),
            )
            if (items.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .height(m.panelHeader * 0.7f)
                        .clip(RoundedCornerShape(m.corner))
                        .background(Palette.Key)
                        .onTap(onClear)
                        .padding(horizontal = m.gap * 2),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = "Очистить",
                        style = TextStyle(
                            color = Palette.Label,
                            fontSize = rememberSp(m.panelTextSize),
                            fontWeight = FontWeight.Normal,
                            fontFamily = FontFamily.SansSerif,
                        ),
                    )
                }
            }
        }

        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = "Скопируйте текст — он появится здесь",
                    style = TextStyle(
                        color = Palette.Hint,
                        fontSize = rememberSp(m.panelTextSize),
                        fontFamily = FontFamily.SansSerif,
                    ),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(m.gap),
            ) {
                items(items, key = { it }) { text ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(m.corner))
                            .background(Palette.Key)
                            .onTap { onPick(text) }
                            .padding(horizontal = m.gap * 2, vertical = m.gap * 1.5f),
                    ) {
                        BasicText(
                            text = text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                color = Palette.Label,
                                fontSize = rememberSp(m.panelTextSize),
                                fontWeight = FontWeight.Light,
                                fontFamily = FontFamily.SansSerif,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SideKeyPicker(
    m: KeyMetrics,
    selected: SideKey,
    onSelect: (SideKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .keyShadow(m.shadowOffset, m.corner)
            .clip(RoundedCornerShape(m.corner))
            .background(Palette.Picker)
            .padding(m.gap / 2)
            .height(m.pickerHeight),
        horizontalArrangement = Arrangement.spacedBy(m.gap / 2),
    ) {
        PickerOption(m, selected == SideKey.Clipboard, { onSelect(SideKey.Clipboard) }) {
            ClipboardIcon(m)
        }
        PickerOption(m, selected == SideKey.Comma, { onSelect(SideKey.Comma) }) {
            KeyLabel(",", m)
        }
    }
}

@Composable
private fun PickerOption(
    m: KeyMetrics,
    selected: Boolean,
    onTap: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = Modifier
            .width(m.pickerButtonWidth)
            .height(m.pickerHeight - m.gap)
            .clip(RoundedCornerShape(m.corner * 0.8f))
            .background(if (selected) Palette.PickerSelected else Color.Transparent)
            .onTap(onTap),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

// ───────────────────────────── Клавиша ─────────────────────────────

/**
 * Клавиша: скруглённая, с мягкой тенью снизу.
 * Обычная срабатывает при отпускании; [repeating] срабатывает сразу
 * и повторяется, пока клавиша удерживается; [onLongPress] — по долгому нажатию
 * (в этом случае обычное нажатие не срабатывает).
 */
@Composable
private fun Key(
    modifier: Modifier,
    m: KeyMetrics,
    function: Boolean = false,
    repeating: Boolean = false,
    height: Dp = m.keyHeight,
    onLongPress: (() -> Unit)? = null,
    onTap: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val hasLongPress = onLongPress != null

    val color = when {
        pressed -> Palette.KeyPressed
        function -> Palette.KeyFunction
        else -> Palette.Key
    }

    Box(
        modifier = modifier
            .height(height)
            .keyShadow(m.shadowOffset, m.corner)
            .clip(RoundedCornerShape(m.corner))
            .background(color)
            .pointerInput(repeating, hasLongPress) {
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
                            tryAwaitRelease()
                        }
                        pressed = false
                    },
                    onLongPress = if (hasLongPress) {
                        { currentOnLongPress?.invoke() }
                    } else {
                        null
                    },
                    onTap = if (repeating) {
                        null
                    } else {
                        { currentOnTap() }
                    },
                )
            },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

private fun Modifier.keyShadow(offset: Dp, corner: Dp): Modifier = drawBehind {
    drawRoundRect(
        color = Palette.KeyShadow,
        topLeft = Offset(0f, offset.toPx()),
        size = size,
        cornerRadius = CornerRadius(corner.toPx()),
    )
}

private fun Modifier.onTap(action: () -> Unit): Modifier = composed {
    val current by rememberUpdatedState(action)
    pointerInput(Unit) { detectTapGestures(onTap = { current() }) }
}

@Composable
private fun rememberSp(size: Dp): TextUnit = with(LocalDensity.current) { size.toSp() }

@Composable
private fun KeyLabel(
    text: String,
    m: KeyMetrics,
    size: Dp = m.labelSize,
    weight: FontWeight = FontWeight.Light,
) {
    BasicText(
        text = text,
        maxLines = 1,
        style = TextStyle(
            color = Palette.Label,
            fontSize = rememberSp(size),
            fontWeight = weight,
            fontFamily = FontFamily.SansSerif,
        ),
    )
}

// ───────────────────────────── Иконки ─────────────────────────────

@Composable
private fun LineIcon(m: KeyMetrics, draw: DrawScope.(s: Float) -> Unit) {
    Canvas(modifier = Modifier.size(m.iconSize)) {
        draw(size.width / 24f)
    }
}

private fun DrawScope.seg(s: Float, w: Float, x1: Float, y1: Float, x2: Float, y2: Float) {
    drawLine(
        color = Palette.Label,
        start = Offset(x1 * s, y1 * s),
        end = Offset(x2 * s, y2 * s),
        strokeWidth = w * s,
        cap = StrokeCap.Round,
    )
}

@Composable
private fun ShiftIcon(state: ShiftState, m: KeyMetrics) {
    LineIcon(m) { s ->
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
            seg(s, 1.7f, 8.5f, 22f, 15.5f, 22f)
        }
    }
}

@Composable
private fun BackspaceIcon(m: KeyMetrics) {
    LineIcon(m) { s ->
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
        seg(s, 1.6f, 12.5f, 9f, 17f, 15f)
        seg(s, 1.6f, 17f, 9f, 12.5f, 15f)
    }
}

@Composable
private fun GlobeIcon(m: KeyMetrics) {
    LineIcon(m) { s ->
        val w = 1.5f * s
        drawCircle(Palette.Label, radius = 9f * s, center = Offset(12f * s, 12f * s), style = Stroke(width = w))
        drawOval(
            Palette.Label,
            topLeft = Offset(8f * s, 3f * s),
            size = Size(8f * s, 18f * s),
            style = Stroke(width = w),
        )
        seg(s, 1.5f, 3f, 12f, 21f, 12f)
        seg(s, 1.5f, 4.3f, 7.5f, 19.7f, 7.5f)
        seg(s, 1.5f, 4.3f, 16.5f, 19.7f, 16.5f)
    }
}

@Composable
private fun ClipboardIcon(m: KeyMetrics) {
    LineIcon(m) { s ->
        val w = 1.6f * s
        drawRoundRect(
            Palette.Label,
            topLeft = Offset(5f * s, 4.5f * s),
            size = Size(14f * s, 17f * s),
            cornerRadius = CornerRadius(2.2f * s),
            style = Stroke(width = w),
        )
        drawRoundRect(
            Palette.Label,
            topLeft = Offset(8.5f * s, 2.5f * s),
            size = Size(7f * s, 4f * s),
            cornerRadius = CornerRadius(1.2f * s),
            style = Stroke(width = w),
        )
        seg(s, 1.6f, 8.5f, 11.5f, 15.5f, 11.5f)
        seg(s, 1.6f, 8.5f, 15.5f, 13.5f, 15.5f)
    }
}

@Composable
private fun EnterIcon(kind: EnterKind, m: KeyMetrics) {
    LineIcon(m) { s ->
        val w = 1.7f
        when (kind) {
            EnterKind.Newline -> {
                seg(s, w, 19f, 5f, 19f, 13f)
                seg(s, w, 19f, 13f, 5f, 13f)
                seg(s, w, 9.5f, 8.5f, 5f, 13f)
                seg(s, w, 5f, 13f, 9.5f, 17.5f)
            }
            EnterKind.Go, EnterKind.Next -> {
                seg(s, w, 4f, 12f, 20f, 12f)
                seg(s, w, 14f, 6f, 20f, 12f)
                seg(s, w, 20f, 12f, 14f, 18f)
            }
            EnterKind.Search -> {
                drawCircle(
                    Palette.Label,
                    radius = 6.5f * s,
                    center = Offset(10.5f * s, 10.5f * s),
                    style = Stroke(width = w * s),
                )
                seg(s, w, 15.3f, 15.3f, 20.5f, 20.5f)
            }
            EnterKind.Send -> {
                seg(s, w, 12f, 20f, 12f, 5f)
                seg(s, w, 6f, 11f, 12f, 5f)
                seg(s, w, 12f, 5f, 18f, 11f)
            }
            EnterKind.Done -> {
                seg(s, w, 5f, 12.5f, 10f, 17.5f)
                seg(s, w, 10f, 17.5f, 19f, 7f)
            }
        }
    }
}
