package com.pgkchamps.parallaxwallpaper

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.max
import kotlin.math.min

@Composable
fun ImageCropDialog(
    uri: Uri,
    title: String,
    isForegroundObject: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (Bitmap) -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current

    val screenAspectRatio = remember(configuration) {
        val w = configuration.screenWidthDp.toFloat().coerceAtLeast(1f)
        val h = configuration.screenHeightDp.toFloat().coerceAtLeast(1f)
        w / h
    }

    val sourceBitmap = remember(uri) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > 2560 || bounds.outHeight / sampleSize > 2560) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        } catch (e: Exception) {
            null
        }
    }

    if (sourceBitmap == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val imageBitmap = remember(sourceBitmap) { sourceBitmap.asImageBitmap() }

    var userScale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    // Для фона вписываем с заполнением (max), для PNG-объекта вписываем целиком (min), чтобы сразу видеть весь объект
    val baseScale = remember(boxSize, sourceBitmap, isForegroundObject) {
        if (boxSize.width > 0 && boxSize.height > 0) {
            if (isForegroundObject) {
                min(
                    boxSize.width.toFloat() / sourceBitmap.width,
                    boxSize.height.toFloat() / sourceBitmap.height
                )
            } else {
                max(
                    boxSize.width.toFloat() / sourceBitmap.width,
                    boxSize.height.toFloat() / sourceBitmap.height
                )
            }
        } else {
            1f
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Двигайте пальцем и масштабируйте двумя",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .aspectRatio(screenAspectRatio)
                            .fillMaxHeight()
                            .background(if (isForegroundObject) Color(0xFF0E1417) else Color.Black)
                            .clipToBounds()
                            .onSizeChanged { boxSize = it }
                            .pointerInput(boxSize, baseScale, isForegroundObject) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val minZoom = if (isForegroundObject) 0.25f else 1f
                                    val newScale = (userScale * zoom).coerceIn(minZoom, 5f)
                                    userScale = newScale

                                    if (isForegroundObject) {
                                        // Для PNG-объекта разрешаем свободное перемещение в пределах экрана
                                        val limitX = boxSize.width * 0.6f
                                        val limitY = boxSize.height * 0.6f
                                        offset = Offset(
                                            x = (offset.x + pan.x).coerceIn(-limitX, limitX),
                                            y = (offset.y + pan.y).coerceIn(-limitY, limitY)
                                        )
                                    } else {
                                        // Для фона не даём вылезти за края рамки, чтобы не было чёрных полос
                                        val totalScale = baseScale * newScale
                                        val maxOffsetX = ((sourceBitmap.width * totalScale - boxSize.width) / 2f).coerceAtLeast(0f)
                                        val maxOffsetY = ((sourceBitmap.height * totalScale - boxSize.height) / 2f).coerceAtLeast(0f)
                                        offset = Offset(
                                            x = (offset.x + pan.x).coerceIn(-maxOffsetX, maxOffsetX),
                                            y = (offset.y + pan.y).coerceIn(-maxOffsetY, maxOffsetY)
                                        )
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val imgWidthDp = with(density) { sourceBitmap.width.toDp() }
                        val imgHeightDp = with(density) { sourceBitmap.height.toDp() }
                        val totalScale = baseScale * userScale

                        Image(
                            bitmap = imageBitmap,
                            contentDescription = null,
                            modifier = Modifier
                                .requiredSize(imgWidthDp, imgHeightDp)
                                .graphicsLayer {
                                    scaleX = totalScale
                                    scaleY = totalScale
                                    translationX = offset.x
                                    translationY = offset.y
                                }
                        )

                        val borderColor = MaterialTheme.colorScheme.primary
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawRect(
                                color = borderColor,
                                style = Stroke(width = 3.dp.toPx())
                            )
                            val insetX = size.width * (1f - 1f / 1.16f) / 2f
                            val insetY = size.height * (1f - 1f / 1.16f) / 2f
                            drawRect(
                                color = Color.White.copy(alpha = 0.65f),
                                topLeft = Offset(insetX, insetY),
                                size = Size(size.width - insetX * 2, size.height - insetY * 2),
                                style = Stroke(
                                    width = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
                                )
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Отмена")
                    }
                    OutlinedButton(
                        onClick = {
                            userScale = 1f
                            offset = Offset.Zero
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Сброс")
                    }
                    Button(
                        onClick = {
                            val cropped = cropBitmapFromTransform(
                                source = sourceBitmap,
                                boxWidth = boxSize.width.toFloat(),
                                boxHeight = boxSize.height.toFloat(),
                                baseScale = baseScale,
                                userScale = userScale,
                                userOffset = offset,
                                aspectRatio = screenAspectRatio
                            )
                            onConfirm(cropped)
                        },
                        modifier = Modifier.weight(1.2f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Готово", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
private fun cropBitmapFromTransform(
    source: Bitmap,
    boxWidth: Float,
    boxHeight: Float,
    baseScale: Float,
    userScale: Float,
    userOffset: Offset,
    aspectRatio: Float
): Bitmap {
    if (boxWidth <= 0f || boxHeight <= 0f) return source
    val outHeight = 2400
    val outWidth = (outHeight * aspectRatio).toInt().coerceAtLeast(1080)
    val result = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(result)
    val totalScaleInBox = baseScale * userScale
    val ratioToOut = outWidth / boxWidth
    val finalScale = totalScaleInBox * ratioToOut
    val matrix = Matrix().apply {
        postTranslate(-source.width / 2f, -source.height / 2f)
        postScale(finalScale, finalScale)
        postTranslate(
            outWidth / 2f + userOffset.x * ratioToOut,
            outHeight / 2f + userOffset.y * ratioToOut
        )
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(source, matrix, paint)
    return result
}