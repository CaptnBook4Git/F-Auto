package net.prototux.aare.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import net.prototux.aare.audio.CaptureMethods
import net.prototux.aare.host.CarRuntime
import net.prototux.aare.service.ProjectionService
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure-black OLED Soft-Lock / Always-On Display for the phone while driving.
 * Keeps Display 0 logically awake (`FLAG_KEEP_SCREEN_ON`) at minimum brightness (`0.01f`)
 * so standalone virtual-display apps (Audible, SmartTube+, YouTube Music) keep rendering
 * on the car screen without Samsung's lockscreen sleeping them.
 */
class OledSoftLockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = 0.01f }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent {
            OledSoftLockScreen(onUnlock = { finish() })
        }
    }
}

private data class DeviceStats(
    val batteryPct: Int = 0,
    val charging: Boolean = false,
    val wattsText: String = "",
    val tempC: Float = 0f,
    val ramUsedGb: Float = 0f,
    val ramTotalGb: Float = 0f,
    val cpuPct: Int? = null,
    val cpuMhz: Int? = null,
    val gpuPct: Int? = null,
    val thermalLabel: String = "",
    val shizukuOk: Boolean = false,
)

private val AOD_OFFSETS_DP = listOf(
    0 to 0,
    18 to -24,
    -18 to -16,
    22 to 18,
    -20 to 26,
    12 to -34,
    -14 to 10,
    0 to -12,
)

@Composable
private fun OledSoftLockScreen(onUnlock: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val projState by ProjectionService.state.collectAsState()

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var offsetIdx by remember { mutableIntStateOf(0) }
    var stats by remember { mutableStateOf(DeviceStats()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000 - nowMs % 1_000 + 20)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            offsetIdx = (offsetIdx + 1) % AOD_OFFSETS_DP.size
        }
    }

    LaunchedEffect(Unit) {
        var prevCpu: Pair<Long, Long>? = null
        while (true) {
            val (nextStats, nextCpu) = readDeviceStats(context, prevCpu)
            stats = nextStats
            prevCpu = nextCpu
            delay(2_000)
        }
    }

    val targetOffset = remember(offsetIdx, density) {
        val (dx, dy) = AOD_OFFSETS_DP[offsetIdx]
        with(density) { IntOffset(dx.dp.roundToPx(), dy.dp.roundToPx()) }
    }
    val animOffset by animateIntOffsetAsState(
        targetValue = targetOffset,
        animationSpec = tween(durationMillis = 1_200),
        label = "aodShift",
    )

    val ui = CarRuntime.active?.ui
    val navApp = ui?.navApp()
    val trip = ui?.trip
    val phoneGuidance = ui?.phoneGuidance
    val nowPlaying = ui?.nowPlaying
    val noticeIcons = remember(ui?.history?.size, ui?.notices?.size) {
        val list = (ui?.notices.orEmpty() + ui?.history.orEmpty())
            .mapNotNull { it.icon }
            .distinctBy { it.generationId }
            .take(6)
        list
    }

    val hourStr = remember(nowMs) { SimpleDateFormat("HH", Locale.getDefault()).format(Date(nowMs)) }
    val minStr = remember(nowMs) { SimpleDateFormat("mm", Locale.getDefault()).format(Date(nowMs)) }
    val dateStr = remember(nowMs) { SimpleDateFormat("EEE, d. MMM", Locale.GERMAN).format(Date(nowMs)) }

    var lastTapMs by remember { mutableLongStateOf(0L) }
    var tapCount by remember { mutableIntStateOf(0) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    val now = SystemClock.uptimeMillis()
                    tapCount = if (now - lastTapMs <= 700L) tapCount + 1 else 1
                    lastTapMs = now
                    if (tapCount >= 3) onUnlock()
                })
            }
            .padding(horizontal = 24.dp, vertical = 32.dp),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .offset { animOffset },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top: Status pills (Connection + Shizuku)
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusBadge(
                    label = if (projState.connected) projState.transport.ifBlank { "Verbunden" } else "Standby",
                    ok = projState.connected,
                )
                StatusBadge(
                    label = if (stats.shizukuOk) "Shizuku OK" else "Shizuku AUS",
                    ok = stats.shizukuOk,
                )
            }

            // Center: Wandering Stylish Clock + Date + Notification Icons
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) {
                            append(hourStr)
                        }
                        withStyle(SpanStyle(color = Color(0xFF5EA1FF), fontWeight = FontWeight.ExtraLight)) {
                            append(":")
                            append(minStr)
                        }
                    },
                    fontSize = 76.sp,
                    letterSpacing = (-2).sp,
                )
                Text(
                    dateStr,
                    color = Color.White.copy(alpha = 0.58f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )

                if (noticeIcons.isNotEmpty() || (ui?.unseen ?: 0) > 0) {
                    Spacer(Modifier.height(16.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (noticeIcons.isNotEmpty()) {
                            noticeIcons.forEach { bmp ->
                                Image(
                                    bmp.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape),
                                )
                            }
                        } else {
                            Icon(
                                Icons.Rounded.Notifications,
                                contentDescription = null,
                                tint = Color(0xFF5EA1FF),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // Middle-Bottom: Navigation + Now Playing
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (navApp != null || trip != null || phoneGuidance != null) {
                    val step = trip?.steps?.firstOrNull()
                    val stepEst = trip?.stepTravelEstimates?.firstOrNull()
                    val cueText = step?.cue?.toString()?.takeIf { it.isNotBlank() }
                        ?: phoneGuidance?.instruction?.takeIf { it.isNotBlank() }
                        ?: phoneGuidance?.primary?.takeIf { it.isNotBlank() }
                    val distText = stepEst?.remainingDistance?.toString()?.takeIf { it.isNotBlank() }
                        ?: phoneGuidance?.distance?.display?.takeIf { it.isNotBlank() }

                    AodInfoCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Navigation,
                                contentDescription = null,
                                tint = Color(0xFF5EA1FF),
                                modifier = Modifier.size(20.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    navApp?.label ?: "Navigation",
                                    color = Color.White.copy(alpha = 0.55f),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                )
                                Text(
                                    listOfNotNull(distText, cueText).joinToString("  •  ").ifBlank { "Aktiv" },
                                    color = Color.White.copy(alpha = 0.90f),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                if (nowPlaying != null) {
                    AodInfoCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = Color(0xFF6EE8CC),
                                modifier = Modifier.size(20.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    nowPlaying.title,
                                    color = Color.White.copy(alpha = 0.92f),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (nowPlaying.subtitle.isNotBlank()) {
                                    Text(
                                        nowPlaying.subtitle,
                                        color = Color.White.copy(alpha = 0.55f),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom: Tech Stats HUD + Unlock hint
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            tint = if (stats.charging) Color(0xFF53E16F) else Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            "${stats.batteryPct}%  ${stats.wattsText}  ${"%.1f".format(stats.tempC)}°C",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.size(14.dp),
                    )
                    val cpuStr = stats.cpuPct?.let { "CPU $it%" }
                        ?: stats.cpuMhz?.let { "CPU ${it}MHz" }
                        ?: "CPU --"
                    val gpuStr = stats.gpuPct?.let { " · GPU $it%" } ?: ""
                    val ramStr = "RAM ${"%.1f".format(stats.ramUsedGb)}/${"%.0f".format(stats.ramTotalGb)}GB"
                    val thermStr = if (stats.thermalLabel.isNotBlank()) " · ${stats.thermalLabel}" else ""
                    Text(
                        "$cpuStr$gpuStr · $ramStr$thermStr",
                        color = Color.White.copy(alpha = 0.58f),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    "3× tippen zum Entsperren",
                    color = Color.White.copy(alpha = 0.30f),
                    fontSize = 11.sp,
                )
            }
        }
    }
}

@Composable
private fun StatusBadge(label: String, ok: Boolean) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (ok) Color(0xFF53E16F) else Color(0xFFF59E0B)),
        )
        Text(label, color = Color.White.copy(alpha = 0.78f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun AodInfoCard(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        content()
    }
}

private fun readDeviceStats(context: Context, prevCpu: Pair<Long, Long>?): Pair<DeviceStats, Pair<Long, Long>?> {
    val bm = context.getSystemService(BatteryManager::class.java)
    val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
    val tempDeci = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
    val tempC = tempDeci / 10f

    val rawCurrent = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
    // On most Android devices CURRENT_NOW is in microamperes (µA); if |val| < 10_000 it's likely mA.
    val currentMa = if (abs(rawCurrent) > 10_000) rawCurrent / 1000f else rawCurrent.toFloat()
    val watts = (abs(currentMa) * (voltageMv / 1000f)) / 1000f
    val sign = if (charging) "+" else "-"
    val wattsText = if (voltageMv > 0 && rawCurrent != 0) "$sign${"%.1f".format(watts)}W" else ""

    val am = context.getSystemService(ActivityManager::class.java)
    val mi = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(mi)
    val totalGb = mi.totalMem / (1024f * 1024f * 1024f)
    val usedGb = (mi.totalMem - mi.availMem) / (1024f * 1024f * 1024f)

    val curCpu = readProcStat()
    val cpuPct = if (prevCpu != null && curCpu != null) {
        val totalDiff = curCpu.first - prevCpu.first
        val idleDiff = curCpu.second - prevCpu.second
        if (totalDiff > 0) (((totalDiff - idleDiff).toFloat() / totalDiff) * 100f).roundToInt().coerceIn(0, 100) else null
    } else null

    val cpuMhz = runCatching {
        File("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq").readText().trim().toLong() / 1000L
    }.getOrNull()?.toInt()

    val gpuPct = runCatching {
        val parts = File("/sys/class/kgsl/kgsl-3d0/gpubusy").readText().trim().split(Regex("\\s+"))
        if (parts.size >= 2) {
            val busy = parts[0].toLong()
            val total = parts[1].toLong()
            if (total > 0) ((busy * 100f) / total).roundToInt().coerceIn(0, 100) else null
        } else null
    }.getOrNull()

    val thermalLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val pm = context.getSystemService(PowerManager::class.java)
        when (pm?.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_MODERATE -> "Warm"
            PowerManager.THERMAL_STATUS_SEVERE,
            PowerManager.THERMAL_STATUS_CRITICAL,
            PowerManager.THERMAL_STATUS_EMERGENCY,
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "Heiss"
            else -> ""
        }
    } else ""

    return DeviceStats(
        batteryPct = pct,
        charging = charging,
        wattsText = wattsText,
        tempC = tempC,
        ramUsedGb = usedGb,
        ramTotalGb = totalGb,
        cpuPct = cpuPct,
        cpuMhz = cpuMhz,
        gpuPct = gpuPct,
        thermalLabel = thermalLabel,
        shizukuOk = CaptureMethods.shizukuAvailable(),
    ) to curCpu
}

private fun readProcStat(): Pair<Long, Long>? = runCatching {
    val line = File("/proc/stat").bufferedReader().use { it.readLine() } ?: return null
    val parts = line.trim().split(Regex("\\s+"))
    if (parts.size < 5 || parts[0] != "cpu") return null
    val nums = parts.drop(1).mapNotNull { it.toLongOrNull() }
    val total = nums.sum()
    val idle = nums.getOrElse(3) { 0L } + nums.getOrElse(4) { 0L }
    total to idle
}.getOrNull()
