package app.ikeys.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

object Palette {
    val Background = Color(0xFF1C1C1E)
    val Key = Color(0xFF3A3A3C)
    val KeyFunction = Color(0xFF2C2C2E)
    val KeyPressed = Color(0xFF58585C)
    val KeyShadow = Color(0x99000000)
    val Label = Color.White
}

/**
 * Все размеры заданы долями ширины экрана (эталон — скриншот 1080 px),
 * поэтому раскладка выглядит одинаково на любом телефоне.
 */
class KeyMetrics(val width: Dp) {
    private fun f(px: Float): Dp = width * (px / 1080f)

    /** Поля слева и справа от ряда. */
    val edge: Dp = f(23f)

    /** Горизонтальный зазор между клавишами. */
    val gap: Dp = f(14.4f)

    /** Вертикальный зазор между рядами. */
    val rowGap: Dp = f(36f)

    val keyHeight: Dp = f(114f)
    val corner: Dp = f(24f)
    val topPad: Dp = f(24f)
    val bottomPad: Dp = f(24f)
    val shadowOffset: Dp = f(3f)

    val labelSize: Dp = f(66f)
    val iconSize: Dp = f(56f)

    /** Ряд цифр: 10 клавиш, ниже и с большим зазором, чем у букв. */
    val digitHeight: Dp = f(94f)
    val digitGap: Dp = f(16f)
    val digitWidth: Dp = (width - edge * 2 - digitGap * 9) / 10

    /** Ширина клавиши в ряду из 11 элементов. */
    val keyWidth: Dp = (width - edge * 2 - gap * 10) / 11
}
