package com.express.pickup.ui.sheets

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.express.pickup.R
import com.express.pickup.core.IllustrationSettings
import com.express.pickup.ui.components.SymbolIcon
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Photos
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File

@Composable
fun IllustrationSheet(
    show: Boolean,
    settings: IllustrationSettings,
    onSetEnabled: (Boolean) -> Unit,
    onChooseImage: () -> Unit,
    onResetDefault: () -> Unit,
    onDismiss: () -> Unit,
) {
    val customBitmap = remember(settings.imagePath) {
        if (settings.imagePath.isNotBlank() && File(settings.imagePath).exists()) {
            runCatching { BitmapFactory.decodeFile(settings.imagePath)?.asImageBitmap() }.getOrNull()
        } else {
            null
        }
    }

    OverlayBottomSheet(
        show = show,
        title = "顶部插图",
        endAction = {
            IconButton(onClick = onDismiss) {
                SymbolIcon(
                    symbol = MiuixIcons.Symbol.Close1,
                    contentDescription = "关闭",
                    size = 20.dp,
                )
            }
        },
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    checked = settings.enabled,
                    onCheckedChange = onSetEnabled,
                    title = "显示顶部插图",
                )
            }

            if (customBitmap != null) {
                Image(
                    bitmap = customBitmap,
                    contentDescription = "插图预览",
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1361f / 674f)
                        .clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.pickup_lockers),
                    contentDescription = "插图预览",
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1361f / 674f)
                        .clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Crop,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onChooseImage,
                    modifier = Modifier.weight(1f),
                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    SymbolIcon(
                        symbol = MiuixIcons.Symbol.Photos,
                        contentDescription = null,
                        size = 18.dp,
                        tint = MiuixTheme.colorScheme.onSecondaryVariant,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "从相册选择",
                        style = MiuixTheme.textStyles.button,
                        color = MiuixTheme.colorScheme.onSecondaryVariant,
                    )
                }
                if (settings.imagePath.isNotBlank()) {
                    TextButton(
                        text = "恢复默认",
                        onClick = onResetDefault,
                    )
                }
            }
        }
    }
}
