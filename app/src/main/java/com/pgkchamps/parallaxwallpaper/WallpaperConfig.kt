package com.pgkchamps.parallaxwallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

object WallpaperConfig {
    private const val PREFS_NAME = "parallax_prefs"
    const val FILE_LOCK_BG = "lock_bg.png"
    const val FILE_LOCK_FG = "lock_fg.png"
    const val FILE_HOME_BG = "home_bg.png"
    const val FILE_HOME_FG = "home_fg.png"

    private const val KEY_LOCK_GYRO = "lock_gyro_enabled"
    private const val KEY_HOME_GYRO = "home_gyro_enabled"
    private const val KEY_INTENSITY = "parallax_intensity"
    private const val KEY_LAST_UPDATE = "last_update"
    private const val KEY_DARK_THEME = "dark_theme"
    private const val KEY_SYSTEM_COLOR_AUTO = "system_color_auto"
    private const val KEY_SYSTEM_COLOR_INT = "system_color_int"
    private const val KEY_CUSTOM_HUE = "custom_hue"
    private const val KEY_CUSTOM_SAT = "custom_sat"
    private const val KEY_CUSTOM_LIGHT = "custom_light"

    fun setSystemColorAuto(context: Context, isAuto: Boolean) {
        prefs(context).edit().putBoolean(KEY_SYSTEM_COLOR_AUTO, isAuto).apply()
        notifyUpdated(context)
    }

    fun isSystemColorAuto(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SYSTEM_COLOR_AUTO, true)

    fun setSystemColorInt(context: Context, colorInt: Int) {
        prefs(context).edit()
            .putBoolean(KEY_SYSTEM_COLOR_AUTO, false)
            .putInt(KEY_SYSTEM_COLOR_INT, colorInt)
            .apply()
        notifyUpdated(context)
    }

    fun getSystemColorInt(context: Context): Int =
        prefs(context).getInt(KEY_SYSTEM_COLOR_INT, 0xFF2A9D8F.toInt())

    fun saveCustomHsl(context: Context, hue: Float, sat: Float, light: Float) {
        prefs(context).edit()
            .putFloat(KEY_CUSTOM_HUE, hue)
            .putFloat(KEY_CUSTOM_SAT, sat)
            .putFloat(KEY_CUSTOM_LIGHT, light)
            .apply()
    }

    fun getCustomHsl(context: Context): Triple<Float, Float, Float> {
        val p = prefs(context)
        return Triple(
            p.getFloat(KEY_CUSTOM_HUE, 173f),  // Бирюзовый по умолчанию
            p.getFloat(KEY_CUSTOM_SAT, 0.65f),
            p.getFloat(KEY_CUSTOM_LIGHT, 0.50f) // Ровно посередине (нейтральный чистый цвет)
        )
    }

    fun setDarkTheme(context: Context, isDark: Boolean) {
        prefs(context).edit().putBoolean(KEY_DARK_THEME, isDark).apply()
    }

    fun isDarkTheme(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DARK_THEME, true) // По умолчанию тёмная тема в стиль иконки

    fun saveCroppedBitmap(context: Context, bitmap: Bitmap, fileName: String): Boolean {
        return try {
            val file = File(context.filesDir, fileName)
            FileOutputStream(file).use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, output)
            }
            notifyUpdated(context)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun saveImageFromUri(context: Context, uri: Uri, fileName: String): Boolean {
        return try {
            // Сначала проверяем реальные размеры картинки
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOptions)
            }

            // Ограничиваем максимальный размер до 2560px по длинной стороне, чтобы не забивать память
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(boundsOptions, 1440, 2560)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOptions)
            } ?: return false

            val file = File(context.filesDir, fileName)
            FileOutputStream(file).use { output ->
                // Сохраняем в PNG (сохраняет прозрачность для машинки и качество для фона)
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, output)
            }
            bitmap.recycle()
            notifyUpdated(context)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun clearImage(context: Context, fileName: String) {
        val file = File(context.filesDir, fileName)
        if (file.exists()) {
            file.delete()
            notifyUpdated(context)
        }
    }

    fun hasImage(context: Context, fileName: String): Boolean {
        val file = File(context.filesDir, fileName)
        return file.exists() && file.length() > 0
    }

    fun loadScaledBitmap(context: Context, fileName: String, reqWidth: Int, reqHeight: Int): Bitmap? {
        val file = File(context.filesDir, fileName)
        if (!file.exists()) return null

        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(file.absolutePath, options)

        options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight)
        options.inJustDecodeBounds = false
        options.inPreferredConfig = Bitmap.Config.ARGB_8888
        return BitmapFactory.decodeFile(file.absolutePath, options)
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val (height: Int, width: Int) = options.outHeight to options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    fun setLockGyroEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_LOCK_GYRO, enabled).apply()
        notifyUpdated(context)
    }

    fun isLockGyroEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_LOCK_GYRO, true)

    fun setHomeGyroEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HOME_GYRO, enabled).apply()
        notifyUpdated(context)
    }

    fun isHomeGyroEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HOME_GYRO, false)

    fun setIntensity(context: Context, value: Float) {
        prefs(context).edit().putFloat(KEY_INTENSITY, value).apply()
        notifyUpdated(context)
    }

    fun getIntensity(context: Context): Float =
        prefs(context).getFloat(KEY_INTENSITY, 1.0f)

    fun getLastUpdate(context: Context): Long =
        prefs(context).getLong(KEY_LAST_UPDATE, 0L)

    private fun notifyUpdated(context: Context) {
        prefs(context).edit().putLong(KEY_LAST_UPDATE, System.currentTimeMillis()).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
