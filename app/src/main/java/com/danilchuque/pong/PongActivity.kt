package com.danilchuque.pong

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.random.Random

class PongActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val chrome = android.graphics.Color.rgb(23, 25, 28)
        window.statusBarColor = chrome
        window.navigationBarColor = chrome
        window.decorView.systemUiVisibility = 0
        setContent { PongGame() }
    }
}

private val FieldColor = Color(0xFF141619)

private data class FlameParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var age: Float,
    val lifetime: Float,
    val size: Float
)

private data class GameState(
    var ballX: Float = 0f,
    var ballY: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var playerX: Float = 0f,
    var cpuX: Float = 0f,
    var cpuTargetX: Float = 0f,
    var cpuThinkTimer: Float = 0f,
    var cpuAimOffset: Float = 0f,
    var cpuVelocity: Float = 0f,
    var playerScore: Int = 0,
    var cpuScore: Int = 0,
    var started: Boolean = false,
    var pause: Float = 0f,
    var density: Float = 1f,
    val flameParticles: MutableList<FlameParticle> = mutableListOf()
)

@Composable
private fun PongGame() {
    val game = remember { GameState() }
    var canvasWidth by remember { mutableFloatStateOf(0f) }
    var canvasHeight by remember { mutableFloatStateOf(0f) }
    var redraw by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current.density

    LaunchedEffect(canvasWidth, canvasHeight, density) {
        if (canvasWidth <= 0f || canvasHeight <= 0f) return@LaunchedEffect
        val w = canvasWidth
        val h = canvasHeight
        val paddleW = w * 0.23f
        val paddleH = 10f * density
        val ballR = 6f * density
        val topY = 56f * density + paddleH
        val bottomY = h - 56f * density - paddleH
        game.density = density
        if (!game.started) {
            game.playerX = w / 2f
            game.cpuX = w / 2f
            game.cpuTargetX = w / 2f
            game.ballX = w / 2f
            game.ballY = h / 2f
            game.vx = 0f
            game.vy = 760f * density
            game.started = true
        }
        var last = 0L
        while (isActive) {
            withFrameNanos { now ->
                if (last == 0L) last = now
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.033f)
                last = now
                if (game.pause > 0f) {
                    game.pause -= dt
                } else {
                    val speed = sqrt(game.vx * game.vx + game.vy * game.vy)

                    // The CPU reacts with a delay and keeps one imperfect aim offset
                    // for the whole incoming shot. Its movement is acceleration-limited.
                    game.cpuThinkTimer -= dt
                    if (game.cpuThinkTimer <= 0f) {
                        game.cpuThinkTimer = 0.095f
                        if (game.vy < 0f) {
                            val predicted = predictIntercept(game, w, topY, bottomY, ballR, paddleW)
                            game.cpuTargetX = predicted + game.cpuAimOffset
                        } else {
                            game.cpuTargetX = w / 2f
                        }
                    }
                    val cpuDiff = game.cpuTargetX - game.cpuX
                    val cpuDesiredVelocity = (cpuDiff * 2.15f).coerceIn(
                        -350f * density, 350f * density
                    )
                    val cpuAcceleration = 1500f * density * dt
                    game.cpuVelocity += (cpuDesiredVelocity - game.cpuVelocity)
                        .coerceIn(-cpuAcceleration, cpuAcceleration)
                    if (abs(cpuDiff) < 2f * density && abs(game.cpuVelocity) < 8f * density) {
                        game.cpuVelocity = 0f
                    }
                    game.cpuX += game.cpuVelocity * dt
                    game.cpuX = game.cpuX.coerceIn(paddleW / 2f, w - paddleW / 2f)

                    game.ballX += game.vx * dt
                    game.ballY += game.vy * dt

                    if (game.ballX < ballR) {
                        game.ballX = ballR
                        game.vx = abs(game.vx)
                    } else if (game.ballX > w - ballR) {
                        game.ballX = w - ballR
                        game.vx = -abs(game.vx)
                    }

                    if (game.vy < 0 && game.ballY - ballR <= topY &&
                        game.ballY + ballR >= topY - paddleH &&
                        abs(game.ballX - game.cpuX) <= paddleW / 2f + ballR) {
                        game.ballY = topY + ballR
                        game.vy = abs(game.vy)
                        val offset = ((game.ballX - game.cpuX) / (paddleW / 2f)).coerceIn(-1f, 1f)
                        game.vx = offset * speed * 0.78f
                        game.vy = max(abs(game.vy), 700f * density)
                    }

                    if (game.vy > 0 && game.ballY + ballR >= bottomY &&
                        game.ballY - ballR <= bottomY + paddleH &&
                        abs(game.ballX - game.playerX) <= paddleW / 2f + ballR) {
                        game.ballY = bottomY - ballR
                        game.vy = -abs(game.vy)
                        val offset = ((game.ballX - game.playerX) / (paddleW / 2f)).coerceIn(-1f, 1f)
                        game.vx = offset * speed * 0.78f
                        game.cpuAimOffset = (Random.nextFloat() - 0.5f) * w * 0.13f
                        game.cpuThinkTimer = 0.08f
                    }

                    if (game.ballY < -ballR) {
                        game.playerScore++
                        resetBall(game, w, h, towardPlayer = false)
                    } else if (game.ballY > h + ballR) {
                        game.cpuScore++
                        resetBall(game, w, h, towardPlayer = true)
                    }
                }
                updateFlame(game, dt, ballR, game.pause <= 0f)
                redraw++
            }
        }
    }

    Box(
        Modifier.fillMaxSize().background(FieldColor)
            .onSizeChanged { size ->
                canvasWidth = size.width.toFloat()
                canvasHeight = size.height.toFloat()
            }
            .pointerInput(canvasWidth) {
                detectDragGestures { change, drag ->
                    change.consume()
                    if (canvasWidth > 0f) {
                        game.playerX = (game.playerX + drag.x).coerceIn(canvasWidth * 0.115f, canvasWidth * 0.885f)
                    }
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val frame = redraw
            val w = size.width
            val h = size.height
            val paddleW = w * 0.23f
            val paddleH = 10.dp.toPx()
            val inset = 56.dp.toPx()
            val ballR = 6.dp.toPx()
            val topY = inset + paddleH
            val bottomY = h - inset - paddleH


            // Furnace-lit atmosphere and a framed industrial court.
            drawRect(brush = Brush.verticalGradient(listOf(
                Color(0xFF29211E), Color(0xFF17191C), Color(0xFF14181B), Color(0xFF241E1B)
            )))
            drawRect(brush = Brush.radialGradient(
                colors = listOf(Color(0xFFB6532B).copy(alpha = 0.16f), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.12f), radius = w * 0.85f
            ))
            drawRect(brush = Brush.radialGradient(
                colors = listOf(Color(0xFFB6532B).copy(alpha = 0.12f), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.9f), radius = w * 0.85f
            ))
            val frameLeft = w * 0.075f
            val frameRight = w * 0.925f
            drawRoundRect(Color(0xFF080A0C).copy(alpha = 0.22f),
                Offset(frameLeft, 10.dp.toPx()),
                androidx.compose.ui.geometry.Size(frameRight - frameLeft, h - 20.dp.toPx()),
                androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()))
            drawRoundRect(Color(0xFF9B705A).copy(alpha = 0.62f),
                Offset(frameLeft, 10.dp.toPx()),
                androidx.compose.ui.geometry.Size(frameRight - frameLeft, h - 20.dp.toPx()),
                androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            drawRoundRect(Color(0xFFB56B48).copy(alpha = 0.14f),
                Offset(frameLeft + 4.dp.toPx(), 14.dp.toPx()),
                androidx.compose.ui.geometry.Size(frameRight - frameLeft - 8.dp.toPx(), h - 28.dp.toPx()),
                androidx.compose.ui.geometry.CornerRadius(11.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(0.7.dp.toPx()))
            var guideY = 28.dp.toPx()
            while (guideY < h - 28.dp.toPx()) {
                drawLine(Color(0xFFC18A6B).copy(alpha = 0.28f),
                    Offset(w * 0.105f, guideY), Offset(w * 0.105f, guideY + 9.dp.toPx()), 1.2.dp.toPx())
                drawLine(Color(0xFFC18A6B).copy(alpha = 0.28f),
                    Offset(w * 0.895f, guideY), Offset(w * 0.895f, guideY + 9.dp.toPx()), 1.2.dp.toPx())
                guideY += 24.dp.toPx()
            }
            drawCircle(Color(0xFFB17A5D).copy(alpha = 0.16f), 38.dp.toPx(),
                Offset(w / 2f, h / 2f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            drawCircle(Color(0xFFB17A5D).copy(alpha = 0.10f), 29.dp.toPx(),
                Offset(w / 2f, h / 2f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))

            val ember = Color(0xFFFF7138)
            val steel = Color(0xFFB7A99A)
            val iron = Color(0xFFE9E0D2)
            val rail = Color(0xFF9A715C)
            // Fine ash flecks, fixed in place so the texture does not shimmer.
            for (i in 0 until 105) {
                val x = ((i * 73 + 19) % 997) / 997f * w
                val y = ((i * 151 + 47) % 991) / 991f * h
                val r = if (i % 9 == 0) 1.35f.dp.toPx() else 0.65f.dp.toPx()
                drawCircle(Color(0xFFB0A69A).copy(alpha = if (i % 5 == 0) 0.13f else 0.055f), r, Offset(x, y))
            }
            drawLine(rail.copy(alpha = 0.8f), Offset(1.dp.toPx(), 0f), Offset(1.dp.toPx(), h), 1.dp.toPx())
            drawLine(rail.copy(alpha = 0.8f), Offset(w - 1.dp.toPx(), 0f), Offset(w - 1.dp.toPx(), h), 1.dp.toPx())
            // A faint industrial court marking, almost lost in the soot.
            val centerY = h / 2f
            var dashY = 0f
            while (dashY < h) {
                drawLine(Color(0xFF746A60).copy(alpha = 0.24f), Offset(w * 0.12f, dashY), Offset(w * 0.12f, dashY + 5.dp.toPx()), 1.dp.toPx())
                drawLine(Color(0xFF746A60).copy(alpha = 0.24f), Offset(w * 0.88f, dashY), Offset(w * 0.88f, dashY + 5.dp.toPx()), 1.dp.toPx())
                dashY += 13.dp.toPx()
            }
            var centerX = w * 0.08f
            while (centerX < w * 0.92f) {
                drawLine(Color(0xFF8A796C).copy(alpha = 0.24f), Offset(centerX, centerY), Offset(centerX + 5.dp.toPx(), centerY), 1.dp.toPx())
                centerX += 13.dp.toPx()
            }
            val paddleSize = androidx.compose.ui.geometry.Size(paddleW, paddleH)
            val paddleRadius = androidx.compose.ui.geometry.CornerRadius(paddleH / 2)
            val cpuY = inset
            val playerY = h - inset - paddleH
            // Heavy, scorched-metal paddles with a narrow dull-orange heat seam.
            drawRoundRect(ember.copy(alpha = 0.13f), Offset(game.cpuX - paddleW / 2f, cpuY - 2.dp.toPx()), androidx.compose.ui.geometry.Size(paddleW, paddleH + 4.dp.toPx()), paddleRadius)
            drawRoundRect(iron, Offset(game.cpuX - paddleW / 2f, cpuY), paddleSize, paddleRadius)
            drawRoundRect(steel.copy(alpha = 0.72f), Offset(game.cpuX - paddleW / 2f, cpuY), paddleSize, paddleRadius, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            drawLine(ember, Offset(game.cpuX - paddleW * 0.39f, cpuY + paddleH / 2f), Offset(game.cpuX + paddleW * 0.39f, cpuY + paddleH / 2f), 1.3.dp.toPx())
            drawRoundRect(ember.copy(alpha = 0.13f), Offset(game.playerX - paddleW / 2f, playerY - 2.dp.toPx()), androidx.compose.ui.geometry.Size(paddleW, paddleH + 4.dp.toPx()), paddleRadius)
            drawRoundRect(iron, Offset(game.playerX - paddleW / 2f, playerY), paddleSize, paddleRadius)
            drawRoundRect(steel.copy(alpha = 0.72f), Offset(game.playerX - paddleW / 2f, playerY), paddleSize, paddleRadius, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            drawLine(ember, Offset(game.playerX - paddleW * 0.39f, playerY + paddleH / 2f), Offset(game.playerX + paddleW * 0.39f, playerY + paddleH / 2f), 1.3.dp.toPx())
            // Procedural fire trail: layered translucent particles, not a bitmap.
            for (particle in game.flameParticles) {
                val progress = (particle.age / particle.lifetime).coerceIn(0f, 1f)
                val fade = (1f - progress) * (1f - progress)
                val radius = particle.size * (1f - progress * 0.78f)
                val center = Offset(particle.x, particle.y)
                val flameColor = when {
                    progress < 0.22f -> Color(0xFFFFF4B0)
                    progress < 0.55f -> Color(0xFFFFA000)
                    else -> Color(0xFFE53900)
                }
                drawCircle(Color(0xFFFF3D00).copy(alpha = fade * 0.22f), radius * 2.0f, center)
                drawCircle(flameColor.copy(alpha = fade * 0.9f), radius, center)
                if (progress < 0.35f) {
                    drawCircle(Color(0xFFFFF8D8).copy(alpha = fade * 0.72f), radius * 0.38f, center)
                }
            }

            // The fireball is the brightest point in the Ashes arena.
            drawCircle(Color(0xFFFF3D00).copy(alpha = 0.38f), ballR * 2.8f, Offset(game.ballX, game.ballY))
            drawCircle(Color(0xFFFF8F00).copy(alpha = 0.75f), ballR * 1.65f, Offset(game.ballX, game.ballY))
            drawCircle(Color(0xFFFFF2B0), ballR * 0.92f, Offset(game.ballX, game.ballY))
            drawCircle(Color(0xFFFFFFFF), ballR * 0.48f, Offset(game.ballX, game.ballY))

            drawIntoCanvas { canvas ->
                val paint = android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(220, 239, 228, 211)
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = 40.dp.toPx()
                    typeface = android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL)
                    isAntiAlias = true
                }
                canvas.nativeCanvas.drawText(
                    "${game.playerScore} : ${game.cpuScore}",
                    w / 2f, h / 2f + paint.textSize / 3f, paint
                )
            }
        }
    }
}

private fun resetBall(game: GameState, w: Float, h: Float, towardPlayer: Boolean) {
    game.ballX = w / 2f
    game.ballY = h / 2f
    game.vx = 0f
    game.vy = if (towardPlayer) 760f * game.density else -760f * game.density
    game.cpuTargetX = game.cpuX
    game.cpuVelocity = 0f
    game.cpuAimOffset = (Random.nextFloat() - 0.5f) * w * 0.13f
    game.cpuThinkTimer = 0.08f
    game.pause = 0.65f
}

private fun predictIntercept(
    game: GameState, width: Float, topY: Float, bottomY: Float,
    ballRadius: Float, paddleWidth: Float
): Float {
    if (game.vy >= 0f) return game.ballX
    val distance = game.ballY - topY
    val time = max(0f, distance / -game.vy)
    val raw = game.ballX + game.vx * time
    val span = max(1f, width - 2f * ballRadius)
    val folded = ((raw - ballRadius) % (2f * span) + 2f * span) % (2f * span)
    val reflected = if (folded <= span) folded else 2f * span - folded
    return (ballRadius + reflected).coerceIn(paddleWidth / 2f, width - paddleWidth / 2f)
}


private fun updateFlame(game: GameState, dt: Float, ballRadius: Float, emit: Boolean) {
    val speed = sqrt(game.vx * game.vx + game.vy * game.vy)
    if (emit && speed > 1f) {
        val nx = game.vx / speed
        val ny = game.vy / speed
        repeat(3) {
            val backwardSpeed = (35f + Random.nextFloat() * 85f) * game.density
            val sidewaysSpeed = (Random.nextFloat() - 0.5f) * 110f * game.density
            val spread = (Random.nextFloat() - 0.5f) * 0.7f
            val backX = -nx * backwardSpeed - ny * sidewaysSpeed
            val backY = -ny * backwardSpeed + nx * sidewaysSpeed
            game.flameParticles.add(
                FlameParticle(
                    x = game.ballX - nx * ballRadius * 0.65f + spread * ballRadius,
                    y = game.ballY - ny * ballRadius * 0.65f + spread * ballRadius,
                    vx = backX,
                    vy = backY - 12f * game.density,
                    age = 0f,
                    lifetime = 0.24f + Random.nextFloat() * 0.24f,
                    size = (3f + Random.nextFloat() * 5f) * game.density
                )
            )
        }
    }

    val iterator = game.flameParticles.iterator()
    while (iterator.hasNext()) {
        val p = iterator.next()
        p.age += dt
        if (p.age >= p.lifetime) {
            iterator.remove()
        } else {
            // Drag and small turbulence make the trail curl and break up naturally.
            p.vx *= (1f - 2.8f * dt).coerceAtLeast(0f)
            p.vy *= (1f - 2.8f * dt).coerceAtLeast(0f)
            p.vx += (Random.nextFloat() - 0.5f) * 34f * game.density * dt
            p.vy -= 24f * game.density * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
        }
    }
    while (game.flameParticles.size > 110) game.flameParticles.removeAt(0)
}
