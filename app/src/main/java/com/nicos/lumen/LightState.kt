package com.nicos.lumen

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class FocusMode(val label: String) {
    Radial("Spotlight"),
    Caustic("Caustic"),
    Off("Off"),
}

/**
 * The single source of truth for the light. Position and time are only ever read
 * in draw / layout lambdas, so moving the light never triggers recomposition.
 */
@Stable
class LightState {
    var position by mutableStateOf(Offset.Unspecified)
    var time by mutableFloatStateOf(0f)

    var hue by mutableFloatStateOf(36f)
    var intensity by mutableFloatStateOf(1.15f)
    var reach by mutableStateOf(260.dp)
    var maxBlur by mutableStateOf(22.dp)
    var ambient by mutableFloatStateOf(0.84f)
    var mode by mutableStateOf(FocusMode.Caustic)
    var autoOrbit by mutableStateOf(true)
    var dragging by mutableStateOf(false)

    val color: Color get() = Color.hsv(hue, 0.55f, 1f)
}

val Dp.safe: Dp get() = if (this < 1.dp) 1.dp else this