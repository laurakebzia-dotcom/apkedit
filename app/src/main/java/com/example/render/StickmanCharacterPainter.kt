package com.example.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.data.SceneActor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared 2.5D cartoon stickman, vintage vehicle, locomotive, and VFX painter.
 * Used identically by Compose live Stage preview, PNG frame export, and H.264 MP4 video export.
 */
object StickmanCharacterPainter {

    private val INK = Color.parseColor("#111318")
    private val SKIN = Color.parseColor("#FFF8F2")
    private val BLUSH = Color.parseColor("#F59E9E")

    fun resolveRole(actor: SceneActor): String {
        if (actor.roleStyle.isNotBlank() && actor.roleStyle != "AUTO") return actor.roleStyle
        val id = actor.assetId
        return when {
            id.startsWith("stk_outlaw") -> "OUTLAW"
            id.startsWith("stk_sheriff_car") -> "SHERIFF_CAR"
            id.startsWith("stk_sheriff") -> "SHERIFF"
            id.startsWith("stk_police") -> "POLICE"
            id.startsWith("stk_conductor") -> "CONDUCTOR"
            id.startsWith("stk_getaway") -> "GETAWAY_CAR"
            id.startsWith("stk_train") -> "TRAIN"
            id.startsWith("stk_sparks") -> "SPARKS"
            id.startsWith("stk_splash") -> "SPLASH"
            id.startsWith("stk_explosion") -> "EXPLOSION"
            id.startsWith("stk_gauge") -> "GAUGE_CALLOUT"
            actor.category.contains("Astronaut", true) -> "ASTRONAUT"
            actor.category.contains("Diver", true) -> "DIVER"
            actor.category.contains("Robot", true) -> "ROBOT"
            actor.category.contains("Rail Operator", true) -> "CONDUCTOR"
            actor.category.contains("Locomotive", true) -> "TRAIN"
            actor.category.contains("Lighting", true) -> "SPARKS"
            actor.kind == "ASSET" -> "PROP_CUBE"
            else -> "ENGINEER"
        }
    }

    fun parseColorSafe(hex: String, fallback: Int = Color.parseColor("#00E5FF")): Int =
        try { Color.parseColor(hex) } catch (_: Exception) { fallback }

    fun drawActor(
        canvas: Canvas,
        actor: SceneActor,
        cx: Float,
        cy: Float,
        s: Float,
        tSec: Float,
        alpha: Float,
        isSelected: Boolean,
        isPlaying: Boolean
    ) {
        val role = resolveRole(actor)
        val alphaInt = (alpha.coerceIn(0f, 1f) * 255).toInt()
        val accent = parseColorSafe(actor.colorHex)

        // Contact ground shadow (2.5D grounding)
        if (role != "SPARKS" && role != "EXPLOSION" && role != "GAUGE_CALLOUT") {
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((130 * alpha).toInt(), 8, 12, 20)
            }
            val shadowW = when (role) {
                "GETAWAY_CAR", "SHERIFF_CAR", "TRAIN" -> s * 1.45f
                "SPLASH" -> s * 1.05f
                else -> s * 0.62f
            }
            val jumpLift = if (actor.animClip == "JUMP") abs(sin(tSec * 4.5f)) * s * 0.25f else 0f
            canvas.drawOval(
                RectF(cx - shadowW, cy - s * 0.14f + jumpLift * 0.2f, cx + shadowW, cy + s * 0.18f),
                shadowPaint
            )
        }

        // Selection reticle
        if (isSelected) {
            val reticlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (s * 0.055f).coerceAtLeast(3f)
                color = Color.parseColor("#00E5FF")
                pathEffect = DashPathEffect(floatArrayOf(14f, 8f), tSec * 28f)
            }
            val rx = if (role in listOf("GETAWAY_CAR", "SHERIFF_CAR", "TRAIN")) s * 1.6f else s * 0.85f
            canvas.drawOval(RectF(cx - rx, cy - s * 0.24f, cx + rx, cy + s * 0.28f), reticlePaint)
        }

        canvas.save()
        canvas.translate(cx, cy)
        val rotAnim = if (actor.animClip == "ROTATE" && isPlaying) (tSec * 45f) % 360f else 0f
        canvas.rotate(actor.rotationDeg.toFloat() + rotAnim, 0f, -s * 0.6f)
        if (alphaInt < 255) {
            canvas.saveLayerAlpha(RectF(-s * 2.6f, -s * 3.0f, s * 2.6f, s * 1.0f), alphaInt)
        }

        when (role) {
            "GETAWAY_CAR" -> drawVintageCar(canvas, s, tSec, isSheriff = false, isPlaying = isPlaying, accent = accent)
            "SHERIFF_CAR" -> drawVintageCar(canvas, s, tSec, isSheriff = true, isPlaying = isPlaying, accent = accent)
            "TRAIN" -> drawSteamTrain(canvas, s, tSec, isPlaying)
            "SPARKS" -> drawSparksVfx(canvas, s, tSec)
            "SPLASH" -> drawSplashVfx(canvas, s, tSec)
            "EXPLOSION" -> drawExplosionVfx(canvas, s, tSec)
            "GAUGE_CALLOUT" -> drawGaugeCallout(canvas, s, tSec, if (actor.name.contains("56")) "56\" vs 56½\"" else actor.name)
            "ROBOT" -> drawRobotStickman(canvas, s, tSec, accent, actor.animClip, isPlaying)
            "PROP_CUBE" -> drawIsoBlock(canvas, s, accent)
            else -> drawStickmanCharacter(canvas, s, tSec, role, actor.animClip, actor.expression, accent, isPlaying)
        }

        if (alphaInt < 255) canvas.restore()
        canvas.restore()
    }

    private fun inkPaint(width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = INK
        style = Paint.Style.STROKE
        strokeWidth = width.coerceAtLeast(2.2f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private fun fillPaint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
    }

    private fun drawStickmanCharacter(
        canvas: Canvas,
        s: Float,
        tSec: Float,
        role: String,
        clip: String,
        expression: String,
        accent: Int,
        isPlaying: Boolean
    ) {
        val animT = if (isPlaying) tSec else tSec * 0.25f
        val strokeW = (s * 0.085f).coerceAtLeast(3f)
        val limbW = (s * 0.095f).coerceAtLeast(3.4f)
        val ink = inkPaint(strokeW)
        val limb = inkPaint(limbW)

        val bobY = when (clip) {
            "WALK" -> abs(sin(animT * 7.5f)) * -s * 0.08f
            "RUN" -> abs(sin(animT * 12f)) * -s * 0.14f
            "LAUGH" -> abs(sin(animT * 10f)) * -s * 0.09f
            "JUMP" -> -abs(sin(animT * 4.5f)) * s * 0.55f
            "WRENCH" -> sin(animT * 6f) * s * 0.04f
            else -> sin(animT * 2.4f) * -s * 0.025f
        }
        val stride = when (clip) {
            "WALK" -> sin(animT * 7.5f) * s * 0.26f
            "RUN" -> sin(animT * 12f) * s * 0.40f
            "JUMP" -> s * 0.22f
            else -> s * 0.14f
        }

        val hipY = -s * 0.46f + bobY
        val torsoTop = -s * 1.12f + bobY
        val headY = -s * 1.48f + bobY
        val headR = s * 0.36f

        // Legs (stickman rubber hose)
        val lFootX = -stride
        val rFootX = stride
        val lFootY = if (clip == "JUMP") -s * 0.12f + bobY else 0f
        val rFootY = if (clip == "JUMP") -s * 0.20f + bobY else 0f
        canvas.drawLine(-s * 0.09f, hipY, lFootX, lFootY - s * 0.05f, limb)
        canvas.drawLine(s * 0.09f, hipY, rFootX, rFootY - s * 0.05f, limb)

        // Boots
        val bootColor = when (role) {
            "OUTLAW" -> Color.parseColor("#6D4C41")
            "SHERIFF" -> Color.parseColor("#4E342E")
            else -> Color.parseColor("#263238")
        }
        listOf(lFootX to lFootY, rFootX to rFootY).forEach { (fx, fy) ->
            val boot = RectF(fx - s * 0.12f, fy - s * 0.12f, fx + s * 0.18f, fy + s * 0.02f)
            canvas.drawRoundRect(boot, s * 0.06f, s * 0.06f, fillPaint(bootColor))
            canvas.drawRoundRect(boot, s * 0.06f, s * 0.06f, ink)
        }

        // Torso
        val torsoRect = RectF(-s * 0.27f, torsoTop, s * 0.27f, hipY + s * 0.04f)
        val torsoColor = when (role) {
            "OUTLAW" -> Color.parseColor("#E53935")
            "SHERIFF" -> Color.parseColor("#A15A2A")
            "POLICE" -> Color.parseColor("#1E4E8C")
            "CONDUCTOR" -> Color.parseColor("#283593")
            "ASTRONAUT" -> Color.parseColor("#ECEFF1")
            "DIVER" -> Color.parseColor("#FFB300")
            else -> accent
        }
        canvas.drawRoundRect(torsoRect, s * 0.16f, s * 0.16f, fillPaint(torsoColor))
        if (role == "OUTLAW") {
            // Iconic red/white horizontal stripes
            val stripe = fillPaint(Color.WHITE)
            canvas.drawRect(-s * 0.25f, torsoTop + s * 0.16f, s * 0.25f, torsoTop + s * 0.28f, stripe)
            canvas.drawRect(-s * 0.25f, torsoTop + s * 0.40f, s * 0.25f, torsoTop + s * 0.52f, stripe)
        }
        canvas.drawRoundRect(torsoRect, s * 0.16f, s * 0.16f, ink)

        // Sheriff bandana & gold star badge
        if (role == "SHERIFF") {
            val bandana = Path().apply {
                moveTo(-s * 0.24f, torsoTop + s * 0.03f)
                lineTo(s * 0.24f, torsoTop + s * 0.03f)
                lineTo(0f, torsoTop + s * 0.30f)
                close()
            }
            canvas.drawPath(bandana, fillPaint(Color.parseColor("#E53935")))
            canvas.drawPath(bandana, ink)
            drawStar(canvas, s * 0.13f, torsoTop + s * 0.36f, s * 0.10f, Color.parseColor("#FFD54F"), ink)
        } else if (role == "POLICE") {
            drawStar(canvas, s * 0.13f, torsoTop + s * 0.26f, s * 0.09f, Color.parseColor("#FFD54F"), ink)
        }

        // Arms & white cartoon gloves
        val armSwing = when (clip) {
            "WAVE" -> sin(animT * 9f) * s * 0.18f
            "WRENCH" -> sin(animT * 8f) * s * 0.20f
            "LAUGH" -> sin(animT * 10f) * s * 0.08f
            "WALK" -> -stride * 0.8f
            "RUN" -> -stride * 0.9f
            else -> sin(animT * 2.5f) * s * 0.05f
        }
        val shoulderY = torsoTop + s * 0.18f
        val leftHand = when (clip) {
            "WAVE" -> -s * 0.54f to (shoulderY - s * 0.42f + armSwing)
            "WRENCH" -> -s * 0.52f to (shoulderY + s * 0.10f + armSwing)
            "LAUGH" -> -s * 0.44f to (shoulderY + s * 0.12f - armSwing)
            "JUMP" -> -s * 0.52f to (shoulderY - s * 0.44f)
            else -> -s * 0.42f to (shoulderY + s * 0.28f + armSwing)
        }
        val rightHand = when (clip) {
            "WRENCH" -> s * 0.62f to (shoulderY + s * 0.10f + armSwing)
            "LAUGH" -> s * 0.44f to (shoulderY + s * 0.12f + armSwing)
            "JUMP" -> s * 0.52f to (shoulderY - s * 0.44f)
            else -> s * 0.44f to (shoulderY + s * 0.28f - armSwing)
        }
        canvas.drawLine(-s * 0.24f, shoulderY, leftHand.first, leftHand.second, limb)
        canvas.drawLine(s * 0.24f, shoulderY, rightHand.first, rightHand.second, limb)

        // Wrench prop in right hand
        if (clip == "WRENCH") {
            val wx = rightHand.first
            val wy = rightHand.second
            canvas.drawLine(wx, wy, wx + s * 0.34f, wy - s * 0.22f, inkPaint(s * 0.11f))
            canvas.drawLine(wx, wy, wx + s * 0.34f, wy - s * 0.22f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CFD8DC"); strokeWidth = s * 0.055f; strokeCap = Paint.Cap.ROUND
            })
        }

        // White cartoon gloves
        listOf(leftHand, rightHand).forEach { (hx, hy) ->
            canvas.drawCircle(hx, hy, s * 0.10f, fillPaint(Color.WHITE))
            canvas.drawCircle(hx, hy, s * 0.10f, ink)
        }

        // Side hair tufts behind head for outlaw & sheriff
        if (role == "OUTLAW" || role == "SHERIFF") {
            val hairColor = if (role == "SHERIFF") Color.parseColor("#F57C00") else Color.parseColor("#6D4C41")
            val hairP = Path().apply {
                moveTo(-headR * 0.85f, headY - headR * 0.2f)
                lineTo(-headR * 1.28f, headY - headR * 0.05f)
                lineTo(-headR * 1.05f, headY + headR * 0.18f)
                lineTo(-headR * 1.25f, headY + headR * 0.42f)
                lineTo(-headR * 0.80f, headY + headR * 0.5f)
                close()
            }
            canvas.drawPath(hairP, fillPaint(hairColor))
            canvas.drawPath(hairP, ink)
            canvas.save()
            canvas.scale(-1f, 1f, 0f, headY)
            canvas.drawPath(hairP, fillPaint(hairColor))
            canvas.drawPath(hairP, ink)
            canvas.restore()
        }

        // Head circle
        canvas.drawCircle(0f, headY, headR, fillPaint(SKIN))
        canvas.drawCircle(0f, headY, headR, ink)

        // Rosy cheeks
        val blushPaint = fillPaint(BLUSH).apply { alpha = 155 }
        canvas.drawOval(RectF(-headR * 0.72f, headY + headR * 0.08f, -headR * 0.40f, headY + headR * 0.26f), blushPaint)
        canvas.drawOval(RectF(headR * 0.40f, headY + headR * 0.08f, headR * 0.72f, headY + headR * 0.26f), blushPaint)

        // Expressive eyes + blink
        val blink = ((tSec * 1.1f) % 3.8f) > 3.66f
        val effectiveExpr = if (expression == "NEUTRAL" && clip == "LAUGH") "LAUGH" else expression
        drawFaceExpression(canvas, 0f, headY, headR, effectiveExpr, role, blink, ink)

        // Role-specific headgear
        when (role) {
            "OUTLAW" -> {
                val cap = RectF(-headR * 1.02f, headY - headR * 1.18f, headR * 1.05f, headY - headR * 0.56f)
                canvas.drawRoundRect(cap, headR * 0.3f, headR * 0.3f, fillPaint(Color.parseColor("#C89B3C")))
                canvas.drawRoundRect(cap, headR * 0.3f, headR * 0.3f, ink)
                val brim = RectF(-headR * 0.9f, headY - headR * 0.68f, headR * 1.25f, headY - headR * 0.46f)
                canvas.drawRoundRect(brim, headR * 0.14f, headR * 0.14f, fillPaint(Color.parseColor("#9C7526")))
                canvas.drawRoundRect(brim, headR * 0.14f, headR * 0.14f, ink)
            }
            "SHERIFF" -> {
                val hatColor = Color.parseColor("#E6D2B5")
                val brim = RectF(-headR * 1.55f, headY - headR * 0.72f, headR * 1.55f, headY - headR * 0.46f)
                canvas.drawOval(brim, fillPaint(hatColor))
                canvas.drawOval(brim, ink)
                val crown = Path().apply {
                    moveTo(-headR * 0.85f, headY - headR * 0.58f)
                    quadTo(-headR * 0.65f, headY - headR * 1.48f, 0f, headY - headR * 1.26f)
                    quadTo(headR * 0.65f, headY - headR * 1.48f, headR * 0.85f, headY - headR * 0.58f)
                    close()
                }
                canvas.drawPath(crown, fillPaint(hatColor))
                canvas.drawPath(crown, ink)
                canvas.drawRect(-headR * 0.82f, headY - headR * 0.74f, headR * 0.82f, headY - headR * 0.58f, fillPaint(Color.parseColor("#5D4037")))
                drawStar(canvas, 0f, headY - headR * 0.66f, headR * 0.18f, Color.parseColor("#FFD54F"), ink)
            }
            "POLICE", "CONDUCTOR" -> {
                val capColor = Color.parseColor("#1D3557")
                val crown = RectF(-headR * 1.05f, headY - headR * 1.18f, headR * 1.05f, headY - headR * 0.56f)
                canvas.drawRoundRect(crown, headR * 0.25f, headR * 0.25f, fillPaint(capColor))
                canvas.drawRoundRect(crown, headR * 0.25f, headR * 0.25f, ink)
                val visor = RectF(-headR * 0.82f, headY - headR * 0.66f, headR * 1.15f, headY - headR * 0.44f)
                canvas.drawRoundRect(visor, headR * 0.1f, headR * 0.1f, fillPaint(INK))
                canvas.drawCircle(0f, headY - headR * 0.88f, headR * 0.13f, fillPaint(Color.parseColor("#FFD54F")))
            }
            "ASTRONAUT" -> {
                canvas.drawCircle(0f, headY, headR * 1.12f, inkPaint(strokeW * 1.1f))
                canvas.drawRoundRect(
                    RectF(-headR * 0.72f, headY - headR * 0.34f, headR * 0.72f, headY + headR * 0.24f),
                    headR * 0.25f, headR * 0.25f, fillPaint(Color.parseColor("#29B6F6")).apply { alpha = 150 }
                )
            }
            "DIVER" -> {
                canvas.drawCircle(0f, headY, headR * 1.08f, fillPaint(Color.parseColor("#B0BEC5")).apply { alpha = 110 })
                canvas.drawCircle(0f, headY, headR * 1.08f, ink)
            }
            "ENGINEER" -> {
                val hardHat = Path().apply {
                    arcTo(RectF(-headR * 1.05f, headY - headR * 1.18f, headR * 1.05f, headY - headR * 0.25f), 180f, 180f, true)
                    close()
                }
                canvas.drawPath(hardHat, fillPaint(Color.parseColor("#FFB300")))
                canvas.drawPath(hardHat, ink)
                canvas.drawRoundRect(RectF(-headR * 1.16f, headY - headR * 0.72f, headR * 1.16f, headY - headR * 0.56f), 6f, 6f, fillPaint(Color.parseColor("#FB8C00")))
                canvas.drawRoundRect(RectF(-headR * 1.16f, headY - headR * 0.72f, headR * 1.16f, headY - headR * 0.56f), 6f, 6f, ink)
            }
        }
    }

    private fun drawFaceExpression(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        expr: String,
        role: String,
        blink: Boolean,
        ink: Paint
    ) {
        val eyeY = cy - r * 0.14f
        val eyeDx = r * 0.34f
        val faceStroke = Paint(ink).apply { strokeWidth = (r * 0.12f).coerceAtLeast(2.2f) }

        if (blink || expr == "LAUGH" || expr == "HAPPY") {
            // Curved happy/laughing eyes
            listOf(-eyeDx, eyeDx).forEach { dx ->
                val arc = RectF(cx + dx - r * 0.18f, eyeY - r * 0.10f, cx + dx + r * 0.18f, eyeY + r * 0.18f)
                canvas.drawArc(arc, if (expr == "LAUGH") 200f else 190f, 140f, false, faceStroke)
            }
        } else {
            // Open cartoon eyes
            listOf(-eyeDx, eyeDx).forEach { dx ->
                if (expr == "SHOCKED") {
                    canvas.drawCircle(cx + dx, eyeY, r * 0.21f, fillPaint(Color.WHITE))
                    canvas.drawCircle(cx + dx, eyeY, r * 0.21f, faceStroke)
                    canvas.drawCircle(cx + dx, eyeY, r * 0.08f, fillPaint(INK))
                } else {
                    canvas.drawCircle(cx + dx, eyeY, r * 0.12f, fillPaint(INK))
                }
            }
        }

        // Brows
        when (expr) {
            "ANGRY" -> {
                canvas.drawLine(cx - eyeDx - r * 0.18f, eyeY - r * 0.28f, cx - eyeDx + r * 0.16f, eyeY - r * 0.12f, faceStroke)
                canvas.drawLine(cx + eyeDx - r * 0.16f, eyeY - r * 0.12f, cx + eyeDx + r * 0.18f, eyeY - r * 0.28f, faceStroke)
            }
            "SMUG" -> {
                canvas.drawLine(cx - eyeDx - r * 0.16f, eyeY - r * 0.22f, cx - eyeDx + r * 0.16f, eyeY - r * 0.18f, faceStroke)
                canvas.drawLine(cx + eyeDx - r * 0.16f, eyeY - r * 0.24f, cx + eyeDx + r * 0.16f, eyeY - r * 0.30f, faceStroke)
            }
            "SHOCKED" -> {
                canvas.drawLine(cx - eyeDx - r * 0.16f, eyeY - r * 0.34f, cx - eyeDx + r * 0.16f, eyeY - r * 0.36f, faceStroke)
                canvas.drawLine(cx + eyeDx - r * 0.16f, eyeY - r * 0.36f, cx + eyeDx + r * 0.16f, eyeY - r * 0.34f, faceStroke)
            }
        }

        // Bushy mustache for Sheriff / Conductor
        if (role == "SHERIFF" || role == "CONDUCTOR") {
            val mColor = if (role == "SHERIFF") Color.parseColor("#E65100") else Color.parseColor("#ECEFF1")
            val mPath = Path().apply {
                moveTo(cx, cy + r * 0.16f)
                quadTo(cx - r * 0.42f, cy + r * 0.08f, cx - r * 0.56f, cy + r * 0.42f)
                quadTo(cx - r * 0.25f, cy + r * 0.36f, cx, cy + r * 0.28f)
                quadTo(cx + r * 0.25f, cy + r * 0.36f, cx + r * 0.56f, cy + r * 0.42f)
                quadTo(cx + r * 0.42f, cy + r * 0.08f, cx, cy + r * 0.16f)
                close()
            }
            canvas.drawPath(mPath, fillPaint(mColor))
            canvas.drawPath(mPath, faceStroke)
        }

        // Mouth
        val mouthY = cy + r * 0.40f
        when (expr) {
            "LAUGH", "HAPPY" -> {
                val mRect = RectF(cx - r * 0.28f, mouthY - r * 0.18f, cx + r * 0.28f, mouthY + r * 0.20f)
                canvas.drawArc(mRect, 0f, 180f, true, fillPaint(Color.parseColor("#B71C1C")))
                canvas.drawArc(mRect, 0f, 180f, true, faceStroke)
            }
            "SHOCKED" -> {
                canvas.drawOval(RectF(cx - r * 0.15f, mouthY - r * 0.14f, cx + r * 0.15f, mouthY + r * 0.18f), fillPaint(Color.parseColor("#B71C1C")))
                canvas.drawOval(RectF(cx - r * 0.15f, mouthY - r * 0.14f, cx + r * 0.15f, mouthY + r * 0.18f), faceStroke)
            }
            "ANGRY" -> {
                val mRect = RectF(cx - r * 0.22f, mouthY - r * 0.06f, cx + r * 0.22f, mouthY + r * 0.16f)
                canvas.drawRoundRect(mRect, 6f, 6f, fillPaint(Color.WHITE))
                canvas.drawRoundRect(mRect, 6f, 6f, faceStroke)
            }
            "SMUG" -> {
                canvas.drawArc(RectF(cx - r * 0.20f, mouthY - r * 0.12f, cx + r * 0.28f, mouthY + r * 0.12f), 15f, 130f, false, faceStroke)
            }
            else -> {
                canvas.drawLine(cx - r * 0.18f, mouthY, cx + r * 0.18f, mouthY, faceStroke)
            }
        }
    }

    private fun drawVintageCar(
        canvas: Canvas,
        s: Float,
        tSec: Float,
        isSheriff: Boolean,
        isPlaying: Boolean,
        accent: Int
    ) {
        val bounce = if (isPlaying) abs(sin(tSec * 14f)) * -s * 0.04f else 0f
        val ink = inkPaint((s * 0.065f).coerceAtLeast(2.5f))
        val bodyColor = if (isSheriff) Color.parseColor("#263238") else Color.parseColor("#F5C132")
        val trimColor = if (isSheriff) Color.parseColor("#ECEFF1") else Color.parseColor("#4E342E")

        canvas.save()
        canvas.translate(0f, bounce)

        // Headlight glow beam forward
        val beam = Path().apply {
            moveTo(s * 1.15f, -s * 0.62f)
            lineTo(s * 2.25f, -s * 1.05f)
            lineTo(s * 2.25f, -s * 0.10f)
            close()
        }
        canvas.drawPath(beam, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                s * 1.15f, -s * 0.6f, s * 2.25f, -s * 0.6f,
                Color.argb(150, 255, 243, 160), Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
        })

        // Cargo bed (whiskey crates for getaway car)
        if (!isSheriff) {
            val crateBox = RectF(-s * 1.25f, -s * 1.48f, s * 0.10f, -s * 0.42f)
            canvas.drawRoundRect(crateBox, s * 0.06f, s * 0.06f, fillPaint(Color.parseColor("#9E5A28")))
            canvas.drawRoundRect(crateBox, s * 0.06f, s * 0.06f, ink)
            val crateLine = Paint(ink).apply { strokeWidth = (s * 0.04f).coerceAtLeast(1.6f) }
            for (row in 1..2) {
                val ry = -s * 1.48f + row * (s * 0.35f)
                canvas.drawLine(-s * 1.25f, ry, s * 0.10f, ry, crateLine)
                // Bottle glow silhouettes
                for (b in 0..4) {
                    val bx = -s * 1.12f + b * s * 0.24f
                    canvas.drawRect(bx, ry - s * 0.18f, bx + s * 0.10f, ry - s * 0.04f, fillPaint(Color.parseColor("#FF9800")))
                }
            }
        }

        // Cab roof
        val roof = RectF(-s * 1.32f, -s * 1.56f, s * 0.44f, -s * 1.42f)
        canvas.drawRoundRect(roof, s * 0.06f, s * 0.06f, fillPaint(trimColor))
        canvas.drawRoundRect(roof, s * 0.06f, s * 0.06f, ink)

        // Pillars
        canvas.drawLine(s * 0.34f, -s * 1.42f, s * 0.34f, -s * 0.78f, ink)

        // Flashing siren on sheriff car
        if (isSheriff) {
            val sirenOn = sin(tSec * 16f) > 0f
            val sirenColor = if (sirenOn) Color.parseColor("#FF1744") else Color.parseColor("#8E0000")
            if (sirenOn) {
                canvas.drawCircle(s * 0.08f, -s * 1.72f, s * 0.32f, fillPaint(Color.argb(110, 255, 23, 68)))
            }
            canvas.drawCircle(s * 0.08f, -s * 1.66f, s * 0.12f, fillPaint(sirenColor))
            canvas.drawCircle(s * 0.08f, -s * 1.66f, s * 0.12f, ink)
        }

        // Lower chassis & engine hood
        val chassis = RectF(-s * 1.28f, -s * 0.80f, s * 1.22f, -s * 0.30f)
        canvas.drawRoundRect(chassis, s * 0.10f, s * 0.10f, fillPaint(bodyColor))
        canvas.drawRoundRect(chassis, s * 0.10f, s * 0.10f, ink)

        if (isSheriff) {
            canvas.drawRoundRect(RectF(-s * 0.72f, -s * 0.72f, s * 0.10f, -s * 0.36f), 6f, 6f, fillPaint(Color.WHITE))
            drawStar(canvas, -s * 0.32f, -s * 0.54f, s * 0.13f, Color.parseColor("#FFD54F"), ink)
        }

        // Radiator & lamp
        canvas.drawRoundRect(RectF(s * 0.98f, -s * 0.92f, s * 1.22f, -s * 0.34f), 6f, 6f, fillPaint(Color.parseColor("#D4AF37")))
        canvas.drawRoundRect(RectF(s * 0.98f, -s * 0.92f, s * 1.22f, -s * 0.34f), 6f, 6f, ink)
        canvas.drawCircle(s * 1.22f, -s * 0.62f, s * 0.11f, fillPaint(Color.parseColor("#FFF59D")))
        canvas.drawCircle(s * 1.22f, -s * 0.62f, s * 0.11f, ink)

        canvas.restore()

        // Wheels (spinning!)
        val spin = if (isPlaying) tSec * 360f else 0f
        listOf(-s * 0.78f, s * 0.76f).forEach { wx ->
            val wy = -s * 0.24f
            val wr = s * 0.28f
            canvas.drawCircle(wx, wy, wr, fillPaint(Color.parseColor("#1B1F26")))
            canvas.drawCircle(wx, wy, wr * 0.72f, fillPaint(if (isSheriff) Color.WHITE else Color.parseColor("#CFD8DC")))
            canvas.drawCircle(wx, wy, wr * 0.54f, fillPaint(if (isSheriff) Color.parseColor("#E0C080") else Color.parseColor("#90A4AE")))
            canvas.drawCircle(wx, wy, wr, ink)
            canvas.save()
            canvas.rotate(spin, wx, wy)
            for (k in 0..3) {
                val ang = (k * 45.0) * PI / 180.0
                canvas.drawLine(
                    wx + (cos(ang) * wr * 0.5f).toFloat(), wy + (sin(ang) * wr * 0.5f).toFloat(),
                    wx - (cos(ang) * wr * 0.5f).toFloat(), wy - (sin(ang) * wr * 0.5f).toFloat(),
                    Paint(ink).apply { strokeWidth = (s * 0.03f).coerceAtLeast(1.5f) }
                )
            }
            canvas.restore()
            canvas.drawCircle(wx, wy, wr * 0.18f, fillPaint(Color.parseColor("#FFB300")))
        }
    }

    private fun drawSteamTrain(canvas: Canvas, s: Float, tSec: Float, isPlaying: Boolean) {
        val ink = inkPaint((s * 0.065f).coerceAtLeast(2.5f))
        val chug = if (isPlaying) abs(sin(tSec * 12f)) * -s * 0.03f else 0f

        // Billowing smoke puffs
        for (i in 0..3) {
            val phase = ((tSec * 1.4f + i * 0.25f) % 1f)
            val px = s * 0.65f - phase * s * 1.8f
            val py = -s * 1.65f - phase * s * 0.65f
            val pr = s * (0.18f + phase * 0.28f)
            canvas.drawCircle(px, py, pr, fillPaint(Color.argb(((1f - phase) * 195).toInt(), 215, 224, 232)))
        }

        // Headlamp cone
        val cone = Path().apply {
            moveTo(s * 1.25f, -s * 0.92f)
            lineTo(s * 2.5f, -s * 1.45f)
            lineTo(s * 2.5f, -s * 0.22f)
            close()
        }
        canvas.drawPath(cone, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                s * 1.25f, -s * 0.92f, s * 2.5f, -s * 0.92f,
                Color.argb(175, 255, 235, 130), Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
        })

        canvas.save()
        canvas.translate(0f, chug)
        // Cab
        canvas.drawRoundRect(RectF(-s * 1.38f, -s * 1.56f, -s * 0.50f, -s * 0.34f), 8f, 8f, fillPaint(Color.parseColor("#263238")))
        canvas.drawRoundRect(RectF(-s * 1.38f, -s * 1.56f, -s * 0.50f, -s * 0.34f), 8f, 8f, ink)
        canvas.drawRect(-s * 1.22f, -s * 1.34f, -s * 0.68f, -s * 0.96f, fillPaint(Color.parseColor("#FFB300")))

        // Boiler barrel
        val boiler = RectF(-s * 0.54f, -s * 1.22f, s * 1.18f, -s * 0.38f)
        canvas.drawRoundRect(boiler, s * 0.22f, s * 0.22f, fillPaint(Color.parseColor("#1C2430")))
        canvas.drawRoundRect(boiler, s * 0.22f, s * 0.22f, ink)

        // Smokestack
        val stack = RectF(s * 0.52f, -s * 1.66f, s * 0.86f, -s * 1.18f)
        canvas.drawRoundRect(stack, 6f, 6f, fillPaint(Color.parseColor("#1C2430")))
        canvas.drawRoundRect(stack, 6f, 6f, ink)

        // Headlamp
        canvas.drawCircle(s * 1.18f, -s * 0.94f, s * 0.16f, fillPaint(Color.parseColor("#FFF59D")))
        canvas.drawCircle(s * 1.18f, -s * 0.94f, s * 0.16f, ink)

        // Red cowcatcher
        val cow = Path().apply {
            moveTo(s * 1.05f, -s * 0.42f)
            lineTo(s * 1.56f, -s * 0.08f)
            lineTo(s * 1.05f, -s * 0.08f)
            close()
        }
        canvas.drawPath(cow, fillPaint(Color.parseColor("#D32F2F")))
        canvas.drawPath(cow, ink)
        canvas.restore()

        // Drive wheels
        listOf(-s * 0.92f, -s * 0.24f, s * 0.36f, s * 0.86f).forEach { wx ->
            val r = s * 0.26f
            canvas.drawCircle(wx, -r, r, fillPaint(Color.parseColor("#37474F")))
            canvas.drawCircle(wx, -r, r * 0.5f, fillPaint(Color.parseColor("#D32F2F")))
            canvas.drawCircle(wx, -r, r, ink)
        }
    }

    private fun drawSparksVfx(canvas: Canvas, s: Float, tSec: Float) {
        val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeWidth = (s * 0.06f).coerceAtLeast(2.4f)
        }
        for (i in 0..17) {
            val phase = (tSec * 2.6f + i * 0.17f) % 1f
            val angle = -2.85f + (i % 9) * 0.22f
            val dist = s * (0.2f + phase * 1.45f)
            val x1 = cos(angle) * dist
            val y1 = sin(angle) * dist
            val x2 = cos(angle) * (dist + s * 0.30f)
            val y2 = sin(angle) * (dist + s * 0.30f) + phase * phase * s * 0.35f
            sparkPaint.color = if (i % 2 == 0) Color.parseColor("#FFF59D") else Color.parseColor("#FF9800")
            sparkPaint.alpha = ((1f - phase) * 255).toInt()
            canvas.drawLine(x1, y1, x2, y2, sparkPaint)
        }
    }

    private fun drawSplashVfx(canvas: Canvas, s: Float, tSec: Float) {
        val pulse = 0.85f + 0.2f * sin(tSec * 6f)
        val p = Path().apply {
            moveTo(-s * 1.1f * pulse, 0f)
            quadTo(-s * 0.9f, -s * 1.15f * pulse, -s * 0.55f, -s * 0.5f)
            quadTo(-s * 0.35f, -s * 1.4f * pulse, 0f, -s * 0.65f)
            quadTo(s * 0.35f, -s * 1.4f * pulse, s * 0.55f, -s * 0.5f)
            quadTo(s * 0.9f, -s * 1.15f * pulse, s * 1.1f * pulse, 0f)
            close()
        }
        canvas.drawPath(p, fillPaint(Color.parseColor("#4FC3F7")).apply { alpha = 225 })
        canvas.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = (s * 0.055f).coerceAtLeast(2f)
        })
    }

    private fun drawExplosionVfx(canvas: Canvas, s: Float, tSec: Float) {
        val pulse = 0.82f + 0.28f * abs(sin(tSec * 7f))
        val grad = RadialGradient(
            0f, -s * 0.45f, s * 1.35f * pulse,
            intArrayOf(Color.parseColor("#FFF59D"), Color.parseColor("#FF6F00"), Color.parseColor("#D50000"), Color.TRANSPARENT),
            floatArrayOf(0f, 0.42f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, -s * 0.45f, s * 1.35f * pulse, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = grad })
        // Cartoon jagged burst ring
        val burst = Path()
        val points = 12
        for (i in 0 until points * 2) {
            val r = if (i % 2 == 0) s * 1.05f * pulse else s * 0.55f * pulse
            val ang = i * PI / points
            val bx = (cos(ang) * r).toFloat()
            val by = -s * 0.45f + (sin(ang) * r).toFloat()
            if (i == 0) burst.moveTo(bx, by) else burst.lineTo(bx, by)
        }
        burst.close()
        canvas.drawPath(burst, fillPaint(Color.parseColor("#FFB300")).apply { alpha = 195 })
    }

    private fun drawGaugeCallout(canvas: Canvas, s: Float, tSec: Float, label: String) {
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFD54F")
            strokeWidth = (s * 0.075f).coerceAtLeast(3f)
            strokeCap = Paint.Cap.ROUND
        }
        val halfW = s * 1.25f
        canvas.drawLine(-halfW, -s * 0.2f, halfW, -s * 0.2f, glow)
        canvas.drawLine(-halfW, -s * 0.48f, -halfW, s * 0.08f, glow)
        canvas.drawLine(halfW, -s * 0.48f, halfW, s * 0.08f, glow)

        val badge = RectF(-s * 0.92f, -s * 0.86f, s * 0.92f, -s * 0.36f)
        canvas.drawRoundRect(badge, 12f, 12f, fillPaint(Color.argb(225, 11, 14, 20)))
        canvas.drawRoundRect(badge, 12f, 12f, glow)

        val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            textSize = (s * 0.32f).coerceAtLeast(16f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(label.take(18), 0f, -s * 0.50f, txt)
    }

    private fun drawRobotStickman(
        canvas: Canvas,
        s: Float,
        tSec: Float,
        accent: Int,
        clip: String,
        isPlaying: Boolean
    ) {
        val hover = if (isPlaying || clip == "HOVER") sin(tSec * 3.2f) * s * 0.14f else 0f
        val ink = inkPaint((s * 0.065f).coerceAtLeast(2.4f))
        val y = -s * 1.05f + hover
        val body = RectF(-s * 0.42f, y - s * 0.32f, s * 0.42f, y + s * 0.32f)
        canvas.drawRoundRect(body, s * 0.18f, s * 0.18f, fillPaint(Color.parseColor("#263238")))
        canvas.drawRoundRect(body, s * 0.18f, s * 0.18f, ink)
        canvas.drawRoundRect(RectF(-s * 0.28f, y - s * 0.12f, s * 0.28f, y + s * 0.12f), 8f, 8f, fillPaint(accent))
        canvas.drawLine(-s * 0.72f, y - s * 0.42f, -s * 0.22f, y - s * 0.42f, ink)
        canvas.drawLine(s * 0.22f, y - s * 0.42f, s * 0.72f, y - s * 0.42f, ink)
    }

    private fun drawIsoBlock(canvas: Canvas, s: Float, accent: Int) {
        val ink = inkPaint((s * 0.05f).coerceAtLeast(2f))
        val top = Path().apply {
            moveTo(0f, -s * 1.15f); lineTo(s * 0.62f, -s * 0.78f); lineTo(0f, -s * 0.42f); lineTo(-s * 0.62f, -s * 0.78f); close()
        }
        val left = Path().apply {
            moveTo(-s * 0.62f, -s * 0.78f); lineTo(0f, -s * 0.42f); lineTo(0f, 0f); lineTo(-s * 0.62f, -s * 0.36f); close()
        }
        val right = Path().apply {
            moveTo(s * 0.62f, -s * 0.78f); lineTo(0f, -s * 0.42f); lineTo(0f, 0f); lineTo(s * 0.62f, -s * 0.36f); close()
        }
        canvas.drawPath(top, fillPaint(accent))
        canvas.drawPath(left, fillPaint(Color.parseColor("#33415A")))
        canvas.drawPath(right, fillPaint(Color.parseColor("#1E2636")))
        canvas.drawPath(top, ink); canvas.drawPath(left, ink); canvas.drawPath(right, ink)
    }

    private fun drawStar(canvas: Canvas, cx: Float, cy: Float, r: Float, fillColor: Int, stroke: Paint) {
        val p = Path()
        for (i in 0..9) {
            val rad = if (i % 2 == 0) r else r * 0.46f
            val ang = (i * 36.0 - 90.0) * PI / 180.0
            val px = cx + (cos(ang) * rad).toFloat()
            val py = cy + (sin(ang) * rad).toFloat()
            if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
        }
        p.close()
        canvas.drawPath(p, fillPaint(fillColor))
        canvas.drawPath(p, Paint(stroke).apply { strokeWidth = (r * 0.18f).coerceAtLeast(1.4f) })
    }
}
