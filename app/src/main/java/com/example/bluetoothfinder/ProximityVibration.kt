package com.example.bluetoothfinder

import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

/**
 * Vibrerar i pulser som blir tätare och starkare ju närmare enheten är.
 * heat: 0 (långt bort) till 1 (precis bredvid). null = ingen vibration (t.ex. signalen borta).
 */
@Composable
fun ProximityVibration(heat: Float?) {
    val context = LocalContext.current
    val vibrator = remember {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    }
    val currentHeat by rememberUpdatedState(heat)

    LaunchedEffect(Unit) {
        while (true) {
            val h = currentHeat
            if (h == null) {
                delay(300)
                continue
            }
            val amplitude = (60 + 195 * h).toInt().coerceIn(1, 255)
            vibrator.vibrate(VibrationEffect.createOneShot(45L, amplitude))
            // ~1,5 s mellan pulserna långt bort, ~0,15 s när man är mycket nära
            delay((1500 - 1350 * h).toLong())
        }
    }

    DisposableEffect(Unit) {
        onDispose { vibrator.cancel() }
    }
}