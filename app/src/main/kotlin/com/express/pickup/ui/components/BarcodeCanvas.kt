package com.express.pickup.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.express.pickup.core.Code128Encoder
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File

@Composable
fun ExclusiveBarcodeStage(
    code: String,
    imagePath: String,
    modifier: Modifier = Modifier,
    barHeight: Dp = 96.dp,
    quietModules: Int = 10,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
) {
    val customBitmap = remember(imagePath) {
        if (imagePath.isNotBlank() && File(imagePath).exists()) {
            runCatching { BitmapFactory.decodeFile(imagePath)?.asImageBitmap() }.getOrNull()
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        when {
            customBitmap != null -> {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    val ratio = (customBitmap.width.toFloat() / customBitmap.height.toFloat().coerceAtLeast(1f))
                        .coerceIn(0.4f, 10f)
                    val targetHeight = (maxWidth / ratio).coerceIn(64.dp, barHeight)
                    Image(
                        bitmap = customBitmap,
                        contentDescription = "专属码 $code 条码图",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(targetHeight),
                        contentScale = ContentScale.Fit,
                    )
                }
            }

            Code128Encoder.isValidCode128B(code) -> {
                val encoded = remember(code) { Code128Encoder.encodeCode128B(code) }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight),
                ) {
                    val totalModules = encoded.totalModules + quietModules * 2
                    val moduleWidth = size.width / totalModules.toFloat()
                    drawRect(color = Color.White, size = size)
                    var x = quietModules.toFloat()
                    for (i in encoded.widths.indices) {
                        val w = encoded.widths[i]
                        if (i % 2 == 0) {
                            drawRect(
                                color = Color.Black,
                                topLeft = Offset(x * moduleWidth, 0f),
                                size = Size(w * moduleWidth, size.height),
                            )
                        }
                        x += w
                    }
                }
            }

            else -> {
                Text(
                    text = "当前专属码格式不支持自动生成条码，请导入微信条码截图",
                    style = MiuixTheme.textStyles.footnote1,
                    color = Color(0xFF555555),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 18.dp),
                )
            }
        }
    }
}
