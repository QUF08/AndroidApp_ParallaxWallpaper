package com.pgkchamps.parallaxwallpaper

import android.app.KeyguardManager
import android.app.WallpaperColors
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.SurfaceHolder
import androidx.annotation.RequiresApi
import kotlin.math.abs
import kotlin.math.max

class ParallaxWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = ParallaxEngine()

    inner class ParallaxEngine : Engine(), SensorEventListener, Choreographer.FrameCallback {

        private val sensorManager by lazy { getSystemService(Context.SENSOR_SERVICE) as SensorManager }
        private val keyguardManager by lazy { getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager }
        private val rotationSensor by lazy {
            sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
                ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        }

        private var width = 0
        private var height = 0
        private var visible = false
        private var sensorRegistered = false
        private var frameLoopRunning = false

        private var lockBgBitmap: Bitmap? = null
        private var lockFgBitmap: Bitmap? = null
        private var homeBgBitmap: Bitmap? = null
        private var homeFgBitmap: Bitmap? = null
        private var lastLoadedTimestamp = -1L

        private var targetX = 0f
        private var targetY = 0f
        private var currentX = 0f
        private var currentY = 0f

        private var basePitch: Float? = null
        private var baseRoll: Float? = null

        private val rotationMatrix = FloatArray(9)
        private val orientationAngles = FloatArray(3)
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

        private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                notifyColorsChanged()
            }
        }

        private val screenStateReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        basePitch = null
                        baseRoll = null
                        targetX = 0f
                        targetY = 0f
                        updateEngineState()
                        drawFrame()
                    }
                    Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_ON -> {
                        updateEngineState()
                        drawFrame()
                    }
                }
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder?) {
            super.onCreate(surfaceHolder)
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(screenStateReceiver, filter)
            }

            getSharedPreferences("parallax_prefs", Context.MODE_PRIVATE)
                .registerOnSharedPreferenceChangeListener(prefListener)
        }

        override fun onSurfaceChanged(holder: SurfaceHolder?, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            this.width = width
            this.height = height
            reloadBitmapsIfNeeded(force = true)
            drawFrame()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            if (visible) {
                reloadBitmapsIfNeeded(force = false)
                updateEngineState()
                drawFrame()
            } else {
                stopLoops()
            }
        }

        override fun onDestroy() {
            stopLoops()
            try {
                unregisterReceiver(screenStateReceiver)
            } catch (_: Exception) {
            }
            getSharedPreferences("parallax_prefs", Context.MODE_PRIVATE)
                .unregisterOnSharedPreferenceChangeListener(prefListener)
            recycleBitmaps()
            super.onDestroy()
        }

        private fun isLocked(): Boolean = keyguardManager.isKeyguardLocked

        private fun shouldUseGyro(): Boolean {
            return if (isLocked()) {
                WallpaperConfig.isLockGyroEnabled(this@ParallaxWallpaperService)
            } else {
                WallpaperConfig.isHomeGyroEnabled(this@ParallaxWallpaperService)
            }
        }

        private fun updateEngineState() {
            if (visible && shouldUseGyro() && rotationSensor != null) {
                if (!sensorRegistered) {
                    sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
                    sensorRegistered = true
                }
                if (!frameLoopRunning) {
                    frameLoopRunning = true
                    Choreographer.getInstance().postFrameCallback(this)
                }
            } else {
                stopLoops()
                targetX = 0f
                targetY = 0f
                currentX = 0f
                currentY = 0f
            }
        }

        private fun stopLoops() {
            if (sensorRegistered) {
                sensorManager.unregisterListener(this)
                sensorRegistered = false
            }
            if (frameLoopRunning) {
                frameLoopRunning = false
                Choreographer.getInstance().removeFrameCallback(this)
            }
        }

        override fun onSensorChanged(event: SensorEvent) {
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            SensorManager.getOrientation(rotationMatrix, orientationAngles)

            val pitch = orientationAngles[1]
            val roll = orientationAngles[2]

            if (basePitch == null || baseRoll == null) {
                basePitch = pitch
                baseRoll = roll
            }

            val maxAngle = 0.32f
            targetX = ((roll - baseRoll!!) / maxAngle).coerceIn(-1f, 1f)
            targetY = ((pitch - basePitch!!) / maxAngle).coerceIn(-1f, 1f)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

        override fun doFrame(frameTimeNanos: Long) {
            if (!frameLoopRunning || !visible) return

            val smoothing = 0.14f
            val dx = targetX - currentX
            val dy = targetY - currentY

            if (abs(dx) > 0.0005f || abs(dy) > 0.0005f) {
                currentX += dx * smoothing
                currentY += dy * smoothing
                drawFrame()
            }

            Choreographer.getInstance().postFrameCallback(this)
        }

        private fun reloadBitmapsIfNeeded(force: Boolean) {
            if (width <= 0 || height <= 0) return
            val currentTimestamp = WallpaperConfig.getLastUpdate(this@ParallaxWallpaperService)
            if (!force && currentTimestamp == lastLoadedTimestamp) return

            lastLoadedTimestamp = currentTimestamp
            recycleBitmaps()

            val targetW = (width * 1.16f).toInt()
            val targetH = (height * 1.16f).toInt()

            lockBgBitmap = WallpaperConfig.loadScaledBitmap(this@ParallaxWallpaperService, WallpaperConfig.FILE_LOCK_BG, targetW, targetH)
                ?.let { scaleCenterCrop(it, targetW, targetH) }

            lockFgBitmap = WallpaperConfig.loadScaledBitmap(this@ParallaxWallpaperService, WallpaperConfig.FILE_LOCK_FG, targetW, targetH)
                ?.let { scaleCenterCrop(it, targetW, targetH) }

            homeBgBitmap = WallpaperConfig.loadScaledBitmap(this@ParallaxWallpaperService, WallpaperConfig.FILE_HOME_BG, targetW, targetH)
                ?.let { scaleCenterCrop(it, targetW, targetH) }

            homeFgBitmap = WallpaperConfig.loadScaledBitmap(this@ParallaxWallpaperService, WallpaperConfig.FILE_HOME_FG, targetW, targetH)
                ?.let { scaleCenterCrop(it, targetW, targetH) }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                notifyColorsChanged()
            }
        }

        @RequiresApi(Build.VERSION_CODES.O_MR1)
        override fun onComputeColors(): WallpaperColors? {
            if (WallpaperConfig.isSystemColorAuto(this@ParallaxWallpaperService)) {
                val paletteSource = homeBgBitmap ?: lockBgBitmap ?: return super.onComputeColors()
                return WallpaperColors.fromBitmap(paletteSource)
            } else {
                val colorInt = WallpaperConfig.getSystemColorInt(this@ParallaxWallpaperService)
                val primary = Color.valueOf(colorInt)
                return WallpaperColors(primary, primary, primary)
            }
        }

        private fun scaleCenterCrop(source: Bitmap, newWidth: Int, newHeight: Int): Bitmap {
            val scale = max(newWidth.toFloat() / source.width, newHeight.toFloat() / source.height)
            val scaledW = (source.width * scale).toInt()
            val scaledH = (source.height * scale).toInt()
            val scaled = Bitmap.createScaledBitmap(source, scaledW, scaledH, true)
            if (scaled != source) source.recycle()
            return scaled
        }
        private fun recycleBitmaps() {
            lockBgBitmap?.recycle()
            lockBgBitmap = null
            lockFgBitmap?.recycle()
            lockFgBitmap = null
            homeBgBitmap?.recycle()
            homeBgBitmap = null
            homeFgBitmap?.recycle()
            homeFgBitmap = null
        }
        private fun drawFrame() {
            val holder = surfaceHolder ?: return
            var canvas: Canvas? = null
            try {
                canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    holder.lockHardwareCanvas()
                } else {
                    holder.lockCanvas()
                } ?: return
                canvas.drawColor(Color.BLACK)
                val intensity = WallpaperConfig.getIntensity(this@ParallaxWallpaperService)
                val gyroActive = shouldUseGyro()
                val maxShiftX = if (gyroActive) width * 0.065f * intensity else 0f
                val maxShiftY = if (gyroActive) height * 0.065f * intensity else 0f
                val activeBg: Bitmap?
                val activeFg: Bitmap?
                if (isLocked()) {
                    activeBg = lockBgBitmap ?: homeBgBitmap
                    activeFg = if (lockBgBitmap != null || lockFgBitmap != null) lockFgBitmap else homeFgBitmap
                } else {
                    activeBg = homeBgBitmap ?: lockBgBitmap
                    activeFg = if (homeBgBitmap != null || homeFgBitmap != null) homeFgBitmap else lockFgBitmap
                }
                val bgFactor = if (activeFg != null) 0.55f else 1.0f
                activeBg?.let {
                    drawCenteredBitmap(canvas, it, currentX * maxShiftX * bgFactor, currentY * maxShiftY * bgFactor)
                }
                activeFg?.let {
                    drawCenteredBitmap(canvas, it, currentX * maxShiftX * 1.35f, currentY * maxShiftY * 1.35f)
                }
            } catch (e: Exception) {
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas)
                    } catch (e: Exception) {
                    }
                }
            }
        }

        private fun drawCenteredBitmap(canvas: Canvas, bitmap: Bitmap, dx: Float, dy: Float) {
            val left = (width - bitmap.width) / 2f + dx
            val top = (height - bitmap.height) / 2f + dy
            canvas.drawBitmap(bitmap, left, top, paint)
        }
    }
}
