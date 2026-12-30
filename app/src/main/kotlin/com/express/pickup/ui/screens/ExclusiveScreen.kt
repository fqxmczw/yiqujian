package com.express.pickup.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.express.pickup.R
import com.express.pickup.core.ExclusiveCodeItem
import com.express.pickup.ui.AppUiState
import com.express.pickup.ui.components.ExclusiveBarcodeStage
import com.express.pickup.ui.components.SymbolIcon
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.Help
import top.yukonga.miuix.kmp.icon.symbol.Scan
import top.yukonga.miuix.kmp.icon.symbol.Sort1
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import java.io.File

@Composable
fun ExclusiveScreen(
    state: AppUiState,
    contentPadding: PaddingValues,
    onSelectExclusive: (String) -> Unit,
    onStepExclusive: (Int) -> Unit,
    onOpenEditor: (ExclusiveCodeItem?) -> Unit,
    onOpenReorder: () -> Unit,
    onOpenFullscreen: () -> Unit,
    onOpenHelp: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val active = state.activeExclusive
    val displayNames = state.exclusiveDisplayNames

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 20.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.illustrationSettings.enabled) {
            item(key = "illustration") {
                TopIllustrationCard(imagePath = state.illustrationSettings.imagePath)
            }
        }

        if (state.exclusiveCodes.isNotEmpty()) {
            item(key = "switcher") {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(state.exclusiveCodes, key = { it.id }) { item ->
                        val isActive = item.id == active?.id
                        val label = displayNames[item.id] ?: "专属码"
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isActive) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.surfaceContainer
                                    },
                                )
                                .combinedClickable(
                                    onClick = { onSelectExclusive(item.id) },
                                    onLongClick = {
                                        if (state.exclusiveCodes.size >= 2) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onOpenReorder()
                                        }
                                    },
                                )
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = label,
                                style = MiuixTheme.textStyles.footnote1,
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isActive) {
                                    MiuixTheme.colorScheme.onPrimary
                                } else {
                                    MiuixTheme.colorScheme.onSurfaceContainer
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (state.exclusiveCodes.size >= 2) {
                        item(key = "reorder") {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                                    .clickable(onClick = onOpenReorder)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                SymbolIcon(
                                    symbol = MiuixIcons.Symbol.Sort1,
                                    contentDescription = null,
                                    size = 15.dp,
                                    tint = MiuixTheme.colorScheme.onSurfaceContainer,
                                )
                                Text(
                                    text = "排序",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceContainer,
                                )
                            }
                        }
                    }

                    item(key = "add") {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                                .clickable { onOpenEditor(null) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SymbolIcon(
                                symbol = MiuixIcons.Symbol.Add,
                                contentDescription = null,
                                size = 15.dp,
                                tint = MiuixTheme.colorScheme.primary,
                            )
                            Text(
                                text = "添加专属码",
                                style = MiuixTheme.textStyles.footnote1,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        item(key = "exclusive-main") {
            if (active != null) {
                val ownerName = displayNames[active.id] ?: "专属码"
                val sourceTag = if (active.imagePath.isNotBlank()) "微信原图" else "标准条码"
                var dragAccum = 0f

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(active.id, state.exclusiveCodes.size) {
                            if (state.exclusiveCodes.size <= 1) return@pointerInput
                            detectHorizontalDragGestures(
                                onDragStart = { dragAccum = 0f },
                                onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                                onDragEnd = {
                                    if (dragAccum <= -72f) onStepExclusive(1)
                                    else if (dragAccum >= 72f) onStepExclusive(-1)
                                },
                            )
                        },
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MiuixTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "$ownerName · $sourceTag",
                                style = MiuixTheme.textStyles.footnote1,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onPrimaryContainer,
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onOpenEditor(active) }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SymbolIcon(
                                symbol = MiuixIcons.Symbol.Edit,
                                contentDescription = null,
                                size = 16.dp,
                                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                            )
                            Text(
                                text = "编辑",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 14.dp,
                        colors = CardDefaults.defaultColors(
                            color = Color.White,
                            contentColor = Color(0xFF111111),
                        ),
                        pressFeedbackType = PressFeedbackType.Sink,
                        onClick = onOpenFullscreen,
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    ) {
                        ExclusiveBarcodeStage(
                            code = active.code,
                            imagePath = active.imagePath,
                            barHeight = 104.dp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = active.code,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (active.code.length > 10) 20.sp else 26.sp,
                            letterSpacing = if (active.code.length > 10) 1.sp else 2.5.sp,
                            color = Color(0xFF111111),
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SymbolIcon(
                                symbol = MiuixIcons.Symbol.Scan,
                                contentDescription = null,
                                size = 15.dp,
                                tint = MiuixTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = "点击全屏扫码",
                                style = MiuixTheme.textStyles.footnote1,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(horizontal = 24.dp, vertical = 32.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(MiuixTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            SymbolIcon(
                                symbol = MiuixIcons.Symbol.Scan,
                                contentDescription = null,
                                size = 28.dp,
                                tint = MiuixTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Text(
                            text = "暂无专属码",
                            style = MiuixTheme.textStyles.title4,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "添加易递通等专属码后，自动生成高清 Code 128B 条形码",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = { onOpenEditor(null) },
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) {
                            SymbolIcon(
                                symbol = MiuixIcons.Symbol.Add,
                                contentDescription = null,
                                size = 18.dp,
                                tint = MiuixTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = "添加专属码",
                                style = MiuixTheme.textStyles.button,
                                color = MiuixTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }
            }
        }

        item(key = "help-link") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenHelp)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    SymbolIcon(
                        symbol = MiuixIcons.Symbol.Help,
                        contentDescription = null,
                        size = 16.dp,
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Text(
                        text = "出站帮助",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}

@Composable
private fun TopIllustrationCard(imagePath: String) {
    val customBitmap = remember(imagePath) {
        if (imagePath.isNotBlank() && File(imagePath).exists()) {
            runCatching { BitmapFactory.decodeFile(imagePath)?.asImageBitmap() }.getOrNull()
        } else {
            null
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
    ) {
        if (customBitmap != null) {
            Image(
                bitmap = customBitmap,
                contentDescription = "顶部自定义插图",
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1361f / 674f),
                contentScale = ContentScale.Crop,
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.pickup_lockers),
                contentDescription = "顶部插图",
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1361f / 674f),
                contentScale = ContentScale.Crop,
            )
        }
    }
}
