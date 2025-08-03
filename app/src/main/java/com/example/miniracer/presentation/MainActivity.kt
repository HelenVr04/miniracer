package com.example.miniracer.presentation

import android.media.MediaPlayer
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.content.Context
import android.os.Build
import androidx.wear.compose.material.MaterialTheme
import com.example.miniracer.R
import kotlin.random.Random
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                GameScreen(
                    onCreateEnginePlayer = {
                        MediaPlayer.create(this, R.raw.engine_sound2).apply {
                            setVolume(0.1f, 0.1f)
                            isLooping = true
                        }
                    },
                    onCreateCrashPlayer = {
                        MediaPlayer.create(this, R.raw.crash_sound).apply {
                            setVolume(0.01f, 0.01f)
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun GameScreen(onCreateEnginePlayer: () -> MediaPlayer, onCreateCrashPlayer: () -> MediaPlayer) {
    var lanes by remember { mutableStateOf(listOf<Float>()) }
    var currentLane by remember { mutableStateOf(0) }
    var carY = 300f
    val carSize = 35f
    var obstacles by remember { mutableStateOf(listOf(Obstacle(lane = 0))) }
    var score by remember { mutableStateOf(0) }
    var gameOver by remember { mutableStateOf(false) }
    var highScore by rememberSaveable { mutableStateOf(0) }
    val isNewRecord = remember(gameOver, score) { gameOver && score > highScore }
    var paused by remember { mutableStateOf(false) }
    var lives by remember { mutableStateOf(3) }

    val engineSound = remember { onCreateEnginePlayer() }
    val crashSound = remember { onCreateCrashPlayer() }
    val context = LocalContext.current
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        manager.defaultVibrator
    } else {
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    var started by remember { mutableStateOf(false) }
    DisposableEffect(gameOver) {
        if (gameOver) {
            engineSound.pause()
            engineSound.seekTo(0)
            crashSound.start()
        }
        onDispose {}
    }

    if (isNewRecord) {
        highScore = score
    }

    val backgroundOffset = remember { Animatable(0f) }
    LaunchedEffect(score, gameOver, started, paused) {
        if (started && !gameOver) engineSound.start()
        if (paused) engineSound.pause()

        while (started && !gameOver && !paused) {
            delay(30)

            // Velocidad aumenta con score
            val speed = when {
                score < 50 -> 5f
                score < 100 -> 7f
                score < 150 -> 9f
                score < 200 -> 11f
                else -> 13f
            }

            obstacles = obstacles.map { it.copy(y = it.y + speed) }.filter { it.y < 400f }

            if (Random.nextFloat() < 0.02f) {
                // Verifica si hay algún obstáculo cerca arriba (y < 100) en cualquiera de los carriles
                val anyObstacleNearTop = obstacles.any { it.y < 100f }

                // Solo genera un nuevo obstáculo si NO hay ninguno cerca arriba
                if (!anyObstacleNearTop) {
                    // Elegir un carril random (0 o 1) para el nuevo obstáculo
                    val newLane = Random.nextInt(0, lanes.size)
                    obstacles = obstacles + Obstacle(lane = newLane)
                }
            }

            var collided = false
            obstacles.forEach {
                if (it.lane == currentLane && it.y > carY - carSize && it.y < carY + carSize) {
                    collided = true
                }
            }

            if (collided) {
                crashSound.start()

                vibrator.vibrate(
                    VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE)
                )
                lives--
                if (lives <= 0) {
                    gameOver = true
                } else {
                    obstacles = listOf(Obstacle(lane = 0))
                    delay(500)
                }
            }

            val passed = obstacles.count { it.y > carY + carSize }
            score += passed * 5
            obstacles = obstacles.filter { it.y <= carY + carSize }

            backgroundOffset.snapTo((backgroundOffset.value + speed) % 40f)
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (!gameOver && started && !paused) {
                        val segmentWidth = size.width / 2
                        currentLane = (offset.x / segmentWidth).toInt().coerceIn(0, 1)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (!started) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("MINI RACER", color = Color.White)
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = {
                    started = true
                    lives = 3
                }) {Text(text = stringResource(R.string.start_button))}
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val laneCount = 2
                val horizontalMargin = size.width * 0.3f // margen a cada lado para centrar carriles
                val usableWidth = size.width - (2 * horizontalMargin)
                val laneWidth = usableWidth / laneCount

                lanes = List(laneCount) { index ->
                    horizontalMargin + laneWidth * index + laneWidth / 2
                }

                // Fondo oscuro general
                drawRect(color = Color(0xFF2F2F2F), size = size)

                // Pasto a la izquierda (banqueta) — rellena margen izquierdo
                drawRect(
                    color = Color(0xFF4CAF50),
                    topLeft = Offset(0f, 0f),
                    size = Size(horizontalMargin, size.height)
                )

                // Pasto a la derecha (banqueta) — rellena margen derecho
                drawRect(
                    color = Color(0xFF4CAF50),
                    topLeft = Offset(horizontalMargin + usableWidth, 0f),
                    size = Size(horizontalMargin, size.height)
                )

                // Líneas blancas de los bordes (bordes de la carretera)
                drawLine(color = Color.White, start = Offset(horizontalMargin, 0f),
                    end = Offset(horizontalMargin, size.height), strokeWidth = 6f, cap = StrokeCap.Round)
                drawLine(color = Color.White, start = Offset(horizontalMargin + usableWidth, 0f),
                    end = Offset(horizontalMargin + usableWidth, size.height), strokeWidth = 6f, cap = StrokeCap.Round)

                // Línea amarilla central (división entre carriles)
                val dashHeight = 20f
                val gap = 20f
                for (i in -dashHeight.toInt() until size.height.toInt() step (dashHeight + gap).toInt()) {
                    val offsetY = i + backgroundOffset.value
                    val yellowLineX = size.width / 2
                    drawLine(
                        color = Color.Yellow,
                        start = Offset(x = yellowLineX, y = offsetY),
                        end = Offset(x = yellowLineX, y = offsetY + dashHeight),
                        strokeWidth = 6f,
                        cap = StrokeCap.Round
                    )
                }

                // Aquí dibuja los obstáculos y el auto como ya tenías, usando lanes para posicionarlos

                obstacles.forEach {
                    val bodyColor = obstacleColors[it.colorIndex % obstacleColors.size]
                    val carX = lanes[it.lane]
                    val carTop = it.y
                    val carWidth = carSize
                    val carHeight = carSize * 1.5f
                    drawRoundRect(
                        color = bodyColor,
                        topLeft = Offset(carX - carWidth / 2, carTop),
                        size = Size(carWidth, carHeight),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    drawRoundRect(
                        color = Color.Cyan,
                        topLeft = Offset(carX - carWidth / 4, carTop + 4f),
                        size = Size(carWidth / 2, 6f),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                    val wheelRadius = 4f
                    drawCircle(color = Color.Black, radius = wheelRadius, center = Offset(carX - carWidth / 3, carTop + carHeight - 4f))
                    drawCircle(color = Color.Black, radius = wheelRadius, center = Offset(carX + carWidth / 3, carTop + carHeight - 4f))
                }

                val carX = lanes[currentLane]
                val carTop = carY
                val carWidth = carSize
                val carHeight = carSize * 1.5f

                drawRoundRect(
                    color = carColor,
                    topLeft = Offset(carX - carWidth / 2, carTop),
                    size = Size(carWidth, carHeight),
                    cornerRadius = CornerRadius(8f, 8f)
                )

                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(carX - carWidth / 4, carTop + 4f),
                    size = Size(carWidth / 2, 6f),
                    cornerRadius = CornerRadius(3f, 3f)
                )

                val wheelRadius = 4f
                drawCircle(color = Color.Black, radius = wheelRadius, center = Offset(carX - carWidth / 3, carTop + carHeight - 4f))
                drawCircle(color = Color.Black, radius = wheelRadius, center = Offset(carX + carWidth / 3, carTop + carHeight - 4f))
            }

            if (!gameOver && started) {
                Button(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 8.dp, top = 66.dp)
                        .size(50.dp),
                    onClick = { paused = !paused },
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = Color.Transparent
                    ),
                    elevation = null
                ) {
                    Icon(
                        imageVector = Icons.Filled.Pause,
                        contentDescription = "Pause",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            if (!gameOver) {
                Row(
                    modifier = Modifier.align(Alignment.TopCenter)
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "${stringResource(R.string.score)}: $score",
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                }
            }

            if (!gameOver) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 8.dp, top = 66.dp)
                ) {
                    repeat(lives) {Text("\u2764\uFE0F", fontSize = 16.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
            }

            if (paused) {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color(0xAA000000)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = stringResource(R.string.paused), color = Color.White)
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { paused = false }) {
                            Text(text = stringResource(R.string.continuee))
                            engineSound.start()
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = {
                            currentLane = 0
                            carY = 300f
                            obstacles = listOf(Obstacle(lane = 0))
                            score = 0
                            gameOver = false
                            started = false
                            paused = false
                        }) {Text(text = stringResource(R.string.go_home))}
                    }
                }
            }
        }
        if (gameOver) {
            Column(modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = stringResource(R.string.game_over), color = Color.Red)
                Text(text = "${stringResource(R.string.score)}: $score", color = Color.White)
                Text(
                    text = "${stringResource(R.string.record)}: $highScore",
                    color = if (isNewRecord) Color.Yellow else Color.White
                )
                if (isNewRecord) {Text(text = stringResource(R.string.new_record), color = Color.Magenta)}
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = {
                    currentLane = 0
                    carY = 300f
                    obstacles = listOf(Obstacle(lane = 0))
                    score = 0
                    gameOver = false
                    lives = 3
                    paused = false
                }) {Text(text = stringResource(R.string.play_again)) }
            }
        }
    }
}

data class Obstacle(
    val lane: Int = Random.nextInt(0, 2), // Solo 0 o 1
    val y: Float = 0f,
    val colorIndex: Int = Random.nextInt(0, 6)
)

val carColor = Color(0xFFFF69B4)
val obstacleColors = listOf(
    Color.Red,
    Color(0xFF778343),
    Color.Blue,
    Color.Magenta,
    Color.Yellow,
    Color (0xFFA020F0)
)
