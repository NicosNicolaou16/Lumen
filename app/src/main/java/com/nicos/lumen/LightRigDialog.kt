package com.nicos.lumen

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.isCrossWindowBlurEnabled
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Frosted settings sheet.
 *  - DialogProperties.blurBehindRadius / backgroundBlurRadius / scrimAlpha / windowShape (Compose 1.13)
 *  - Modifier.border with a ShaderBrush(RuntimeShader) edge (Compose 1.13 border improvement)
 *  - Falls back to an opaque panel when the device has cross-window blur disabled
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun LightRigDialog(light: LightState, onDismiss: () -> Unit) {
    val shape = RoundedCornerShape(32.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            blurBehindRadius = 18.dp,
            backgroundBlurRadius = 48.dp,
            scrimAlpha = 0.15f,
            windowShape = shape,
        ),
    ) {
        val blurOn = LocalWindowInfo.current.isCrossWindowBlurEnabled
        val iridescent = remember { RuntimeShader(IRIDESCENT_SHADER) }
        val edge = remember {
            object : ShaderBrush() {
                override fun createShader(size: Size): Shader {
                    iridescent.setFloatUniform("size", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                    return iridescent
                }
            }
        }

        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(if (blurOn) Color(0x330B1020) else Color(0xF20B1020))
                .border(1.5.dp, edge, shape)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(14.dp)
                        .background(light.color, CircleShape),
                )
                Spacer(Modifier.size(10.dp))
                Text("Light rig", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(
                if (blurOn) "window blur: on" else "window blur: off on this device — using solid glass",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
            )

            Label("Focus")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FocusMode.entries.forEach { m ->
                    Chip(m.label, selected = light.mode == m) { light.mode = m }
                }
            }

            RigSlider("Hue", light.hue, 0f..360f) { light.hue = it }
            RigSlider("Intensity", light.intensity, 0.3f..2f) { light.intensity = it }
            RigSlider("Reach", light.reach.value, 120f..520f) { light.reach = it.dp }
            RigSlider("Max blur", light.maxBlur.value, 0f..40f) { light.maxBlur = it.dp }
            RigSlider("Darkness", light.ambient, 0f..0.97f) { light.ambient = it }

            Spacer(Modifier.height(4.dp))
            Text(
                "Drag anywhere to move the light · tap to drop it · double-tap to orbit",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 12.sp,
            )
            Box(
                Modifier
                    .align(Alignment.End)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White)
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Text("Done", color = Color(0xFF05070D), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text.uppercase(),
        color = Color.White.copy(alpha = 0.6f),
        fontSize = 10.sp,
        letterSpacing = 1.6.sp,
        fontFamily = FontFamily.Monospace,
    )
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Color.White else Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(text, color = if (selected) Color(0xFF05070D) else Color.White, fontSize = 13.sp)
    }
}

@Composable
private fun RigSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label(label)
            Text(
                "%.2f".format(value),
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.15f),
            ),
        )
    }
}