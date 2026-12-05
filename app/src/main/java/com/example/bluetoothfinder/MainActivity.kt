package com.example.bluetoothfinder

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    private lateinit var scanner: BleScanner

    // Prototypen siktar på Android 12+ (S25 kör Android 15)
    private val permissions = arrayOf(
        Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION // krävs av Android när man ber om FINE
    )

    // Skanningen behöver BLUETOOTH_SCAN och exakt plats (grov plats räcker inte)
    private fun hasScanPermissions() = listOf(
        Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.ACCESS_FINE_LOCATION
    ).all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            if (hasScanPermissions()) scanner.start()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scanner = BleScanner(this)
        setContent {
            MaterialTheme { FinderScreen(scanner) }
        }
    }

    override fun onStart() {
        super.onStart()
        if (hasScanPermissions()) scanner.start() else permissionLauncher.launch(permissions)
    }

    override fun onStop() {
        super.onStop()
        scanner.stop()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinderScreen(scanner: BleScanner) {
    val devices by scanner.devices.collectAsState()
    var selected by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf<Set<DeviceType>>(emptySet()) } // tom = visa alla
    var hidden by remember { mutableStateOf<Set<String>>(emptySet()) }     // dolda denna session

    BackHandler(enabled = selected != null) { selected = null }

    val shown = devices.values.filter { it.address !in hidden }
    val visible = shown
        .filter { filter.isEmpty() || it.type in filter }
        .sortedByDescending { it.rssi } // närmast först

    AeroBackground {
        AeroWindow(
            title = if (selected == null) "Bluetooth-enheter i närheten"
            else (devices[selected]?.let { it.name ?: it.displayName() } ?: "Enhet"),
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
            onClose = if (selected != null) ({ selected = null }) else null,
            toolbar = if (selected == null) ({
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(DeviceType.values().toList()) { type ->
                        val count = shown.count { it.type == type }
                        AeroChip(
                            label = "${type.label} ($count)",
                            selected = type in filter,
                            onClick = {
                                filter = if (type in filter) filter - type else filter + type
                            }
                        )
                    }
                    if (hidden.isNotEmpty()) {
                        item {
                            AeroChip(
                                label = "Visa dolda (${hidden.size})",
                                selected = false,
                                onClick = { hidden = emptySet() }
                            )
                        }
                    }
                }
            }) else null,
            status = if (selected == null) "${visible.size} enheter · skannar…" else null
        ) {
            if (selected != null) {
                TrackView(devices[selected])
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(visible, key = { it.address }) { d ->
                        SwipeableDeviceRow(
                            d,
                            onClick = { selected = d.address },
                            onDismiss = { hidden = hidden + d.address }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableDeviceRow(d: BleDevice, onClick: () -> Unit, onDismiss: () -> Unit) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) {
                onDismiss()
                true
            } else false
        }
    )
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFFD9593D))
                    .padding(horizontal = 20.dp),
                contentAlignment = if (state.dismissDirection == SwipeToDismissBoxValue.StartToEnd)
                    Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Text("Dölj", color = Color.White, fontSize = 15.sp)
            }
        }
    ) {
        DeviceRow(d, onClick)
    }
}

@Composable
private fun DeviceRow(d: BleDevice, onClick: () -> Unit) {
    Column(Modifier.background(Color(0xFFFCFDFE)).clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DeviceOrb(d.type, d.manufacturer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(d.name ?: d.displayName(), color = Aero.TextDark, fontSize = 15.sp)
                Text(
                    "${d.subtitle()} · ${d.rssi.toInt()} dBm",
                    color = Aero.TextMuted,
                    fontSize = 12.sp
                )
            }
            Text(
                DeviceClassifier.distanceLabel(d.rssi, d.type),
                color = Aero.Link,
                fontSize = 16.sp
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Aero.Divider))
    }
}

@Composable
fun TrackView(device: BleDevice?) {
    var vibrate by remember { mutableStateOf(true) }
    var showDirection by remember { mutableStateOf(false) }
    // -100 dBm = långt bort, -40 dBm = precis bredvid
    val heat = device?.let { ((it.rssi + 100f) / 60f).coerceIn(0f, 1f) }

    // Vibrerar tätare ju närmare du kommer; pausar om signalen försvinner
    ProximityVibration(if (vibrate) heat else null)

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (device == null || heat == null) {
                Text("Signalen försvann – gå tillbaka dit du hade den.", color = Aero.TextDark)
            } else {
                DeviceOrb(device.type, device.manufacturer, size = 64.dp)
                Spacer(Modifier.height(8.dp))
                Text(device.subtitle(), color = Aero.TextMuted, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                Text(
                    when {
                        heat > 0.8f -> "Mycket nära!"
                        heat > 0.5f -> "Närmre"
                        heat > 0.25f -> "I närheten"
                        else -> "Långt bort"
                    },
                    color = Aero.TextDark,
                    fontSize = 28.sp
                )
                Text(
                    DeviceClassifier.distanceLabel(device.rssi, device.type),
                    color = Aero.Link,
                    fontSize = 40.sp
                )
                Spacer(Modifier.height(16.dp))
                AeroProgress(heat, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("${device.rssi.toInt()} dBm", color = Aero.TextMuted, fontSize = 13.sp)
                Spacer(Modifier.height(20.dp))

                AeroButton(
                    text = if (showDirection) "Dölj riktningspil" else "Visa riktningspil",
                    primary = showDirection,
                    onClick = { showDirection = !showDirection }
                )
                if (showDirection) {
                    Spacer(Modifier.height(12.dp))
                    DirectionPanel(device)
                }
                Spacer(Modifier.height(12.dp))
                AeroButton(
                    text = if (vibrate) "Vibration: på" else "Vibration: av",
                    primary = vibrate,
                    onClick = { vibrate = !vibrate }
                )
                Spacer(Modifier.height(12.dp))
                AeroButton(
                    text = "Kalibrera: enheten är 1 m bort",
                    primary = false,
                    onClick = { DeviceClassifier.calibrate(device.type, device.rssi) }
                )
            }
        }
    }
}