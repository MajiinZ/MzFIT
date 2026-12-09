package com.mlpt.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.mlpt.navigation.Destination

/** Decorative icons inherit their label from the surrounding navigation item. */
@Composable
internal fun TrainingNavIcon(destination: Destination) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val scale = size.minDimension / 24f
        fun point(x: Float, y: Float) = Offset(x * scale, y * scale)
        fun line(x: Float, y: Float, x2: Float, y2: Float) = drawLine(color, point(x,y), point(x2,y2), 1.8f * scale, StrokeCap.Round)
        when (destination) {
            Destination.Home -> {
                val roof = Path().apply { moveTo(3*scale, 10*scale); lineTo(12*scale, 3*scale); lineTo(21*scale,10*scale) }
                drawPath(roof,color,style=Stroke(1.8f*scale,cap=StrokeCap.Round))
                line(5f,10f,5f,21f); line(5f,21f,19f,21f); line(19f,21f,19f,10f)
                line(10f,21f,10f,14f); line(10f,14f,14f,14f); line(14f,14f,14f,21f)
            }
            Destination.Workouts -> {
                line(2f,9f,2f,15f); line(5f,6f,5f,18f); line(5f,12f,19f,12f)
                line(19f,6f,19f,18f); line(22f,9f,22f,15f)
            }
            Destination.MuscleMap -> {
                drawCircle(color, 2.5f*scale, point(12f,4f), style=Stroke(1.8f*scale))
                line(5f,9f,19f,9f); line(12f,7f,12f,15f); line(12f,15f,7f,22f); line(12f,15f,17f,22f)
            }
            Destination.Profile -> {
                line(3f,3f,3f,21f); line(3f,21f,22f,21f)
                line(7f,16f,11f,11f); line(11f,11f,15f,14f); line(15f,14f,21f,6f)
            }
            Destination.Pose -> {
                line(3f,8f,3f,3f); line(3f,3f,8f,3f); line(16f,3f,21f,3f); line(21f,3f,21f,8f)
                line(3f,16f,3f,21f); line(3f,21f,8f,21f); line(16f,21f,21f,21f); line(21f,21f,21f,16f)
                drawCircle(color,3f*scale,point(12f,12f),style=Stroke(1.8f*scale))
            }
            Destination.Tools -> {
                line(5f,3f,5f,21f); line(12f,3f,12f,21f); line(19f,3f,19f,21f)
                drawCircle(color,2f*scale,point(5f,8f)); drawCircle(color,2f*scale,point(12f,16f)); drawCircle(color,2f*scale,point(19f,10f))
            }
            Destination.Privacy -> {
                drawCircle(color,9f*scale,point(12f,12f),style=Stroke(1.8f*scale))
                drawCircle(color,1f*scale,point(12f,7f)); line(12f,11f,12f,17f)
            }
        }
    }
}
