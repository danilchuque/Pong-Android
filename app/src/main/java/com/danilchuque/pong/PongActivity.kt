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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.android.InternalPlatformTextApi
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class PongActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        window.decorView.systemUiVisibility = 0
        setContent { PongGame() }
    }
}

private data class GameState(
    var ballX: Float = 0f,
    var ballY: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var playerX: Float = 0f,
    var cpuX: Float = 0f,
    var playerScore: Int = 0,
    var cpuScore: Int = 0,
    var started: Boolean = false,
    var pause: Float = 0f
)

@Composable
private fun PongGame() {
    val game = remember { GameState() }
    var canvasWidth by remember { mutableFloatStateOf(0f) }
    var canvasHeight by remember { mutableFloatStateOf(0f) }
    var redraw by remember { mutableIntStateOf(0) }

    LaunchedEffect(canvasWidth, canvasHeight) {
        if (canvasWidth <= 0f || canvasHeight <= 0f) return@LaunchedEffect
        val w = canvasWidth
        val h = canvasHeight
        val paddleW = w * 0.23f
        val paddleH = 10.dp.toPxSafe()
        val ballR = 6.dp.toPxSafe()
        val topY = 34.dp.toPxSafe() + paddleH
        val bottomY = h - 34.dp.toPxSafe() - paddleH
        if (!game.started) {
            game.playerX = w / 2f
            game.cpuX = w / 2f
            game.ballX = w / 2f
            game.ballY = h / 2f
            game.vx = 0f
            game.vy = 255.dp.toPxSafe()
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
                    val speed = kotlin.math.sqrt(game.vx * game.vx + game.vy * game.vy)
                    val targetX = predictIntercept(game, w, topY, bottomY, ballR, paddleW)
                    val cpuMax = 485.dp.toPxSafe() * dt
                    val cpuDiff = targetX - game.cpuX
                    game.cpuX += cpuDiff.coerceIn(-cpuMax, cpuMax)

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
                        game.vy = max(abs(game.vy), 250.dp.toPxSafe())
                    }

                    if (game.vy > 0 && game.ballY + ballR >= bottomY &&
                        game.ballY - ballR <= bottomY + paddleH &&
                        abs(game.ballX - game.playerX) <= paddleW / 2f + ballR) {
                        game.ballY = bottomY - ballR
                        game.vy = -abs(game.vy)
                        val offset = ((game.ballX - game.playerX) / (paddleW / 2f)).coerceIn(-1f, 1f)
                        game.vx = offset * speed * 0.78f
                    }

                    if (game.ballY < -ballR) {
                        game.playerScore++
                        resetBall(game, w, h, towardPlayer = false)
                    } else if (game.ballY > h + ballR) {
                        game.cpuScore++
                        resetBall(game, w, h, towardPlayer = true)
                    }
                }
                redraw++
            }
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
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
            canvasWidth = size.width
            canvasHeight = size.height
            val w = size.width
            val h = size.height
            val paddleW = w * 0.23f
            val paddleH = 10.dp.toPx()
            val inset = 34.dp.toPx()
            val ballR = 6.dp.toPx()
            val topY = inset + paddleH
            val bottomY = h - inset - paddleH

            drawLine(Color(0xFF555555), Offset(1.dp.toPx(), 0f), Offset(1.dp.toPx(), h), 2.dp.toPx())
            drawLine(Color(0xFF555555), Offset(w - 1.dp.toPx(), 0f), Offset(w - 1.dp.toPx(), h), 2.dp.toPx())
            drawLine(
                Color(0x55FFFFFF), Offset(w / 2f, h * 0.12f), Offset(w / 2f, h * 0.88f),
                1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 10.dp.toPx()))
            )
            drawRoundRect(Color.White, Offset(game.cpuX - paddleW / 2f, inset), androidx.compose.ui.geometry.Size(paddleW, paddleH), androidx.compose.ui.geometry.CornerRadius(paddleH / 2))
            drawRoundRect(Color.White, Offset(game.playerX - paddleW / 2f, h - inset - paddleH), androidx.compose.ui.geometry.Size(paddleW, paddleH), androidx.compose.ui.geometry.CornerRadius(paddleH / 2))
            drawCircle(Color.White, ballR, Offset(game.ballX, game.ballY))

            drawIntoCanvas { canvas ->
                val paint = android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(105, 255, 255, 255)
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = 42.dp.toPx()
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
    game.vy = if (towardPlayer) 255.dp.toPxSafe() else -255.dp.toPxSafe()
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

private fun androidx.compose.ui.unit.Dp.toPxSafe(): Float = value * 3f
