package ru.zaycelov.app.ui.compass

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class CompassReading(
    val azimuthDeg: Float = 0f,
    val accuracy: Int = SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM,
    val hasSensor: Boolean = true,
) {
    val needsCalibration: Boolean
        get() = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW
}

/**
 * Hardware 60 FPS sensor compass using `TYPE_ROTATION_VECTOR` (with magnetometer+accelerometer fallback),
 * circular sin/cos smoothing (zero wrap-around jitter at 0°/360°), and true-north geomagnetic declination.
 */
@Composable
fun rememberLiveCompassReading(
    lat: Double,
    lon: Double,
): State<CompassReading> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(CompassReading()) }

    DisposableEffect(context, lat, lon) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        if (sm == null) {
            state.value = CompassReading(hasSensor = false)
            return@DisposableEffect onDispose {}
        }

        val declinationDeg = runCatching {
            GeomagneticField(
                lat.toFloat(),
                lon.toFloat(),
                200f,
                System.currentTimeMillis(),
            ).declination
        }.getOrDefault(0f)

        val rotSensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelSensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magSensor = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        var smoothSin = 0.0
        var smoothCos = 1.0
        var initialized = false
        val rotMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        var lastGravity: FloatArray? = null
        var lastGeomagnetic: FloatArray? = null
        var currentAcc = SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM

        fun publishRawAzimuth(rawRad: Float) {
            val trueDeg = ((Math.toDegrees(rawRad.toDouble()) + declinationDeg + 360.0) % 360.0)
            val rad = Math.toRadians(trueDeg)
            val alpha = 0.16
            if (!initialized) {
                smoothSin = sin(rad)
                smoothCos = cos(rad)
                initialized = true
            } else {
                smoothSin = smoothSin * (1.0 - alpha) + sin(rad) * alpha
                smoothCos = smoothCos * (1.0 - alpha) + cos(rad) * alpha
            }
            val smoothedDeg = ((Math.toDegrees(atan2(smoothSin, smoothCos)) + 360.0) % 360.0).toFloat()
            state.value = CompassReading(
                azimuthDeg = smoothedDeg,
                accuracy = currentAcc,
                hasSensor = true,
            )
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                        SensorManager.getOrientation(rotMatrix, orientation)
                        publishRawAzimuth(orientation[0])
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        lastGravity = event.values.clone()
                        val g = lastGravity
                        val m = lastGeomagnetic
                        if (g != null && m != null && SensorManager.getRotationMatrix(rotMatrix, null, g, m)) {
                            SensorManager.getOrientation(rotMatrix, orientation)
                            publishRawAzimuth(orientation[0])
                        }
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        lastGeomagnetic = event.values.clone()
                        val g = lastGravity
                        val m = lastGeomagnetic
                        if (g != null && m != null && SensorManager.getRotationMatrix(rotMatrix, null, g, m)) {
                            SensorManager.getOrientation(rotMatrix, orientation)
                            publishRawAzimuth(orientation[0])
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                currentAcc = accuracy
            }
        }

        if (rotSensor != null) {
            sm.registerListener(listener, rotSensor, SensorManager.SENSOR_DELAY_UI)
        } else if (accelSensor != null && magSensor != null) {
            sm.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_UI)
            sm.registerListener(listener, magSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            state.value = CompassReading(hasSensor = false)
        }

        onDispose {
            sm.unregisterListener(listener)
        }
    }

    return state
}

/**
 * Computes hunter stalking wind relation:
 * - Returns `0` = Facing INTO wind (ideal scent/dog approach!)
 * - Returns `1` = Crosswind
 * - Returns `2` = Wind at BACK (scent blows ahead toward game!)
 */
fun evaluateWindApproachZone(deviceHeadingDeg: Float, windFromDeg: Double): Int {
    val diff = kotlin.math.abs(((deviceHeadingDeg - windFromDeg + 540.0) % 360.0) - 180.0)
    return when {
        diff <= 55.0 -> 0
        diff <= 125.0 -> 1
        else -> 2
    }
}
