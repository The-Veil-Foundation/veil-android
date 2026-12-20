package dev.local.veil.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The sky and ridges use the same tonal roles as the controls. Cache the
 * silhouettes so ticking the connection timer never rebuilds the illustration. */
@Composable
internal fun Modifier.valley(sky: Color, ink: Color): Modifier {
    val colors = MaterialTheme.colorScheme
    val night = colors.surface.luminance() < .4f
    val light = if (night) colors.tertiary else lerp(colors.tertiaryContainer, Color.White, .42f)
    val cloud = if (night) light.copy(alpha = .14f) else Color.White.copy(alpha = .62f)
    val far = lerp(sky, ink, .24f)
    val middle = lerp(sky, ink, .48f)
    val near = lerp(sky, ink, .74f)
    return drawWithCache {
        val w = size.width
        val h = size.height
        val depth = minOf(h * .66f, 162.dp.toPx())
        fun y(t: Float) = h - depth * t
        fun ridge(vararg points: Pair<Float, Float>) = Path().apply {
            moveTo(0f, h)
            for ((x, altitude) in points) lineTo(w * x, y(altitude))
            lineTo(w, h)
            close()
        }
        val peaks = ridge(0f to .71f, .07f to .8f, .12f to .74f, .215f to .96f, .29f to .8f,
            .33f to .83f, .50f to .48f, .69f to .82f, .73f to .78f, .83f to 1.02f,
            .895f to .91f, .92f to .93f, 1f to .76f)
        val facets = Path().apply {
            moveTo(.215f*w, y(.96f)); lineTo(.19f*w, y(.76f)); lineTo(.23f*w, y(.79f))
            lineTo(.19f*w, h); lineTo(0f, h); lineTo(.12f*w, y(.74f)); close()
            moveTo(.83f*w, y(1.02f)); lineTo(.805f*w, y(.81f)); lineTo(.83f*w, y(.84f))
            lineTo(.78f*w, h); lineTo(.62f*w, h); lineTo(.73f*w, y(.78f)); close()
        }
        val hills = Path().apply {
            moveTo(0f, y(.89f))
            cubicTo(w*.18f, y(.81f), w*.29f, y(.38f), w*.6f, y(.53f))
            cubicTo(w*.85f, y(.61f), w*.88f, y(.83f), w, y(.84f))
            lineTo(w, h); lineTo(0f, h); close()
        }
        val slope = Path().apply {
            moveTo(0f, y(.71f))
            cubicTo(w*.28f, y(.56f), w*.36f, y(.16f), w, y(.7f))
            lineTo(w, h); lineTo(0f, h); close()
        }
        val forest = Path().apply {
            moveTo(0f, y(.54f))
            cubicTo(w*.2f, y(.32f), w*.28f, y(.31f), w*.52f, y(.29f))
            cubicTo(w*.74f, y(.29f), w*.91f, y(.5f), w, y(.52f))
            lineTo(w, h); lineTo(0f, h); close()
        }
        fun pine(x: Float, base: Float, height: Float) {
            val cx = x * w
            val top = y(base) - height * depth
            for (i in 0..2) {
                val r = height * depth * (.115f + .043f * i)
                forest.moveTo(cx, top + height*depth*.21f*i)
                forest.lineTo(cx - r, top + height*depth*(.48f + .26f*i))
                forest.lineTo(cx + r, top + height*depth*(.48f + .26f*i))
                forest.close()
            }
        }
        pine(.019f,.46f,.49f); pine(.064f,.42f,.34f); pine(.107f,.385f,.42f)
        pine(.149f,.355f,.24f); pine(.19f,.32f,.16f); pine(.79f,.31f,.16f)
        pine(.825f,.35f,.25f); pine(.875f,.38f,.46f); pine(.916f,.425f,.3f)
        pine(.963f,.44f,.56f); pine(.999f,.46f,.39f)
        val clouds = Path()
        fun puff(x: Float, bottom: Float, span: Float) {
            val left = x*w
            val b = y(bottom)
            val s = span*w
            clouds.moveTo(left,b)
            clouds.relativeCubicTo(0f,-s*.1f,s*.1f,-s*.15f,s*.26f,-s*.15f)
            clouds.relativeCubicTo(s*.07f,-s*.21f,s*.4f,-s*.22f,s*.46f,s*.02f)
            clouds.relativeCubicTo(s*.13f,-s*.04f,s*.24f,0f,s*.28f,s*.13f)
            clouds.close()
        }
        puff(-.06f,1.08f,.23f); puff(.855f,1.14f,.22f)
        val sun = Offset(.818f*w, y(.985f))
        val r = minOf(w*.07f,depth*.16f)
        onDrawBehind {
            drawRect(sky)
            drawCircle(light.copy(alpha = .22f), r*1.36f, sun)
            drawCircle(light, r, sun)
            if (night) drawCircle(sky,r*.9f,sun - Offset(.38f*r,.32f*r))
            drawPath(clouds,cloud)
            drawPath(peaks,far)
            drawPath(facets,lerp(far,sky,.45f))
            drawPath(hills,middle)
            drawPath(slope,near)
            drawPath(forest,ink)
        }
    }
}

internal fun Modifier.bloom(color: Color) = drawWithCache {
    val flower = Path()
    val radius = size.minDimension / 2f
    for (i in 0 until 192) {
        val angle = 2 * PI * i / 192
        val r = radius * (.963 + .037 * cos(12 * angle))
        val x = size.width / 2f + (r * cos(angle)).toFloat()
        val y = size.height / 2f + (r * sin(angle)).toFloat()
        if (i == 0) flower.moveTo(x, y) else flower.lineTo(x, y)
    }
    flower.close()
    onDrawBehind { drawPath(flower, color) }
}
