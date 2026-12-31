package com.express.pickup.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.express.pickup.core.PickedHistoryItem
import com.express.pickup.core.PickupCodeItem
import com.express.pickup.ui.AppUiState
import com.express.pickup.ui.ImportSheetTab
import com.express.pickup.ui.components.PillChip
import com.express.pickup.ui.components.SymbolIcon
import com.express.pickup.ui.components.formatMonthDay
import com.express.pickup.ui.components.formatShortTime
import com.express.pickup.ui.components.sourceDisplayLabel
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Alarm
import top.yukonga.miuix.kmp.icon.symbol.CheckmarkWithCircleBottom
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Coupon
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.FilePackage
import top.yukonga.miuix.kmp.icon.symbol.Messages
import top.yukonga.miuix.kmp.icon.symbol.Paste
import top.yukonga.miuix.kmp.icon.symbol.Undo
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

@Composable
fun PickupScreen(
    state: AppUiState,
    contentPadding: PaddingValues,
    onOpenImport: (ImportSheetTab) -> Unit,
    onQuickSmsClick: () -> Unit,
    onOpenAddPickup: () -> Unit,
    onEditPickup: (PickupCodeItem) -> Unit,
    onCopyPickup: (String) -> Unit,
    onMarkPicked: (String) -> Unit,
    onMarkAllPicked: () -> Unit,
    onDeletePickup: (String) -> Unit,
    onToggleGroup: (String) -> Unit,
    onImportClipboard: () -> Unit,
    onDismissClipboard: () -> Unit,
    onRestoreHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
) {
    val groupedCodes = remember(state.pickupCodes) {
        val map = LinkedHashMap<String, MutableList<PickupCodeItem>>()
        for (item in state.pickupCodes) {
            val label = item.label.trim()
            map.getOrPut(label) { mutableListOf() }.add(item)
        }
        map.entries.map { it.key to it.value.toList() }
    }
    var historyExpanded by remember { mutableStateOf(false) }

    val smsReady = state.autoStatus.hasSmsPermission
    val notifyGranted = state.autoStatus.hasNotificationAccess
    val notifyEnabled = notifyGranted && state.autoStatus.notifyEnabled
    val notifyActive = notifyEnabled && state.autoStatus.isNotifyConnected
    val notifyBadge = when {
        notifyActive -> "开"
        notifyEnabled -> "待连"
        notifyGranted -> "暂停"
        else -> "关"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "quick-actions") {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item("paste") {
                    PillChip(
                        text = "粘贴导入",
                        selected = false,
                        leadingSymbol = MiuixIcons.Symbol.Paste,
                        onClick = { onOpenImport(ImportSheetTab.PASTE) },
                    )
                }
                item("sms") {
                    PillChip(
                        text = if (state.smsScanBusy) "扫描中…" else "扫描短信",
                        selected = smsReady,
                        leadingSymbol = MiuixIcons.Symbol.Messages,
                        onClick = onQuickSmsClick,
                    )
                }
                item("notify") {
                    PillChip(
                        text = "通知",
                        selected = notifyActive,
                        leadingSymbol = MiuixIcons.Symbol.Alarm,
                        trailingBadge = notifyBadge,
                        onClick = { onOpenImport(ImportSheetTab.AUTO) },
                    )
                }
            }
        }

        if (state.clipboardCandidates.isNotEmpty()) {
            item(key = "clipboard-banner") {
                val first = state.clipboardCandidates.first()
                val titleCode = if (state.clipboardCandidates.size > 1) {
                    "${first.code} 等 ${state.clipboardCandidates.size} 个取件码"
                } else {
                    first.code
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.defaultColors(
                        color = MiuixTheme.colorScheme.primaryContainer,
                        contentColor = MiuixTheme.colorScheme.onPrimaryContainer,
                    ),
                    insideMargin = PaddingValues(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = "剪贴板识别",
                                style = MiuixTheme.textStyles.footnote2,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.primary,
                            )
                            Text(
                                text = titleCode,
                                style = MiuixTheme.textStyles.headline1,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = first.label.ifBlank { "快递取件" },
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            TextButton(
                                text = "一键导入",
                                onClick = onImportClipboard,
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                minHeight = 34.dp,
                                insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            )
                            IconButton(
                                onClick = onDismissClipboard,
                                minWidth = 34.dp,
                                minHeight = 34.dp,
                            ) {
                                SymbolIcon(
                                    symbol = MiuixIcons.Symbol.Close1,
                                    contentDescription = "忽略",
                                    size = 18.dp,
                                    tint = MiuixTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.pickupCodes.isEmpty()) {
            item(key = "empty-pickup") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(horizontal = 24.dp, vertical = 34.dp),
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
                                symbol = MiuixIcons.Symbol.Coupon,
                                contentDescription = null,
                                size = 28.dp,
                                tint = MiuixTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Text(
                            text = "暂无待取件",
                            style = MiuixTheme.textStyles.title4,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "可手动添加、粘贴短信识别，或开启本地短信/通知自动抓取",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = onOpenAddPickup,
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) {
                            SymbolIcon(
                                symbol = MiuixIcons.Symbol.Add,
                                contentDescription = null,
                                size = 18.dp,
                                tint = MiuixTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "添加取件码",
                                style = MiuixTheme.textStyles.button,
                                color = MiuixTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }
            }
        } else {
            item(key = "pending-bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "待取 ${state.pickupCodes.size} 件",
                        style = MiuixTheme.textStyles.subtitle,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onMarkAllPicked)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SymbolIcon(
                            symbol = MiuixIcons.Symbol.CheckmarkWithCircleBottom,
                            contentDescription = null,
                            size = 16.dp,
                            tint = MiuixTheme.colorScheme.primary,
                        )
                        Text(
                            text = "全部标为已取",
                            style = MiuixTheme.textStyles.footnote1,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
            }

            items(groupedCodes, key = { (label, _) -> "group:$label" }) { (label, items) ->
                val expanded = label in state.expandedGroupLabels
                PickupGroupCard(
                    label = label,
                    items = items,
                    expanded = expanded,
                    onToggleExpand = { onToggleGroup(label) },
                    onCopy = onCopyPickup,
                    onEdit = onEditPickup,
                    onDelete = onDeletePickup,
                    onMarkPicked = onMarkPicked,
                )
            }
        }

        if (state.pickedHistory.isNotEmpty()) {
            item(key = "history-section") {
                PickedHistoryCard(
                    history = state.pickedHistory,
                    expanded = historyExpanded,
                    onToggleExpand = { historyExpanded = !historyExpanded },
                    onRestore = onRestoreHistory,
                    onClear = onClearHistory,
                )
            }
        }
    }
}

@Composable
private fun PickupGroupCard(
    label: String,
    items: List<PickupCodeItem>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onCopy: (String) -> Unit,
    onEdit: (PickupCodeItem) -> Unit,
    onDelete: (String) -> Unit,
    onMarkPicked: (String) -> Unit,
) {
    val isStack = items.size > 1
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        label = "stackChevron",
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isStack) Modifier.clickable(onClick = onToggleExpand) else Modifier)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MiuixTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                SymbolIcon(
                    symbol = MiuixIcons.Symbol.FilePackage,
                    contentDescription = null,
                    size = 16.dp,
                    tint = MiuixTheme.colorScheme.onPrimaryContainer,
                )
            }
            Text(
                text = label.ifBlank { "无备注" },
                style = MiuixTheme.textStyles.headline2,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MiuixTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "${items.size} 件",
                    style = MiuixTheme.textStyles.footnote2,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSecondaryContainer,
                )
            }
            if (isStack) {
                SymbolIcon(
                    symbol = MiuixIcons.Symbol.ChevronForward,
                    contentDescription = if (expanded) "收起" else "展开",
                    size = 16.dp,
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    modifier = Modifier.rotate(chevronRotation),
                )
            }
        }

        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

        PickupItemBlock(
            item = items.first(),
            onCopy = { onCopy(items.first().code) },
            onEdit = { onEdit(items.first()) },
            onDelete = { onDelete(items.first().id) },
            onMarkPicked = { onMarkPicked(items.first().id) },
        )

        if (isStack) {
            val remaining = items.drop(1)
            AnimatedVisibility(
                visible = !expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggleExpand)
                        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    remaining.take(3).forEachIndexed { idx, peekItem ->
                        val inset = (idx * 4).dp
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = inset)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.primary),
                                )
                                Text(
                                    text = peekItem.code,
                                    style = MiuixTheme.textStyles.body2,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = listOf(sourceDisplayLabel(peekItem.source), formatMonthDay(peekItem.createdAt))
                                    .filter { it.isNotEmpty() }
                                    .joinToString(" · "),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                    if (remaining.size > 3) {
                        Text(
                            text = "还有 ${remaining.size - 3} 件，点击展开全部",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    remaining.forEach { subItem ->
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        PickupItemBlock(
                            item = subItem,
                            onCopy = { onCopy(subItem.code) },
                            onEdit = { onEdit(subItem) },
                            onDelete = { onDelete(subItem.id) },
                            onMarkPicked = { onMarkPicked(subItem.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickupItemBlock(
    item: PickupCodeItem,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMarkPicked: () -> Unit,
) {
    val sourceText = sourceDisplayLabel(item.source)
    val dateText = formatMonthDay(item.createdAt)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.code,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    letterSpacing = 0.5.sp,
                    color = MiuixTheme.colorScheme.onSurfaceContainer,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (sourceText.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MiuixTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = sourceText,
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    if (dateText.isNotEmpty()) {
                        Text(
                            text = dateText,
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
            IconButton(
                onClick = onCopy,
                backgroundColor = MiuixTheme.colorScheme.surfaceContainerHigh,
                cornerRadius = 12.dp,
            ) {
                SymbolIcon(
                    symbol = MiuixIcons.Symbol.Copy,
                    contentDescription = "复制取件码 ${item.code}",
                    size = 18.dp,
                    tint = MiuixTheme.colorScheme.onSurfaceContainer,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onEdit)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SymbolIcon(
                        symbol = MiuixIcons.Symbol.Edit,
                        contentDescription = null,
                        size = 15.dp,
                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    )
                    Text(
                        text = "编辑",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDelete)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SymbolIcon(
                        symbol = MiuixIcons.Symbol.Delete,
                        contentDescription = null,
                        size = 15.dp,
                        tint = MiuixTheme.colorScheme.error,
                    )
                    Text(
                        text = "删除",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.error,
                    )
                }
            }

            Button(
                onClick = onMarkPicked,
                colors = ButtonDefaults.buttonColorsPrimary(),
                cornerRadius = 12.dp,
                minHeight = 36.dp,
                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
            ) {
                SymbolIcon(
                    symbol = MiuixIcons.Symbol.CheckmarkWithCircleBottom,
                    contentDescription = null,
                    size = 16.dp,
                    tint = MiuixTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "已取件",
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun PickedHistoryCard(
    history: List<PickedHistoryItem>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onRestore: (String) -> Unit,
    onClear: () -> Unit,
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        label = "historyChevron",
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "已取件记录 (${history.size})",
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            SymbolIcon(
                symbol = MiuixIcons.Symbol.ChevronForward,
                contentDescription = null,
                size = 16.dp,
                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                modifier = Modifier.rotate(rotation),
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        text = "清空记录",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.error,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClear)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }

                history.forEachIndexed { idx, entry ->
                    if (idx > 0) {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    }
                    val reasonText = if (entry.reason == "auto_signed") "签收自动核销" else "已取件"
                    val timeText = formatShortTime(entry.handledAt)
                    val subtitle = listOf(entry.label.ifBlank { "快递取件" }, reasonText, timeText)
                        .filter { it.isNotEmpty() }
                        .joinToString(" · ")

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = entry.code,
                                style = MiuixTheme.textStyles.body2,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = subtitle,
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                                .clickable { onRestore(entry.id) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SymbolIcon(
                                symbol = MiuixIcons.Symbol.Undo,
                                contentDescription = null,
                                size = 14.dp,
                                tint = MiuixTheme.colorScheme.primary,
                            )
                            Text(
                                text = "恢复",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}
