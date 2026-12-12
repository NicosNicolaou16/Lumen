package com.nicos.lumen

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.blur.BlurRadiusSpec
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import androidx.compose.ui.graphics.drawscope.translate

private val Ink = Color(0xFF05070D)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun LumenApp() {
    val light = remember { LightState() }
    var showRig by remember { mutableStateOf(false) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }

    // Frame clock: drives shader time and the idle orbit. Only draw/layout phases read these.
    LaunchedEffect(Unit) {
        var start = -1L
        while (true) {
            withFrameNanos { now ->
                if (start < 0) start = now
                val t = (now - start) / 1_000_000_000f
                light.time = t
                val w = rootSize.width.toFloat()
                val h = rootSize.height.toFloat()
                if (w > 0f && h > 0f) {
                    val target = Offset(
                        w * (0.5f + 0.34f * sin(t * 0.37f)),
                        h * (0.48f + 0.30f * sin(t * 0.23f + 1.3f) * cos(t * 0.11f)),
                    )
                    val p = light.position
                    light.position = when {
                        p == Offset.Unspecified -> target
                        light.autoOrbit && !light.dragging -> lerp(p, target, 0.035f)
                        else -> p
                    }
                }
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Ink)
            .onSizeChanged { rootSize = it }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { light.dragging = true; light.position = it },
                    onDragEnd = { light.dragging = false },
                    onDragCancel = { light.dragging = false },
                    onDrag = { change, _ -> light.position = change.position },
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { light.autoOrbit = false; light.position = it },
                    onDoubleTap = { light.autoOrbit = !light.autoOrbit },
                )
            },
    ) {
        // 1. The scene — focus follows the light (Compose 1.13 progressive blur)
        LitScene(light)

        // 2. The light itself — ambient darkness + additive bloom (AGSL)
        LightOverlay(light)

        // 3. The bulb
        LightOrb(light)

        // 4. Crisp HUD, never blurred
        Hud(
            light = light,
            onOpenRig = { showRig = true },
        )
    }

    if (showRig) {
        LightRigDialog(light = light, onDismiss = { showRig = false })
    }
}

/* ------------------------------------------------------------------------- */
/*  Scene + light-driven progressive blur                                    */
/* ------------------------------------------------------------------------- */

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun LitScene(light: LightState) {
    val maskShader = remember { RuntimeShader(BLUR_MASK_SHADER) }
    val density = LocalDensity.current

    Box(
        Modifier
            .fillMaxSize()
            // Draw-phase lambda: re-evaluated as the light moves, no recomposition.
            .blur {
                val p = light.position
                val reachPx = with(density) { light.reach.toPx() }
                val center = if (p.isSpecifiedSafe()) {
                    DpOffset(p.x.toDp(), p.y.toDp())
                } else {
                    DpOffset(size.width / 2, size.height / 2)
                }
                blurRadiusSpec = when (light.mode) {
                    FocusMode.Off -> BlurRadiusSpec.uniform(0.dp)

                    // Built-in radial: sharp at the bulb, softening out to `reach`
                    FocusMode.Radial -> BlurRadiusSpec.radialGradient(
                        startRadius = 0.dp,
                        endRadius = light.maxBlur,
                        center = center,
                        fallOffRadius = light.reach,
                    )

                    // Procedural: the SAME light falloff used for lighting drives the blur map,
                    // plus caustic rings rippling out of the bulb.
                    FocusMode.Caustic -> BlurRadiusSpec.shader(maxRadius = light.maxBlur.safe) { _ ->
                        maskShader.setFloatUniform("lightPos", center.x.toPx(), center.y.toPx())
                        maskShader.setFloatUniform("reach", reachPx)
                        maskShader.setFloatUniform("intensity", light.intensity)
                        maskShader.setFloatUniform("time", light.time)
                        maskShader.setFloatUniform("caustic", 1f)
                        maskShader
                    }
                }
                edgeTreatment = BlurredEdgeTreatment.Rectangle
            },
    ) {
        Starfield()
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 96.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                maxItemsInEachRow = 2,
            ) {
                Tiles.forEach { tile -> LitCard(tile, light) }
            }
        }
    }
}

private fun Offset.isSpecifiedSafe() = this != Offset.Unspecified && x.isFinite() && y.isFinite()

@Composable
private fun Starfield() {
    Canvas(Modifier.fillMaxSize()) {
        // Faint dot grid + a few warm "stars" so you can actually see the focus fall off.
        val step = 28.dp.toPx()
        var y = step / 2
        var row = 0
        while (y < size.height) {
            var x = if (row % 2 == 0) step / 2 else step
            while (x < size.width) {
                drawCircle(
                    Color.White.copy(alpha = 0.10f),
                    radius = 1.2.dp.toPx(),
                    center = Offset(x, y)
                )
                x += step
            }
            y += step
            row++
        }
        val seeds = listOf(
            0.13f to 0.18f,
            0.82f to 0.12f,
            0.67f to 0.88f,
            0.22f to 0.79f,
            0.9f to 0.55f,
            0.05f to 0.5f
        )
        seeds.forEachIndexed { i, (fx, fy) ->
            drawCircle(
                Brush.radialGradient(
                    listOf(Tiles[i % Tiles.size].a.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(size.width * fx, size.height * fy),
                    radius = 90.dp.toPx(),
                ),
                radius = 90.dp.toPx(),
                center = Offset(size.width * fx, size.height * fy),
            )
        }
    }
}

/* ------------------------------------------------------------------------- */
/*  A card that is lit by the light: shadow, bounce, highlight, sheen, rim   */
/* ------------------------------------------------------------------------- */

data class Tile(val title: String, val subtitle: String, val a: Color, val b: Color)

val Tiles = listOf(
    Tile("Ember", "warm · 2700K", Color(0xFFFF7A45), Color(0xFF8A1C3B)),
    Tile("Tide", "cool · 9000K", Color(0xFF2EC4FF), Color(0xFF1B2A8C)),
    Tile("Moss", "diffuse", Color(0xFF6BE38E), Color(0xFF0F4D3F)),
    Tile("Neon", "rim only", Color(0xFFE65CFF), Color(0xFF3A1170)),
    Tile("Dune", "golden hour", Color(0xFFFFC857), Color(0xFF7A3E12)),
    Tile("Frost", "specular", Color(0xFFB8E1FF), Color(0xFF34466E)),
)

private class Placement {
    var origin = Offset.Zero;
    var size = IntSize.Zero
}

private fun q(v: Float, step: Float) = (v / step).roundToInt() * step

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun LitCard(tile: Tile, light: LightState) {
    val shape: Shape = RoundedCornerShape(26.dp)
    val placement = remember { Placement() }
    val rim = remember { RuntimeShader(RIM_SHADER) }
    val rimBrush = remember { ShaderBrush(rim) }
    val density = LocalDensity.current
    val d = density.density

    // Read in composition: these only change when the sliders move, not every frame
    val lightColor = light.color
    val sheenRadius = with(density) { (light.reach * 0.55f).toPx() }.coerceAtLeast(1f)
    val sheenBrush = remember(lightColor, sheenRadius) {
        Brush.radialGradient(
            listOf(lightColor, Color.Transparent),
            center = Offset.Zero,
            radius = sheenRadius,
        )
    }

    Box(
        Modifier
            .width(150.dp)
            .height(184.dp)
            .onPlaced {
                placement.origin = it.positionInRoot()
                placement.size = it.size
            }
            // Cast shadow: radius/spread are CONSTANT, only offset + alpha move (quantized)
            .dropShadow(shape) {
                val g = geometry(light, placement, d)
                val len = min(g.dist * 0.08f, 46f * d)
                radius = 22f * d
                spread = 2f * d
                offset = Offset(q(g.dir.x * len, 2f), q(g.dir.y * len, 2f))
                color = Color.Black
                alpha = q(0.75f * (0.35f + 0.65f * g.fall), 0.05f)
            }
            // Bounce light
            .dropShadow(shape) {
                val g = geometry(light, placement, d)
                radius = 34f * d
                spread = 4f * d
                offset = Offset(q(-g.dir.x * 10f * d, 2f), q(-g.dir.y * 10f * d, 2f))
                color = lightColor
                alpha = q(0.85f * g.fall * g.fall, 0.05f)
            }
            .clip(shape)
            .drawWithContent {
                drawContent()
                if (light.position == Offset.Unspecified) return@drawWithContent
                val g = geometry(light, placement, d)
                val local = light.position - placement.origin

                // Sheen: reuse one brush, just move it
                translate(local.x, local.y) {
                    drawCircle(
                        sheenBrush,
                        radius = sheenRadius,
                        center = Offset.Zero,
                        alpha = 0.55f * g.fall,
                        blendMode = BlendMode.Screen,
                    )
                }

                // Rim light (shader reused, only uniforms change)
                rim.setFloatUniform("size", size.width, size.height)
                rim.setFloatUniform("lightLocal", local.x, local.y)
                rim.setFloatUniform("reach", light.reach.toPx())
                rim.setFloatUniform("strength", light.intensity)
                rim.setFloatUniform("color", lightColor.red, lightColor.green, lightColor.blue)
                drawOutline(
                    shape.createOutline(size, layoutDirection, this),
                    brush = rimBrush,
                    style = Stroke(width = 3.dp.toPx()),
                    blendMode = BlendMode.Plus,
                )
            }
            .background(Brush.linearGradient(listOf(tile.a, tile.b)))
            .innerShadow(shape) {
                val g = geometry(light, placement, d)
                radius = 16f * d
                spread = 1f * d
                offset = Offset(q(g.dir.x * 6f * d, 2f), q(g.dir.y * 6f * d, 2f))
                color = Color.White
                alpha = q(0.55f * g.fall, 0.05f)
            }
            .innerShadow(shape) {
                val g = geometry(light, placement, d)
                radius = 26f * d
                offset = Offset(q(-g.dir.x * 10f * d, 2f), q(-g.dir.y * 10f * d, 2f))
                color = Color.Black
                alpha = 0.55f
            }
            .padding(16.dp),
    ) {
        Column(Modifier.align(Alignment.BottomStart)) {
            Text(
                tile.title,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                tile.subtitle.uppercase(),
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

private class LightGeom(val dir: Offset, val dist: Float, val fall: Float)

private fun geometry(light: LightState, pl: Placement, density: Float): LightGeom {
    val p = light.position
    if (p == Offset.Unspecified) return LightGeom(Offset(0f, 1f), 0f, 0f)
    val center = pl.origin + Offset(pl.size.width / 2f, pl.size.height / 2f)
    val v = center - p
    val dist = sqrt(v.x * v.x + v.y * v.y)
    val dir = if (dist > 0.001f) v / dist else Offset(0f, 1f)
    val reach = (light.reach.value * density).coerceAtLeast(1f)
    val n = dist / reach
    val fall = (light.intensity / (1f + 3f * n * n)).coerceIn(0f, 1f)
    return LightGeom(dir, dist, fall)
}

/* ------------------------------------------------------------------------- */
/*  Light overlay + bulb                                                     */
/* ------------------------------------------------------------------------- */

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun LightOverlay(light: LightState) {
    val dark = remember { RuntimeShader(DARKNESS_SHADER) }
    val glow = remember { RuntimeShader(GLOW_SHADER) }
    val darkBrush = remember { ShaderBrush(dark) }
    val glowBrush = remember { ShaderBrush(glow) }

    Spacer(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val p = light.position
                if (p == Offset.Unspecified) return@drawBehind
                val reach = light.reach.toPx()
                dark.setFloatUniform("lightPos", p.x, p.y)
                dark.setFloatUniform("reach", reach)
                dark.setFloatUniform("intensity", light.intensity)
                dark.setFloatUniform("ambient", light.ambient)
                drawRect(darkBrush)

                val c = light.color
                glow.setFloatUniform("lightPos", p.x, p.y)
                glow.setFloatUniform("reach", reach)
                glow.setFloatUniform("intensity", light.intensity)
                glow.setFloatUniform("time", light.time)
                glow.setFloatUniform("color", c.red, c.green, c.blue)
                drawRect(glowBrush, blendMode = BlendMode.Plus)
            },
    )
}

@Composable
private fun LightOrb(light: LightState) {
    val size = 22.dp
    val d = LocalDensity.current.density
    Box(
        Modifier
            .offset {
                val p = light.position
                if (p == Offset.Unspecified) IntOffset(-1000, -1000)
                else IntOffset(
                    (p.x - size.toPx() / 2).roundToInt(),
                    (p.y - size.toPx() / 2).roundToInt()
                )
            }
            .size(size)
            .dropShadow(CircleShape) {
                radius = 40f * d
                spread = 6f * d
                color = light.color
                alpha = 0.9f
            }
            .background(
                Brush.radialGradient(listOf(Color.White, Color.White, Color(0xFFFFF4D6))),
                CircleShape,
            ),
    )
}

/* ------------------------------------------------------------------------- */
/*  HUD                                                                      */
/* ------------------------------------------------------------------------- */

@Composable
private fun Hud(light: LightState, onOpenRig: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(20.dp),
    ) {
        Column(Modifier.align(Alignment.TopStart)) {
            Text(
                "LUMEN",
                color = Color.White,
                fontSize = 30.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 8.sp,
            )
            Text(
                "light × blur · Compose 1.13",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
            )
        }

        Row(
            Modifier.align(Alignment.BottomCenter),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassPill(
                text = light.mode.label,
                onClick = {
                    light.mode =
                        FocusMode.entries[(light.mode.ordinal + 1) % FocusMode.entries.size]
                },
            )
            GlassPill(
                text = if (light.autoOrbit) "Orbit ●" else "Orbit ○",
                onClick = { light.autoOrbit = !light.autoOrbit })
            GlassPill(text = "Light rig", onClick = onOpenRig, accent = true)
        }
    }
}

@Composable
fun GlassPill(text: String, onClick: () -> Unit, accent: Boolean = false) {
    val shape = RoundedCornerShape(50)
    val d = LocalDensity.current.density
    Box(
        Modifier
            .dropShadow(shape) {
                radius = 18f * d
                color = Color.Black
                alpha = 0.6f
            }
            .clip(shape)
            .background(if (accent) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.10f))
            .innerShadow(shape) {
                radius = 6f * d
                offset = Offset(0f, 1f * d)
                color = Color.White
                alpha = if (accent) 0f else 0.35f
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        Text(
            text,
            color = if (accent) Ink else Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}