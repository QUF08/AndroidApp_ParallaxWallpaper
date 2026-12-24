package com.pgkchamps.parallaxwallpaper

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pgkchamps.parallaxwallpaper.ui.theme.ParallaxWallpaperTheme
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils


class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            var isDarkTheme by remember { mutableStateOf(WallpaperConfig.isDarkTheme(context)) }

            ParallaxWallpaperTheme(darkTheme = isDarkTheme) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background
                ) { innerPadding ->
                    WallpaperSetupScreen(
                        modifier = Modifier.padding(innerPadding),
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = { newDark ->
                            isDarkTheme = newDark
                            WallpaperConfig.setDarkTheme(context, newDark)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun WallpaperSetupScreen(
    modifier: Modifier = Modifier,
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit
) {
    val context = LocalContext.current

    var hasLockBg by remember { mutableStateOf(WallpaperConfig.hasImage(context, WallpaperConfig.FILE_LOCK_BG)) }
    var hasLockFg by remember { mutableStateOf(WallpaperConfig.hasImage(context, WallpaperConfig.FILE_LOCK_FG)) }
    var hasHomeBg by remember { mutableStateOf(WallpaperConfig.hasImage(context, WallpaperConfig.FILE_HOME_BG)) }
    var hasHomeFg by remember { mutableStateOf(WallpaperConfig.hasImage(context, WallpaperConfig.FILE_HOME_FG)) }

    var lockGyro by remember { mutableStateOf(WallpaperConfig.isLockGyroEnabled(context)) }
    var homeGyro by remember { mutableStateOf(WallpaperConfig.isHomeGyroEnabled(context)) }
    var intensity by remember { mutableFloatStateOf(WallpaperConfig.getIntensity(context)) }

    // Активное окно выбора ракурса: Pair(Uri картинки, Pair(имя файла, заголовок окна))
    var pendingCrop by remember { mutableStateOf<Pair<Uri, Pair<String, String>>?>(null) }

    val lockBgPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { pendingCrop = it to (WallpaperConfig.FILE_LOCK_BG to "Блокировка: Основное фото / Фон") }
    }
    val lockFgPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { pendingCrop = it to (WallpaperConfig.FILE_LOCK_FG to "Блокировка: 3D-объект (PNG)") }
    }
    val homeBgPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { pendingCrop = it to (WallpaperConfig.FILE_HOME_BG to "Рабочий стол: Основное фото / Фон") }
    }
    val homeFgPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { pendingCrop = it to (WallpaperConfig.FILE_HOME_FG to "Рабочий стол: 3D-объект (PNG)") }
    }

    pendingCrop?.let { (uri, target) ->
        val (fileName, dialogTitle) = target
        val isFg = fileName == WallpaperConfig.FILE_LOCK_FG || fileName == WallpaperConfig.FILE_HOME_FG
        ImageCropDialog(
            uri = uri,
            title = dialogTitle,
            isForegroundObject = isFg,
            onDismiss = { pendingCrop = null },
            onConfirm = { croppedBitmap ->
                val saved = WallpaperConfig.saveCroppedBitmap(context, croppedBitmap, fileName)
                croppedBitmap.recycle()
                if (saved) {
                    when (fileName) {
                        WallpaperConfig.FILE_LOCK_BG -> hasLockBg = true
                        WallpaperConfig.FILE_LOCK_FG -> hasLockFg = true
                        WallpaperConfig.FILE_HOME_BG -> hasHomeBg = true
                        WallpaperConfig.FILE_HOME_FG -> hasHomeFg = true
                    }
                    Toast.makeText(context, "Ракурс сохранён!", Toast.LENGTH_SHORT).show()
                }
                pendingCrop = null
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Заголовок + переключатель светлой/тёмной темы
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "3D Параллакс",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            FilledTonalIconButton(
                onClick = { onToggleTheme(!isDarkTheme) },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.primary
                )
            ) {
                val iconColor = MaterialTheme.colorScheme.primary
                val bgColor = MaterialTheme.colorScheme.surfaceVariant
                Canvas(modifier = Modifier.size(22.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    if (isDarkTheme) {
                        drawCircle(color = iconColor, radius = size.minDimension * 0.24f)
                        val innerR = size.minDimension * 0.34f
                        val outerR = size.minDimension * 0.45f
                        for (i in 0 until 8) {
                            val angle = Math.toRadians(i * 45.0)
                            drawLine(
                                color = iconColor,
                                start = Offset(cx + (innerR * cos(angle)).toFloat(), cy + (innerR * sin(angle)).toFloat()),
                                end = Offset(cx + (outerR * cos(angle)).toFloat(), cy + (outerR * sin(angle)).toFloat()),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    } else {
                        drawCircle(color = iconColor, radius = size.minDimension * 0.36f)
                        drawCircle(
                            color = bgColor,
                            radius = size.minDimension * 0.30f,
                            center = Offset(cx + size.width * 0.16f, cy - size.height * 0.14f)
                        )
                    }
                }
            }
        }

        // КАРТОЧКА 1: ЭКРАН БЛОКИРОВКИ
        ScreenSettingsCard(
            title = "Экран блокировки",
            hasBg = hasLockBg,
            hasFg = hasLockFg,
            gyroEnabled = lockGyro,
            onPickBg = { lockBgPicker.launch("image/*") },
            onClearBg = {
                WallpaperConfig.clearImage(context, WallpaperConfig.FILE_LOCK_BG)
                hasLockBg = false
            },
            onPickFg = { lockFgPicker.launch("image/*") },
            onClearFg = {
                WallpaperConfig.clearImage(context, WallpaperConfig.FILE_LOCK_FG)
                hasLockFg = false
            },
            onToggleGyro = {
                lockGyro = it
                WallpaperConfig.setLockGyroEnabled(context, it)
            }
        )

        // КАРТОЧКА 2: РАБОЧИЙ СТОЛ
        ScreenSettingsCard(
            title = "Рабочий стол",
            hasBg = hasHomeBg,
            hasFg = hasHomeFg,
            gyroEnabled = homeGyro,
            onPickBg = { homeBgPicker.launch("image/*") },
            onClearBg = {
                WallpaperConfig.clearImage(context, WallpaperConfig.FILE_HOME_BG)
                hasHomeBg = false
            },
            onPickFg = { homeFgPicker.launch("image/*") },
            onClearFg = {
                WallpaperConfig.clearImage(context, WallpaperConfig.FILE_HOME_FG)
                hasHomeFg = false
            },
            onToggleGyro = {
                homeGyro = it
                WallpaperConfig.setHomeGyroEnabled(context, it)
            }
        )

        // КАРТОЧКА 3: СИЛА СДВИГА И УСТАНОВКА
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Сила 3D-сдвига: ${"%.1f".format(intensity)}x",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Slider(
                    value = intensity,
                    onValueChange = {
                        intensity = it
                        WallpaperConfig.setIntensity(context, it)
                    },
                    valueRange = 0.2f..2.0f
                )
            }
        }
        // КАРТОЧКА 4: ВЫБОР ЦВЕТОВОЙ СХЕМЫ ТЕЛЕФОНА
        SystemColorPickerCard()

        Button(
            onClick = {
                try {
                    val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                        putExtra(
                            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                            ComponentName(context, ParallaxWallpaperService::class.java)
                        )
                    }
                    context.startActivity(intent)
                } catch (e: Exception) {
                    val fallbackIntent = Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)
                    context.startActivity(fallbackIntent)
                }
            },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            Text("Установить как обои", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}
@Composable
private fun ScreenSettingsCard(
    title: String,
    hasBg: Boolean,
    hasFg: Boolean,
    gyroEnabled: Boolean,
    onPickBg: () -> Unit,
    onClearBg: () -> Unit,
    onPickFg: () -> Unit,
    onClearFg: () -> Unit,
    onToggleGyro: (Boolean) -> Unit
) {
// Автоматически определяем и показываем текущий режим экрана
    val modeLabel = when {
        hasBg && hasFg && gyroEnabled -> "Режим: 3D-параллакс (2 слоя)"
        (hasBg || hasFg) && gyroEnabled -> "Режим: 1 слой с гироскопом"
        hasBg || hasFg -> "Режим: Обычные статичные обои"
        else -> "Обои не выбраны"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = modeLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
// Слой 1: Основное фото или задний фон
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("1. Основное фото / Фон", fontWeight = FontWeight.Medium)
                    Text(
                        text = if (hasBg) "Загружено" else "Не выбрано",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasBg) {
                        OutlinedButton(onClick = onClearBg) { Text("Сброс") }
                    }
                    Button(onClick = onPickBg) { Text("Выбрать") }
                }
            }
// Слой 2: Объект (PNG) для 3D-эффекта
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("2. 3D-объект (PNG поверх)", fontWeight = FontWeight.Medium)
                    Text(
                        text = if (hasFg) "Загружен" else "Опционально (для 2 слоёв)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasFg) {
                        OutlinedButton(onClick = onClearFg) { Text("Сброс") }
                    }
                    Button(onClick = onPickFg) { Text("Выбрать") }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Реакция на гироскоп")
                Switch(
                    checked = gyroEnabled,
                    onCheckedChange = onToggleGyro
                )
            }
        }
    }
}
@Composable
private fun SystemColorPickerCard() {
    val context = LocalContext.current

    var isAuto by remember { mutableStateOf(WallpaperConfig.isSystemColorAuto(context)) }
    var selectedColorInt by remember { mutableIntStateOf(WallpaperConfig.getSystemColorInt(context)) }

    val initialHsl = remember { WallpaperConfig.getCustomHsl(context) }
    var hue by remember { mutableFloatStateOf(initialHsl.first) }
    var saturation by remember { mutableFloatStateOf(initialHsl.second) }
    var lightness by remember { mutableFloatStateOf(initialHsl.third) }
    var showCustomSliders by remember { mutableStateOf(!isAuto) }

    val presets = remember {
        listOf(
            0xFF2A9D8F.toInt(), // 1. Основной бирюзовый (из палитры приложения)
            0xFF56CFE1.toInt(), // 2. Светло-бирюзовый акцент (цвет орбит иконки)
            0xFF6EE7B7.toInt(), // 3. Аккуратный приглушённый мятный
            0xFF475569.toInt(), // 4. Нейтральный тёмно-серый графит
            0xFF6366F1.toInt(), // 5. Спокойный индиго-синий
            0xFFD97706.toInt()  // 6. Приглушённый тёплый янтарь
        )
    }


    val customComputedInt = remember(hue, saturation, lightness) {
        ColorUtils.HSLToColor(floatArrayOf(hue, saturation, lightness))
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Цветовая схема телефона",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (isAuto) "Авто (с обоев рабочего стола)" else "Выбран свой оттенок",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Предпросмотр активного цвета
                if (!isAuto) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(selectedColorInt))
                            .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                }
            }

            // Горизонтальный ряд кружочков выбора
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Кружок "Авто"
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF2A9D8F), Color(0xFF56CFE1), Color(0xFF264653))
                            )
                        )
                        .border(
                            width = if (isAuto) 3.dp else 1.dp,
                            color = if (isAuto) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                        .clickable {
                            isAuto = true
                            showCustomSliders = false
                            WallpaperConfig.setSystemColorAuto(context, true)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Авто",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                // 2. Готовые пресеты
                presets.forEach { presetInt ->
                    val isSelected = !isAuto && !showCustomSliders && selectedColorInt == presetInt
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color(presetInt))
                            .border(
                                width = if (isSelected) 3.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.onBackground else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable {
                                isAuto = false
                                showCustomSliders = false
                                selectedColorInt = presetInt
                                WallpaperConfig.setSystemColorInt(context, presetInt)
                            }
                    )
                }

                // 3. Кружок "Свой цвет в палитре" (радужный)
                val isCustomSelected = !isAuto && showCustomSliders
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.sweepGradient(
                                listOf(
                                    Color.Red, Color.Yellow, Color.Green,
                                    Color.Cyan, Color.Blue, Color.Magenta, Color.Red
                                )
                            )
                        )
                        .border(
                            width = if (isCustomSelected) 3.dp else 1.dp,
                            color = if (isCustomSelected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                        .clickable {
                            isAuto = false
                            showCustomSliders = true
                            selectedColorInt = customComputedInt
                            WallpaperConfig.setSystemColorInt(context, customComputedInt)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(Color(customComputedInt))
                            .border(1.dp, Color.White, CircleShape)
                    )
                }
            }

            // Панель тонкой настройки RGB/HSL (открывается при нажатии на радужный кружок)
            if (showCustomSliders) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                // Ползунок 1: Оттенок (Спектр)
                Column {
                    Text(
                        text = "Оттенок: ${hue.toInt()}°",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = hue,
                        onValueChange = {
                            hue = it
                            val newColor = ColorUtils.HSLToColor(floatArrayOf(hue, saturation, lightness))
                            selectedColorInt = newColor
                            WallpaperConfig.saveCustomHsl(context, hue, saturation, lightness)
                            WallpaperConfig.setSystemColorInt(context, newColor)
                        },
                        valueRange = 0f..360f
                    )
                }

                // Ползунок 2: Насыщенность
                Column {
                    Text(
                        text = "Насыщенность: ${(saturation * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = saturation,
                        onValueChange = {
                            saturation = it
                            val newColor = ColorUtils.HSLToColor(floatArrayOf(hue, saturation, lightness))
                            selectedColorInt = newColor
                            WallpaperConfig.saveCustomHsl(context, hue, saturation, lightness)
                            WallpaperConfig.setSystemColorInt(context, newColor)
                        },
                        valueRange = 0f..1f
                    )
                }

                // Ползунок 3: Светлота (0 = чёрный, 0.5 = нейтральный чистый, 1.0 = белый)
                Column {
                    val lightPercent = ((lightness - 0.5f) * 200).toInt()
                    val lightLabel = when {
                        lightPercent == 0 -> "Нейтральный (0%)"
                        lightPercent > 0 -> "Светлее (+$lightPercent%)"
                        else -> "Темнее ($lightPercent%)"
                    }
                    Text(
                        text = "Светлота: $lightLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = lightness,
                        onValueChange = {
                            lightness = it
                            val newColor = ColorUtils.HSLToColor(floatArrayOf(hue, saturation, lightness))
                            selectedColorInt = newColor
                            WallpaperConfig.saveCustomHsl(context, hue, saturation, lightness)
                            WallpaperConfig.setSystemColorInt(context, newColor)
                        },
                        valueRange = 0.05f..0.95f
                    )
                }
            }
        }
    }
}