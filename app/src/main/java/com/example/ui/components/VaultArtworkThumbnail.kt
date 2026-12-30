package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas

fun parseSafeColor(hex: String, fallback: Color = Color(0xFF00E5FF)): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}

@Composable
fun VaultArtworkThumbnail(
    kind: String,
    shapeCode: Int,
    colorHex: String,
    modifier: Modifier = Modifier,
    roleStyle: String = "AUTO"
) {
    val accent = parseSafeColor(colorHex)
    Box(
        modifier = modifier.background(
            Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.24f), Color(0xFF0D121C))
            )
        )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle isometric CAD floor lines
            val gridColor = accent.copy(alpha = 0.14f)
            val cx = size.width / 2f
            val base = size.height * 0.80f
            drawLine(gridColor, Offset(cx - size.width * 0.42f, base), Offset(cx, base + size.height * 0.12f), 1.2f)
            drawLine(gridColor, Offset(cx + size.width * 0.42f, base), Offset(cx, base + size.height * 0.12f), 1.2f)
            drawLine(gridColor, Offset(cx - size.width * 0.42f, base), Offset(cx, base - size.height * 0.12f), 1.2f)
            drawLine(gridColor, Offset(cx + size.width * 0.42f, base), Offset(cx, base - size.height * 0.12f), 1.2f)

            val unit = minOf(size.width, size.height)
            if (roleStyle != "AUTO") {
                drawIntoCanvas { composeCanvas ->
                    val dummy = com.example.data.SceneActor(
                        kind = kind,
                        colorHex = colorHex,
                        roleStyle = roleStyle,
                        animClip = if (roleStyle == "SHERIFF") "LAUGH" else "IDLE",
                        expression = when (roleStyle) {
                            "OUTLAW" -> "SMUG"
                            "SHERIFF" -> "LAUGH"
                            else -> "HAPPY"
                        }
                    )
                    com.example.render.StickmanCharacterPainter.drawActor(
                        canvas = composeCanvas.nativeCanvas,
                        actor = dummy,
                        cx = cx,
                        cy = base,
                        s = unit * 0.34f,
                        tSec = 0.4f,
                        alpha = 1f,
                        isSelected = false,
                        isPlaying = false
                    )
                }
            } else {
                // Contact shadow
                drawOval(
                    color = Color.Black.copy(alpha = 0.45f),
                    topLeft = Offset(cx - size.width * 0.24f, base - size.height * 0.06f),
                    size = Size(size.width * 0.48f, size.height * 0.12f)
                )
                if (kind == "CHARACTER") {
                    drawStylizedCharacter(cx, base, unit * 0.36f, accent, shapeCode)
                } else {
                    drawStylizedAsset(cx, base, unit * 0.38f, accent, shapeCode)
                }
            }
        }
    }
}

fun DrawScope.drawStylizedCharacter(
    cx: Float,
    feetY: Float,
    s: Float,
    accent: Color,
    variant: Int
) {
    val bodyDark = Color(0xFF232C3D)
    val visor = Color(0xFFE0F7FA)

    when (variant % 8) {
        6 -> {
            // Robotics & Drone
            val hoverY = feetY - s * 1.15f
            drawOval(
                color = accent.copy(alpha = 0.28f),
                topLeft = Offset(cx - s * 0.52f, hoverY - s * 0.34f),
                size = Size(s * 1.04f, s * 0.68f)
            )
            drawRoundRect(
                color = bodyDark,
                topLeft = Offset(cx - s * 0.42f, hoverY - s * 0.26f),
                size = Size(s * 0.84f, s * 0.52f),
                cornerRadius = CornerRadius(s * 0.18f, s * 0.18f)
            )
            drawRoundRect(
                color = accent,
                topLeft = Offset(cx - s * 0.28f, hoverY - s * 0.1f),
                size = Size(s * 0.56f, s * 0.16f),
                cornerRadius = CornerRadius(s * 0.08f, s * 0.08f)
            )
            // Side rotors
            drawLine(accent, Offset(cx - s * 0.68f, hoverY - s * 0.34f), Offset(cx - s * 0.22f, hoverY - s * 0.34f), strokeWidth = s * 0.1f, cap = StrokeCap.Round)
            drawLine(accent, Offset(cx + s * 0.22f, hoverY - s * 0.34f), Offset(cx + s * 0.68f, hoverY - s * 0.34f), strokeWidth = s * 0.1f, cap = StrokeCap.Round)
        }
        else -> {
            // Legs
            drawRoundRect(
                color = bodyDark,
                topLeft = Offset(cx - s * 0.26f, feetY - s * 0.56f),
                size = Size(s * 0.2f, s * 0.56f),
                cornerRadius = CornerRadius(s * 0.08f)
            )
            drawRoundRect(
                color = bodyDark,
                topLeft = Offset(cx + s * 0.06f, feetY - s * 0.56f),
                size = Size(s * 0.2f, s * 0.56f),
                cornerRadius = CornerRadius(s * 0.08f)
            )
            // Torso armored jacket
            drawRoundRect(
                color = accent,
                topLeft = Offset(cx - s * 0.32f, feetY - s * 1.18f),
                size = Size(s * 0.64f, s * 0.68f),
                cornerRadius = CornerRadius(s * 0.16f)
            )
            // Chest rim highlight
            drawRoundRect(
                color = Color.White.copy(alpha = 0.28f),
                topLeft = Offset(cx - s * 0.22f, feetY - s * 1.06f),
                size = Size(s * 0.44f, s * 0.16f),
                cornerRadius = CornerRadius(s * 0.06f)
            )
            // Head / Helmet
            val headCenterY = feetY - s * 1.48f
            drawCircle(color = bodyDark, radius = s * 0.26f, center = Offset(cx, headCenterY))
            drawCircle(
                color = accent.copy(alpha = 0.85f),
                radius = s * 0.26f,
                center = Offset(cx, headCenterY),
                style = Stroke(width = s * 0.06f)
            )
            // Visor strip
            drawRoundRect(
                color = visor,
                topLeft = Offset(cx - s * 0.16f, headCenterY - s * 0.07f),
                size = Size(s * 0.32f, s * 0.13f),
                cornerRadius = CornerRadius(s * 0.06f)
            )
        }
    }
}

fun DrawScope.drawStylizedAsset(
    cx: Float,
    baseY: Float,
    s: Float,
    accent: Color,
    variant: Int
) {
    val sideDark = Color(0xFF1E2636)
    val sideMid = Color(0xFF33415A)
    when (variant % 8) {
        0 -> {
            // Locomotive silhouette
            val body = Path().apply {
                moveTo(cx - s * 0.72f, baseY - s * 0.1f)
                lineTo(cx - s * 0.72f, baseY - s * 0.68f)
                lineTo(cx + s * 0.28f, baseY - s * 0.68f)
                lineTo(cx + s * 0.78f, baseY - s * 0.30f)
                lineTo(cx + s * 0.78f, baseY - s * 0.1f)
                close()
            }
            drawPath(body, color = accent)
            drawRect(sideDark, topLeft = Offset(cx - s * 0.56f, baseY - s * 0.52f), size = Size(s * 0.66f, s * 0.2f))
            drawCircle(Color(0xFFFFE082), radius = s * 0.09f, center = Offset(cx + s * 0.62f, baseY - s * 0.24f))
            drawCircle(sideDark, radius = s * 0.11f, center = Offset(cx - s * 0.42f, baseY - s * 0.08f))
            drawCircle(sideDark, radius = s * 0.11f, center = Offset(cx + s * 0.12f, baseY - s * 0.08f))
        }
        2 -> {
            // Submersible capsule
            drawOval(
                color = accent,
                topLeft = Offset(cx - s * 0.66f, baseY - s * 0.92f),
                size = Size(s * 1.32f, s * 0.76f)
            )
            drawCircle(Color(0xFF0A2433), radius = s * 0.20f, center = Offset(cx + s * 0.28f, baseY - s * 0.54f))
            drawCircle(Color.Cyan.copy(alpha = 0.75f), radius = s * 0.12f, center = Offset(cx + s * 0.28f, baseY - s * 0.54f))
            drawRect(sideDark, topLeft = Offset(cx - s * 0.22f, baseY - s * 1.12f), size = Size(s * 0.44f, s * 0.24f))
        }
        7 -> {
            // Volumetric light cone / beacon
            val beam = Path().apply {
                moveTo(cx, baseY - s * 1.32f)
                lineTo(cx - s * 0.68f, baseY - s * 0.06f)
                lineTo(cx + s * 0.68f, baseY - s * 0.06f)
                close()
            }
            drawPath(
                beam,
                brush = Brush.verticalGradient(
                    colors = listOf(accent.copy(alpha = 0.78f), accent.copy(alpha = 0.04f)),
                    startY = baseY - s * 1.3f,
                    endY = baseY
                )
            )
            drawCircle(Color.White, radius = s * 0.13f, center = Offset(cx, baseY - s * 1.32f))
        }
        else -> {
            // Isometric 3D engineering module cube
            val top = Path().apply {
                moveTo(cx, baseY - s * 1.24f)
                lineTo(cx + s * 0.62f, baseY - s * 0.88f)
                lineTo(cx, baseY - s * 0.52f)
                lineTo(cx - s * 0.62f, baseY - s * 0.88f)
                close()
            }
            val left = Path().apply {
                moveTo(cx - s * 0.62f, baseY - s * 0.88f)
                lineTo(cx, baseY - s * 0.52f)
                lineTo(cx, baseY - s * 0.04f)
                lineTo(cx - s * 0.62f, baseY - s * 0.40f)
                close()
            }
            val right = Path().apply {
                moveTo(cx + s * 0.62f, baseY - s * 0.88f)
                lineTo(cx, baseY - s * 0.52f)
                lineTo(cx, baseY - s * 0.04f)
                lineTo(cx + s * 0.62f, baseY - s * 0.40f)
                close()
            }
            drawPath(top, color = accent)
            drawPath(left, color = sideMid)
            drawPath(right, color = sideDark)
            drawPath(top, color = Color.White.copy(alpha = 0.45f), style = Stroke(width = s * 0.04f))
        }
    }
}
