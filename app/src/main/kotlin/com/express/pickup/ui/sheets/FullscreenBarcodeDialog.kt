package com.express.pickup.ui.sheets

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.express.pickup.core.ExclusiveCodeItem
import com.express.pickup.ui.components.ExclusiveBarcodeStage
import com.express.pickup.ui.components.SymbolIcon
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.RotateLeft

@Composable
fun FullscreenBarcodeDialog(
    item: ExclusiveCodeItem,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    var rotated by remember(item.id) { mutableStateOf(config.screenHeightDp >= config.screenWidthDp) }

    DisposableEffect(Unit) {
        val window = context.findActivity()?.window
        val previousBrightness = window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (window != null) {
            val lp = window.attributes
            lp.screenBrightness = 1.0f
            window.attributes = lp
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (window != null) {
                val lp = window.attributes
                lp.screenBrightness = previousBrightness
                window.attributes = lp
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .safeDrawingPadding()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { rotated = !rotated },
                    colors = ButtonDefaults.buttonColors(
                        color = Color(0xFFF2F4F7),
                        contentColor = Color(0xFF1A1A1A),
                    ),
                    cornerRadius = 14.dp,
                    minHeight = 40.dp,
                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    SymbolIcon(
                        symbol = MiuixIcons.Symbol.RotateLeft,
                        contentDescription = null,
                        size = 18.dp,
                        tint = Color(0xFF1A1A1A),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (rotated) "切换横屏" else "切换竖向",
                        color = Color(0xFF1A1A1A),
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    backgroundColor = Color(0xFFF2F4F7),
                ) {
                    SymbolIcon(
                        symbol = MiuixIcons.Symbol.Close1,
                        contentDescription = "关闭",
                        size = 20.dp,
                        tint = Color(0xFF1A1A1A),
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val stageWidth = if (rotated) {
                    (maxHeight * 0.92f).coerceAtLeast(280.dp)
                } else {
                    maxWidth
                }
                val barHeight = if (rotated) {
                    (maxWidth - 76.dp).coerceIn(170.dp, 280.dp)
                } else {
                    (maxHeight * 0.40f).coerceIn(152.dp, 240.dp)
                }
                Column(
                    modifier = Modifier
                        .requiredWidth(stageWidth)
                        .rotate(if (rotated) 90f else 0f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    ExclusiveBarcodeStage(
                        code = item.code,
                        imagePath = item.imagePath,
                        barHeight = barHeight,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = item.code,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (item.code.length > 10) 26.sp else 34.sp,
                        letterSpacing = if (item.code.length > 10) 1.5.sp else 3.sp,
                        color = Color(0xFF111111),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }

            Button(
                onClick = onCopy,
                colors = ButtonDefaults.buttonColors(
                    color = Color(0xFFF2F4F7),
                    contentColor = Color(0xFF1A1A1A),
                ),
                cornerRadius = 14.dp,
                insideMargin = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            ) {
                SymbolIcon(
                    symbol = MiuixIcons.Symbol.Copy,
                    contentDescription = null,
                    size = 18.dp,
                    tint = Color(0xFF1A1A1A),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "复制专属码",
                    color = Color(0xFF1A1A1A),
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
