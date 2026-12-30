package com.express.pickup.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.express.pickup.core.PlatformCatalog
import com.express.pickup.core.PlatformEntry
import com.express.pickup.core.PlatformGroup
import com.express.pickup.core.PlatformOrderState
import com.express.pickup.ui.components.SymbolIcon
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Down
import top.yukonga.miuix.kmp.icon.symbol.Up
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun PlatformLauncherSheet(
    show: Boolean,
    group: PlatformGroup,
    orderState: PlatformOrderState,
    onSelectEntry: (PlatformEntry) -> Unit,
    onMoveEntry: (PlatformGroup, Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var sortMode by remember { mutableStateOf(false) }

    LaunchedEffect(show, group) {
        if (!show) sortMode = false
    }

    val title = if (group == PlatformGroup.IDENTITY) "平台身份码" else "平台实时取件"
    val savedIds = if (group == PlatformGroup.IDENTITY) orderState.identity else orderState.pickup
    val entries = remember(group, savedIds) {
        PlatformCatalog.getOrderedEntries(group, savedIds)
    }

    OverlayBottomSheet(
        show = show,
        title = title,
        startAction = {
            Text(
                text = if (sortMode) "完成" else "排序",
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { sortMode = !sortMode }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        },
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
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (sortMode) {
                Text(
                    text = "点击上下箭头调整平台顺序，调整后点左上角「完成」",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(vertical = 4.dp),
            ) {
                entries.forEachIndexed { index, entry ->
                    if (index > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    if (!sortMode) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectEntry(entry)
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    sortMode = true
                                },
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(entry.brandColorHex)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = entry.glyph,
                                style = MiuixTheme.textStyles.headline2,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = entry.name,
                                style = MiuixTheme.textStyles.body1,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = entry.detail,
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }

                        if (sortMode) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(
                                    onClick = { onMoveEntry(group, index, index - 1) },
                                    enabled = index > 0,
                                    minWidth = 34.dp,
                                    minHeight = 34.dp,
                                ) {
                                    SymbolIcon(
                                        symbol = MiuixIcons.Symbol.Up,
                                        contentDescription = "上移",
                                        size = 18.dp,
                                        tint = if (index > 0) {
                                            MiuixTheme.colorScheme.onSurface
                                        } else {
                                            MiuixTheme.colorScheme.disabledOnSurface
                                        },
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveEntry(group, index, index + 1) },
                                    enabled = index < entries.lastIndex,
                                    minWidth = 34.dp,
                                    minHeight = 34.dp,
                                ) {
                                    SymbolIcon(
                                        symbol = MiuixIcons.Symbol.Down,
                                        contentDescription = "下移",
                                        size = 18.dp,
                                        tint = if (index < entries.lastIndex) {
                                            MiuixTheme.colorScheme.onSurface
                                        } else {
                                            MiuixTheme.colorScheme.disabledOnSurface
                                        },
                                    )
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (!entry.actionLabel.isNullOrEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MiuixTheme.colorScheme.primaryContainer)
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = entry.actionLabel,
                                            style = MiuixTheme.textStyles.footnote1,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                }
                                SymbolIcon(
                                    symbol = MiuixIcons.Symbol.ChevronForward,
                                    contentDescription = null,
                                    size = 16.dp,
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.size(2.dp))
        }
    }
}
