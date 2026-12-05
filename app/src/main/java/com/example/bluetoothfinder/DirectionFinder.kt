package com.example.bluetoothfinder

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.sin

data class DirectionEstimate(
    val bearingDeg: Float,   // kompassriktning (0 = norr) där signalen är starkast
    val level: String,       // "Låg", "Medel" eller "Hög"
    val amplitudeDb: Float   // hur mycket signalen varierar med riktningen (dB)
)

/** Eget justeringsvärde (grader) som läggs på gissningen, t.ex. för hur du håller telefonen. */
object DirectionCalibration {
    var offsetDeg by mutableFloatStateOf(0f)
}

/**
 * Samlar (kompassriktning, signalstyrka)-mätningar medan användaren vrider sig och anpassar
 * modellen  rssi ≈ a + R·cos(riktning − θ0)  med minsta kvadrat-metoden. θ0 är då riktningen
 * där signalen är starkast. Det använder alla mätningar och tål brus bättre än att leta
 * efter den enskilt starkaste sektorn. Det är fortfarande en grov gissning.
 */
class DirectionEstimator(
    private val bins: Int = 12,
    private val minBins: Int = 8,
    private val maxAgeMs: Long = 60_000
) {
    private class Sample(val azimuthDeg: Float, val rssi: Int, val time: Long)

    private val samples = ArrayDeque<Sample>()

    var estimate by mutableStateOf<DirectionEstimate?>(null)
        private set
    var coveredBins by mutableIntStateOf(0)
        private set
    var sampleCount by mutableIntStateOf(0)
        private set

    fun add(azimuthDeg: Float, rssi: Int, now: Long = System.currentTimeMillis()) {
        samples.addLast(Sample(azimuthDeg, rssi, now))
        while (samples.isNotEmpty() && now - samples.first().time > maxAgeMs) samples.removeFirst()
        recompute()
    }

    fun reset() {
        samples.clear()
        estimate = null
        coveredBins = 0
        sampleCount = 0
    }

    private fun recompute() {
        sampleCount = samples.size
        val count = IntArray(bins)
        for (s in samples) {
            count[(s.azimuthDeg / 360f * bins).toInt().coerceIn(0, bins - 1)]++
        }
        coveredBins = count.count { it > 0 }
        if (coveredBins < minBins || samples.size < 10) {
            estimate = null
            return
        }

        // Normalekvationer för rssi = a + c·cos(t) + s·sin(t)
        val a = Array(3) { DoubleArray(3) }
        val b = DoubleArray(3)
        for (smp in samples) {
            val t = Math.toRadians(smp.azimuthDeg.toDouble())
            val phi = doubleArrayOf(1.0, cos(t), sin(t))
            for (i in 0..2) {
                b[i] += phi[i] * smp.rssi
                for (j in 0..2) a[i][j] += phi[i] * phi[j]
            }
        }
        val x = solve3(a, b)
        if (x == null) {
            estimate = null
            return
        }
        val amplitude = hypot(x[1], x[2])
        val bearing = ((Math.toDegrees(atan2(x[2], x[1])) + 360.0) % 360.0).toFloat()

        var sse = 0.0
        for (smp in samples) {
            val t = Math.toRadians(smp.azimuthDeg.toDouble())
            val predicted = x[0] + x[1] * cos(t) + x[2] * sin(t)
            sse += (smp.rssi - predicted).pow(2)
        }
        val sigma = sqrt(sse / (samples.size - 3).coerceAtLeast(1))
        val snr = if (sigma > 0.1) amplitude / sigma else 10.0

        val level = when {
            amplitude >= 4.0 && snr >= 1.2 -> "Hög"
            amplitude >= 2.5 && snr >= 0.7 -> "Medel"
            else -> "Låg"
        }
        estimate = DirectionEstimate(bearing, level, amplitude.toFloat())
    }

    private fun solve3(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val m = Array(3) { i -> doubleArrayOf(a[i][0], a[i][1], a[i][2], b[i]) }
        for (col in 0..2) {
            var pivot = col
            for (r in col + 1..2) if (abs(m[r][col]) > abs(m[pivot][col])) pivot = r
            if (abs(m[pivot][col]) < 1e-9) return null
            val tmp = m[col]; m[col] = m[pivot]; m[pivot] = tmp
            for (r in 0..2) {
                if (r == col) continue
                val f = m[r][col] / m[col][col]
                for (c in col..3) m[r][c] -= f * m[col][c]
            }
        }
        return DoubleArray(3) { m[it][3] / m[it][it] }
    }
}

data class MoveEvidence(
    val bearingDeg: Float,   // åt vilket håll enheten verkar ligga (kompassriktning)
    val strength: Float,     // hur kraftigt underlaget är (dB/m, summerat och avtagande)
    val consistency: Float   // 0..1, hur samstämmiga mätningarna är
)

/**
 * "Gå-läge": jämför signalstyrkan före och efter några steg i en viss riktning.
 * Ökar signalen när du går åt ett håll ligger enheten sannolikt åt det hållet; minskar den
 * ligger enheten troligen åt motsatt håll. Bidragen läggs ihop som vektorer och avtar med tiden,
 * så en pil som gissat fel vänder sig om när du går åt andra hållet.
 */
class MovementTracker(
    private val stepLengthM: Double = 0.7,
    private val tauMs: Double = 25_000.0
) {
    private var stepCount = 0
    private val headings = ArrayList<Float>()
    private var anchorRssi: Float? = null
    private var anchorSteps = 0
    private var anchorTime = 0L
    private var vx = 0.0
    private var vy = 0.0
    private var absSum = 0.0
    private var lastDecay = 0L
    private var lastStepTime = 0L

    var steps by mutableIntStateOf(0)
        private set
    var evidence by mutableStateOf<MoveEvidence?>(null)
        private set

    fun isWalking(now: Long) = now - lastStepTime < 2_500

    fun onStep(headingDeg: Float, now: Long) {
        stepCount++
        steps = stepCount
        lastStepTime = now
        headings.add(headingDeg)
    }

    fun onRssi(rssi: Float, now: Long) {
        decay(now)
        val anchor = anchorRssi
        if (anchor == null) {
            setAnchor(rssi, now)
            return
        }
        val dSteps = stepCount - anchorSteps
        if (dSteps >= 3) {
            var sc = 0.0
            var ss = 0.0
            for (h in headings) {
                val r = Math.toRadians(h.toDouble())
                sc += cos(r)
                ss += sin(r)
            }
            // Bara om du gick ungefär rakt (annars blandas riktningarna)
            if (hypot(sc, ss) / headings.size >= 0.8) {
                val heading = atan2(ss, sc)
                val rate = ((rssi - anchor) / (dSteps * stepLengthM)).coerceIn(-6.0, 6.0) // dB/m, + = närmare
                vx += rate * cos(heading)
                vy += rate * sin(heading)
                absSum += abs(rate)
            }
            setAnchor(rssi, now)
        } else if (dSteps == 0 && now - anchorTime > 15_000) {
            setAnchor(rssi, now) // du stod still, börja om från aktuellt värde
        }
        publish()
    }

    fun reset() {
        stepCount = 0
        steps = 0
        headings.clear()
        anchorRssi = null
        vx = 0.0
        vy = 0.0
        absSum = 0.0
        evidence = null
    }

    private fun setAnchor(rssi: Float, now: Long) {
        anchorRssi = rssi
        anchorSteps = stepCount
        anchorTime = now
        headings.clear()
    }

    private fun decay(now: Long) {
        if (lastDecay != 0L) {
            val f = exp(-(now - lastDecay) / tauMs)
            vx *= f
            vy *= f
            absSum *= f
        }
        lastDecay = now
    }

    private fun publish() {
        if (absSum < 0.5) {
            evidence = null
            return
        }
        val strength = hypot(vx, vy)
        val bearing = ((Math.toDegrees(atan2(vy, vx)) + 360.0) % 360.0).toFloat()
        evidence = MoveEvidence(bearing, strength.toFloat(), (strength / absSum).toFloat())
    }
}

@Composable
private fun StepEffect(enabled: Boolean, onStep: () -> Unit) {
    val context = LocalContext.current
    val current by rememberUpdatedState(onStep)
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                current()
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose { sm.unregisterListener(listener) }
    }
}

/** Telefonens kompassriktning i grader (0 = norr), null om kompassen saknas. */
@Composable
fun rememberAzimuth(): State<Float?> {
    val context = LocalContext.current
    val azimuth = remember { mutableStateOf<Float?>(null) }
    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val listener = object : SensorEventListener {
            private val rotation = FloatArray(9)
            private val orientation = FloatArray(3)
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                SensorManager.getOrientation(rotation, orientation)
                azimuth.value = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }
    return azimuth
}


private fun normalize180(deg: Float): Float = ((deg % 360f + 540f) % 360f) - 180f

/** Riktningspanel: pil som bygger på ett varv (rotation) och/eller på gång (steg + signaländring). */
@Composable
fun DirectionPanel(device: BleDevice) {
    val context = LocalContext.current
    val azimuthState = rememberAzimuth()
    val estimator = remember(device.address) { DirectionEstimator() }
    val tracker = remember(device.address) { MovementTracker() }

    // Gå-läge använder stegsensorn, som kräver behörigheten "Fysisk aktivitet"
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
    }
    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
    }
    val hasStepSensor = remember {
        (context.getSystemService(Context.SENSOR_SERVICE) as SensorManager)
            .getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) != null
    }
    var walkMode by remember { mutableStateOf(true) }
    val walkOn = walkMode && granted && hasStepSensor

    StepEffect(walkOn) {
        azimuthState.value?.let { tracker.onStep(it, System.currentTimeMillis()) }
    }

    // Varje ny mätning används av båda metoderna. Medan du går är rotationsmätningarna
    // missvisande (du byter plats), så de samlas bara in när du står still.
    LaunchedEffect(device.lastSeen) {
        val now = device.lastSeen
        if (!tracker.isWalking(now)) {
            azimuthState.value?.let { estimator.add(it, device.rawRssi) }
        }
        if (walkOn) tracker.onRssi(device.rssi, now)
    }

    val azimuth = azimuthState.value
    val estimate = estimator.estimate
    val evidence = tracker.evidence
    val offset = DirectionCalibration.offsetDeg

    // Slå ihop de två underlagen som vektorer. Rotationsgissningen är en svag "förkunskap",
    // och gångmätningarna väger tyngre ju mer du går.
    var cx = 0.0
    var cy = 0.0
    if (estimate != null) {
        val w = when (estimate.level) { "Hög" -> 2.0; "Medel" -> 1.0; else -> 0.5 }
        val r = Math.toRadians((estimate.bearingDeg + offset).toDouble())
        cx += w * cos(r)
        cy += w * sin(r)
    }
    if (evidence != null) {
        val r = Math.toRadians(evidence.bearingDeg.toDouble())
        cx += evidence.strength * cos(r)
        cy += evidence.strength * sin(r)
    }
    val combined = if (hypot(cx, cy) >= 0.5) {
        ((Math.toDegrees(atan2(cy, cx)) + 360.0) % 360.0).toFloat()
    } else null
    val relative = if (combined != null && azimuth != null) normalize180(combined - azimuth) else null

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        CompassArrow(relative)
        Spacer(Modifier.height(8.dp))
        Text(
            when {
                azimuth == null -> "Telefonen saknar kompass, så riktning går inte att visa."
                relative == null ->
                    "Håll telefonen plant framför dig och vrid dig långsamt ett helt varv " +
                            "(täckning ${estimator.coveredBins}/12, ${estimator.sampleCount} mätningar)" +
                            if (walkOn) ", eller gå en bit så lär sig appen riktningen." else "."
                else -> buildString {
                    append("Pilen pekar dit enheten verkar ligga.")
                    if (estimate != null) {
                        append("\nVarv: pålitlighet ${estimate.level}, variation ${estimate.amplitudeDb.toInt()} dB")
                    }
                    if (evidence != null) {
                        append("\nGång: ${tracker.steps} steg, samstämmighet ${(evidence.consistency * 100).toInt()} %")
                    }
                }
            },
            color = Aero.TextMuted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
        Text(
            when {
                !hasStepSensor -> "Gå-läge saknas: telefonen har ingen stegsensor."
                !granted -> "Gå-läge av: ge appen behörighet till fysisk aktivitet för att kunna räkna steg."
                walkMode -> "Gå-läge: håll telefonen pekande framåt när du går. Går du åt fel håll vänder pilen."
                else -> "Gå-läge av."
            },
            color = Aero.TextMuted,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        if (hasStepSensor && granted) {
            AeroButton(
                if (walkMode) "Gå-läge: på" else "Gå-läge: av",
                onClick = { walkMode = !walkMode },
                primary = walkMode
            )
            Spacer(Modifier.height(6.dp))
        }
        if (estimate != null && azimuth != null) {
            AeroButton(
                "Justera: jag pekar mot enheten nu",
                onClick = {
                    DirectionCalibration.offsetDeg = normalize180(azimuth - estimate.bearingDeg)
                },
                primary = false
            )
            Spacer(Modifier.height(6.dp))
        }
        if (offset != 0f) {
            Text("Justering: ${offset.toInt()}°", color = Aero.TextMuted, fontSize = 12.sp)
            AeroButton("Nollställ justering", onClick = { DirectionCalibration.offsetDeg = 0f }, primary = false)
            Spacer(Modifier.height(6.dp))
        }
        AeroButton(
            "Börja om",
            onClick = { estimator.reset(); tracker.reset() },
            primary = false
        )
    }
}

@Composable
private fun CompassArrow(relativeDeg: Float?) {
    val aligned = relativeDeg != null && abs(relativeDeg) < 15f
    val top = if (aligned) Color(0xFF8CE99A) else Color(0xFF9CC9FF)
    val base = if (aligned) Color(0xFF2FB344) else Color(0xFF3B82F6)

    Canvas(Modifier.size(190.dp)) {
        val c = center
        val r = size.minDimension / 2f

        // Glasskiva med ljus kant
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFF7FCFF), Color(0xFFBFE3F2)), center = c, radius = r),
            radius = r
        )
        drawCircle(Color(0xFF4B6575), radius = r, style = Stroke(2.dp.toPx()))
        for (i in 0 until 12) {
            val a = Math.toRadians(i * 30.0)
            val inner = r * (if (i % 3 == 0) 0.84f else 0.90f)
            drawLine(
                Color(0xFF4B6575),
                Offset(c.x + (inner * sin(a)).toFloat(), c.y - (inner * cos(a)).toFloat()),
                Offset(c.x + (r * 0.96f * sin(a)).toFloat(), c.y - (r * 0.96f * cos(a)).toFloat()),
                strokeWidth = 1.5.dp.toPx()
            )
        }

        if (relativeDeg != null) {
            rotate(relativeDeg, pivot = c) {
                val len = r * 0.72f
                val arrow = Path().apply {
                    moveTo(c.x, c.y - len)
                    lineTo(c.x + r * 0.24f, c.y - len * 0.25f)
                    lineTo(c.x + r * 0.08f, c.y - len * 0.25f)
                    lineTo(c.x + r * 0.08f, c.y + len * 0.55f)
                    lineTo(c.x - r * 0.08f, c.y + len * 0.55f)
                    lineTo(c.x - r * 0.08f, c.y - len * 0.25f)
                    lineTo(c.x - r * 0.24f, c.y - len * 0.25f)
                    close()
                }
                drawPath(
                    arrow,
                    Brush.verticalGradient(listOf(top, base), startY = c.y - len, endY = c.y + len * 0.55f)
                )
                drawPath(arrow, Color(0xFF0B2A4A), style = Stroke(1.5.dp.toPx()))
            }
        }
    }
}