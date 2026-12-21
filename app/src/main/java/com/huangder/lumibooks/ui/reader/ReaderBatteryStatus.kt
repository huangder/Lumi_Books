package com.huangder.lumibooks.ui.reader

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.PowerManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.theme.AppType

internal val LocalBatteryPaperColor = compositionLocalOf { Color.White }

@Composable
internal fun ReaderBatteryStatus(
    contentColor: Color,
    modifier: Modifier = Modifier,
    inside: Boolean = false,
    monochrome: Boolean = false
) {
    val battery = rememberReaderBattery()
    val descriptionRes = when (battery.status) {
        BatteryManager.BATTERY_STATUS_CHARGING -> R.string.reader_battery_charging
        BatteryManager.BATTERY_STATUS_FULL -> R.string.reader_battery_full
        else -> R.string.reader_battery_level
    }
    val batteryDescription = stringResource(descriptionRes, battery.percent)
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = batteryDescription
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        HorizontalBatteryIcon(
            batteryPercent = battery.percent,
            hasChargingIndicator = battery.status == BatteryManager.BATTERY_STATUS_CHARGING ||
                battery.status == BatteryManager.BATTERY_STATUS_FULL,
            color = contentColor,
            inside = inside,
            powerSave = battery.powerSave,
            monochrome = monochrome
        )
        if (inside) return@Row
        Spacer(Modifier.width(3.dp))
        Text(
            text = "${battery.percent}%",
            color = contentColor,
            fontSize = AppType.Caption,
            lineHeight = AppType.Caption,
            maxLines = 1
        )
    }
}

private data class ReaderBattery(
    val percent: Int,
    val powerSave: Boolean,
    val status: Int = BatteryManager.BATTERY_STATUS_UNKNOWN
)

@Composable
private fun rememberReaderBattery(): ReaderBattery {
    val context = LocalContext.current.applicationContext
    val batteryManager = remember(context) {
        context.getSystemService(BatteryManager::class.java)
    }
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var battery by remember(context) {
        val initialPercent = batteryManager
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?.takeIf { it in 0..100 }
            ?: 0
        mutableStateOf(ReaderBattery(initialPercent, power?.isPowerSaveMode == true))
    }

    DisposableEffect(context) {
        fun updateBattery(intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val percent = if (level >= 0 && scale > 0) {
                ((level * 100f) / scale).toInt().coerceIn(0, 100)
            } else {
                battery.percent
            }
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            battery = ReaderBattery(
                percent,
                power?.isPowerSaveMode == true,
                if (status == BatteryManager.BATTERY_STATUS_FULL && !plugged) {
                    BatteryManager.BATTERY_STATUS_DISCHARGING
                } else {
                    status
                }
            )
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_BATTERY_CHANGED -> updateBattery(intent)
                    PowerManager.ACTION_POWER_SAVE_MODE_CHANGED ->
                        battery = battery.copy(powerSave = power?.isPowerSaveMode == true)
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply {
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )?.let(::updateBattery)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
    return battery
}

internal fun batteryInk(paper: Color) =
    if (paper.luminance() < 0.42f) Color.White else Color.Black

internal fun batteryFill(percent: Int, charging: Boolean, powerSave: Boolean, color: Color) = when {
    charging -> Color(0xFF34C759)
    powerSave -> Color(0xFFFFCC00)
    percent <= 20 -> Color(0xFFFF453A)
    else -> color
}

@Composable
private fun HorizontalBatteryIcon(
    batteryPercent: Int,
    hasChargingIndicator: Boolean,
    powerSave: Boolean,
    inside: Boolean,
    color: Color,
    monochrome: Boolean
) {
    val paper = LocalBatteryPaperColor.current
    val ink = batteryInk(paper)
    val fill = if (monochrome) color else batteryFill(batteryPercent, hasChargingIndicator, powerSave, color)
    val digits = batteryPercent.toString()
    val cutout = inside && !hasChargingIndicator && !powerSave && batteryPercent > 20
    val paint = remember(ink, cutout) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            this.color = ink.toArgb()
            if (cutout) xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
    }
    // Reserve space for the bolt even when unplugged so the clock stays put.
    val width = when {
        !inside -> 23.dp
        batteryPercent == 100 -> 34.dp
        else -> 28.dp
    }
    // Clear only the icon layer so the actual page (including wallpaper) shows through.
    val digitBounds = remember { android.graphics.Rect() }
    val icon = Modifier.size(width, if (inside) 14.dp else 12.dp)
    Canvas(if (cutout) icon.graphicsLayer {
        compositingStrategy = CompositingStrategy.Offscreen
    } else icon) {
        val h = size.height
        val w = size.width - 2.5.dp.toPx()
        val radius = CornerRadius(h * 0.32f)
        val outline = color.copy(alpha = color.alpha * 0.62f)
        val fraction = batteryPercent / 100f
        drawRoundRect(outline, Offset(w + 0.8.dp.toPx(), h * 0.34f),
            Size(1.7.dp.toPx(), h * 0.32f), CornerRadius(1.dp.toPx()))
        if (inside) {
            val trackAlpha = if (ink == Color.Black) 0.13f else 0.22f
            drawRoundRect(ink.copy(alpha = trackAlpha), size = Size(w, h), cornerRadius = radius)
            clipRect(right = w * fraction) {
                // Keep charging green consistent across both battery styles.
                val tint = when {
                    hasChargingIndicator -> fill
                    cutout ->
                        fill.copy(alpha = if (ink == Color.Black) 0.23f else 0.36f)
                    ink == Color.White -> lerp(fill, Color.Black, 0.42f)
                    else -> fill
                }
                drawRoundRect(tint, size = Size(w, h), cornerRadius = radius)
            }
            val boltSpace = if (hasChargingIndicator) 6.dp.toPx() else 0f
            val center = (w - boltSpace) / 2
            paint.textSize = h * 0.70f
            val available = w - boltSpace - 3.dp.toPx()
            paint.textSize *= (available / paint.measureText(digits)).coerceAtMost(1f)
            paint.getTextBounds(digits, 0, digits.length, digitBounds)
            val baseline = h / 2 - digitBounds.exactCenterY()
            drawContext.canvas.nativeCanvas.drawText(digits, center, baseline, paint)
            if (hasChargingIndicator) {
                val boltCenter = (w + paint.measureText(digits)) / 2 + 0.5.dp.toPx()
                drawBatteryBolt(boltCenter, h, ink)
            }
        } else {
            val stroke = 1.dp.toPx()
            drawRoundRect(outline, Offset(stroke / 2, stroke / 2), Size(w - stroke, h - stroke),
                radius, style = Stroke(stroke))
            val pad = 1.8.dp.toPx()
            if (fraction > 0f) {
                drawRoundRect(fill, Offset(pad, pad), Size((w - 2 * pad) * fraction, h - 2 * pad),
                    CornerRadius(h * 0.22f))
            }
            if (hasChargingIndicator) drawBatteryBolt(w / 2, h, ink, paper)
        }
    }
}

private fun DrawScope.drawBatteryBolt(cx: Float, height: Float, ink: Color, border: Color? = null) {
    val u = height / if (border == null) 17f else 11f
    val cy = height / 2
    val path = Path().apply {
        moveTo(cx + 1.6f * u, cy - 4.9f * u)
        lineTo(cx - 2.7f * u, cy + 0.6f * u)
        lineTo(cx + 0.1f * u, cy + 0.6f * u)
        lineTo(cx - 1.5f * u, cy + 4.9f * u)
        lineTo(cx + 2.7f * u, cy - 0.6f * u)
        lineTo(cx - 0.1f * u, cy - 0.6f * u)
        close()
    }
    if (border != null) drawPath(path, border, style = Stroke(2.1f * u, join = StrokeJoin.Round))
    drawPath(path, ink)
    drawPath(path, ink, style = Stroke(0.65f * u, join = StrokeJoin.Round))
}
