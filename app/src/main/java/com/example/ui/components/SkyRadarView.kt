package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.SatelliteInfo
import com.example.util.AppStrings
import com.example.util.StringsZh
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun SkyRadarView(
    satellites: List<SatelliteInfo>,
    strings: AppStrings = StringsZh,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = strings.skyRadarTitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.sp
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.1f),
                contentAlignment = Alignment.Center
            ) {
                val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                val textColor = MaterialTheme.colorScheme.onSurfaceVariant

                Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val maxRadius = min(cx, cy) * 0.85f

                    // Concentric elevation circles (Horizon 0°, 30°, 60°)
                    val radii = listOf(maxRadius, maxRadius * 0.66f, maxRadius * 0.33f)
                    radii.forEach { r ->
                        drawCircle(
                            color = gridColor,
                            radius = r,
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.5f)
                        )
                    }

                    // Crosshair Axes (N-S, E-W)
                    drawLine(
                        color = gridColor,
                        start = Offset(cx, cy - maxRadius),
                        end = Offset(cx, cy + maxRadius),
                        strokeWidth = 1.2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                    )
                    drawLine(
                        color = gridColor,
                        start = Offset(cx - maxRadius, cy),
                        end = Offset(cx + maxRadius, cy),
                        strokeWidth = 1.2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                    )

                    // Cardinal Labels (N, E, S, W) using native canvas
                    val paint = android.graphics.Paint().apply {
                        color = textColor.hashCode()
                        textSize = 28f
                        textAlign = android.graphics.Paint.Align.CENTER
                        isAntiAlias = true
                        typeface = android.graphics.Typeface.DEFAULT_BOLD
                    }

                    drawContext.canvas.nativeCanvas.drawText("N", cx, cy - maxRadius - 12f, paint)
                    drawContext.canvas.nativeCanvas.drawText("S", cx, cy + maxRadius + 30f, paint)
                    drawContext.canvas.nativeCanvas.drawText("E", cx + maxRadius + 22f, cy + 10f, paint)
                    drawContext.canvas.nativeCanvas.drawText("W", cx - maxRadius - 22f, cy + 10f, paint)

                    // Elevation labels
                    val elPaint = android.graphics.Paint().apply {
                        color = textColor.copy(alpha = 0.6f).hashCode()
                        textSize = 20f
                        textAlign = android.graphics.Paint.Align.LEFT
                        isAntiAlias = true
                    }
                    drawContext.canvas.nativeCanvas.drawText("30°", cx + 6f, cy - maxRadius * 0.66f + 8f, elPaint)
                    drawContext.canvas.nativeCanvas.drawText("60°", cx + 6f, cy - maxRadius * 0.33f + 8f, elPaint)

                    // Plot satellites
                    val satTextPaint = android.graphics.Paint().apply {
                        color = android.graphics.Color.WHITE
                        textSize = 20f
                        textAlign = android.graphics.Paint.Align.CENTER
                        isAntiAlias = true
                        typeface = android.graphics.Typeface.MONOSPACE
                    }

                    for (sat in satellites) {
                        // elevation 0 -> edge, 90 -> center
                        val elRatio = (90f - sat.elevationDegrees).coerceIn(0f, 90f) / 90f
                        val r = maxRadius * elRatio
                        // Azimuth: 0 = North, 90 = East, 180 = South, 270 = West
                        val angleRad = (sat.azimuthDegrees - 90f) * (PI / 180f)
                        val sx = (cx + r * cos(angleRad)).toFloat()
                        val sy = (cy + r * sin(angleRad)).toFloat()

                        val satColor = getConstellationColor(sat.constellationName)
                        val satRadius = 14f

                        if (sat.usedInFix) {
                            // Filled circle with glow
                            drawCircle(
                                color = satColor.copy(alpha = 0.3f),
                                radius = satRadius + 4f,
                                center = Offset(sx, sy)
                            )
                            drawCircle(
                                color = satColor,
                                radius = satRadius,
                                center = Offset(sx, sy)
                            )
                        } else {
                            // Hollow ring for satellites not used in fix
                            drawCircle(
                                color = satColor,
                                radius = satRadius,
                                center = Offset(sx, sy),
                                style = Stroke(width = 2.5f)
                            )
                        }

                        // SVID text inside/adjacent
                        val code = getConstellationCode(sat.constellationName)
                        val label = "$code${sat.svid}"
                        drawContext.canvas.nativeCanvas.drawText(label, sx, sy + 7f, satTextPaint)
                    }
                }
            }
        }
    }
}
