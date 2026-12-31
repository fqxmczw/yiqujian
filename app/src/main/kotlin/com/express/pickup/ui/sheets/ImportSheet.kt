package com.express.pickup.ui.sheets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.express.pickup.core.AutoImportStatus
import com.express.pickup.core.ImportPreviewItem
import com.express.pickup.ui.ImportSheetTab
import com.express.pickup.ui.components.PillChip
import com.express.pickup.ui.components.StatusPill
import com.express.pickup.ui.components.SymbolIcon
import com.express.pickup.ui.components.formatShortTime
import kotlinx.coroutines.flow.distinctUntilChanged
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Alarm
import top.yukonga.miuix.kmp.icon.symbol.CheckmarkWithCircleBottom
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Lock
import top.yukonga.miuix.kmp.icon.symbol.Messages
import top.yukonga.miuix.kmp.icon.symbol.Paste
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val SMS_DAY_OPTIONS = listOf(1 to "今天", 3 to "近3天", 7 to "近7天", 14 to "近14天")

@Composable
fun ImportSheet(
    show: Boolean,
    activeTab: ImportSheetTab,
    rawText: String,
    previewItems: List<ImportPreviewItem>,
    skippedSignedCount: Int,
    autoStatus: AutoImportStatus,
    smsScanBusy: Boolean,
    smsLastResultText: String,
    onSelectTab: (ImportSheetTab) -> Unit,
    onUpdateRawText: (String) -> Unit,
    onReadClipboard: () -> Unit,
    onTogglePreviewSelection: (Int, Boolean) -> Unit,
    onUpdatePreviewLabel: (Int, String) -> Unit,
    onConfirmImport: () -> Unit,
    onSetSmsDays: (Int) -> Unit,
    onSetSmsAutoSync: (Boolean) -> Unit,
    onTriggerSmsScan: () -> Unit,
    onSetSmsIgnoreNow: () -> Unit,
    onClearSmsIgnore: () -> Unit,
    onSetNotifyEnabled: (Boolean) -> Unit,
    onSyncNotificationsNow: () -> Unit,
    onOpenNotifySettings: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    OverlayBottomSheet(
        show = show,
        title = "导入取件码",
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
                .heightIn(max = 580.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TabRow(
                tabs = listOf("粘贴消息", "短信与通知"),
                selectedTabIndex = if (activeTab == ImportSheetTab.PASTE) 0 else 1,
                onTabSelected = { idx ->
                    onSelectTab(if (idx == 0) ImportSheetTab.PASTE else ImportSheetTab.AUTO)
                },
                modifier = Modifier.fillMaxWidth(),
            )

            if (activeTab == ImportSheetTab.PASTE) {
                PasteImportPanel(
                    rawText = rawText,
                    previewItems = previewItems,
                    skippedSignedCount = skippedSignedCount,
                    onUpdateRawText = onUpdateRawText,
                    onReadClipboard = onReadClipboard,
                    onTogglePreviewSelection = onTogglePreviewSelection,
                    onUpdatePreviewLabel = onUpdatePreviewLabel,
                    onConfirmImport = onConfirmImport,
                )
            } else {
                AutoImportPanel(
                    autoStatus = autoStatus,
                    smsScanBusy = smsScanBusy,
                    smsLastResultText = smsLastResultText,
                    onSetSmsDays = onSetSmsDays,
                    onSetSmsAutoSync = onSetSmsAutoSync,
                    onTriggerSmsScan = onTriggerSmsScan,
                    onSetSmsIgnoreNow = onSetSmsIgnoreNow,
                    onClearSmsIgnore = onClearSmsIgnore,
                    onSetNotifyEnabled = onSetNotifyEnabled,
                    onSyncNotificationsNow = onSyncNotificationsNow,
                    onOpenNotifySettings = onOpenNotifySettings,
                    onOpenAppSettings = onOpenAppSettings,
                )
            }
        }
    }
}

@Composable
private fun PasteImportPanel(
    rawText: String,
    previewItems: List<ImportPreviewItem>,
    skippedSignedCount: Int,
    onUpdateRawText: (String) -> Unit,
    onReadClipboard: () -> Unit,
    onTogglePreviewSelection: (Int, Boolean) -> Unit,
    onUpdatePreviewLabel: (Int, String) -> Unit,
    onConfirmImport: () -> Unit,
) {
    val textState = rememberTextFieldState(initialText = rawText)

    LaunchedEffect(rawText) {
        if (textState.text.toString() != rawText) {
            textState.setTextAndPlaceCursorAtEnd(rawText)
        }
    }
    LaunchedEffect(textState) {
        snapshotFlow { textState.text.toString() }
            .distinctUntilChanged()
            .collect { current ->
                if (current != rawText) onUpdateRawText(current)
            }
    }

    TextField(
        state = textState,
        label = "粘贴一条或多条快递消息",
        useLabelAsPlaceholder = true,
        lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 3, maxHeightInLines = 6),
        modifier = Modifier.fillMaxWidth(),
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onReadClipboard,
                minHeight = 36.dp,
                insideMargin = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
            ) {
                SymbolIcon(
                    symbol = MiuixIcons.Symbol.Paste,
                    contentDescription = null,
                    size = 16.dp,
                    tint = MiuixTheme.colorScheme.onSecondaryVariant,
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "读取剪贴板",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSecondaryVariant,
                )
            }
            if (rawText.isNotEmpty()) {
                Text(
                    text = "清空",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onUpdateRawText("") }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }
    }

    val selectedCount = previewItems.count { it.selected && !it.duplicate }
    val freshCount = previewItems.count { !it.duplicate }
    val summaryText = when {
        rawText.isBlank() -> ""
        previewItems.isEmpty() -> if (skippedSignedCount > 0) {
            "已过滤 $skippedSignedCount 条已签收/已取件消息"
        } else {
            "未识别到取件码"
        }
        else -> {
            val signedHint = if (skippedSignedCount > 0) "，略过 $skippedSignedCount 条已签收" else ""
            when {
                selectedCount > 0 -> "已识别 ${previewItems.size} 条，$selectedCount 条待导入$signedHint"
                freshCount > 0 -> "已识别 ${previewItems.size} 条（曾已取件，可手动勾选）$signedHint"
                else -> "已识别 ${previewItems.size} 条（均已保存）$signedHint"
            }
        }
    }
    if (summaryText.isNotEmpty()) {
        Text(
            text = summaryText,
            style = MiuixTheme.textStyles.footnote1,
            color = if (selectedCount > 0) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }

    if (previewItems.isNotEmpty()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(vertical = 4.dp),
        ) {
            previewItems.forEachIndexed { idx, item ->
                if (idx > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 12.dp))
                ImportPreviewRow(
                    item = item,
                    onToggle = { checked -> onTogglePreviewSelection(idx, checked) },
                    onLabelChange = { label -> onUpdatePreviewLabel(idx, label) },
                )
            }
        }
    }

    Button(
        onClick = onConfirmImport,
        enabled = selectedCount > 0,
        colors = ButtonDefaults.buttonColorsPrimary(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        SymbolIcon(
            symbol = MiuixIcons.Symbol.CheckmarkWithCircleBottom,
            contentDescription = null,
            size = 18.dp,
            tint = if (selectedCount > 0) {
                MiuixTheme.colorScheme.onPrimary
            } else {
                MiuixTheme.colorScheme.disabledOnPrimaryButton
            },
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (selectedCount > 0) "导入 $selectedCount 个取件码" else "导入取件码",
            style = MiuixTheme.textStyles.button,
            color = if (selectedCount > 0) {
                MiuixTheme.colorScheme.onPrimary
            } else {
                MiuixTheme.colorScheme.disabledOnPrimaryButton
            },
        )
    }
}

@Suppress("DEPRECATION")
@Composable
private fun ImportPreviewRow(
    item: ImportPreviewItem,
    onToggle: (Boolean) -> Unit,
    onLabelChange: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Checkbox(
            checked = item.selected && !item.duplicate,
            onCheckedChange = if (item.duplicate) null else onToggle,
            enabled = !item.duplicate,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = item.code,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    style = MiuixTheme.textStyles.body1,
                )
                if (item.duplicate) {
                    StatusPill(text = "已保存", active = false)
                } else if (item.previouslyHandled) {
                    StatusPill(text = "已取过", active = false, warn = true)
                }
            }
            TextField(
                value = item.label,
                onValueChange = onLabelChange,
                label = "驿站或快递备注",
                useLabelAsPlaceholder = true,
                singleLine = true,
                enabled = !item.duplicate,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AutoImportPanel(
    autoStatus: AutoImportStatus,
    smsScanBusy: Boolean,
    smsLastResultText: String,
    onSetSmsDays: (Int) -> Unit,
    onSetSmsAutoSync: (Boolean) -> Unit,
    onTriggerSmsScan: () -> Unit,
    onSetSmsIgnoreNow: () -> Unit,
    onClearSmsIgnore: () -> Unit,
    onSetNotifyEnabled: (Boolean) -> Unit,
    onSyncNotificationsNow: () -> Unit,
    onOpenNotifySettings: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    var oemGuideExpanded by remember { mutableStateOf(false) }

    val smsReady = autoStatus.hasSmsPermission
    val notifyGranted = autoStatus.hasNotificationAccess
    val notifyEnabled = notifyGranted && autoStatus.notifyEnabled
    val notifyConnected = notifyEnabled && autoStatus.isNotifyConnected
    val daysLabel = if (autoStatus.smsScanDays == 1) "今天" else "近 ${autoStatus.smsScanDays} 天"

    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SymbolIcon(
                    symbol = MiuixIcons.Symbol.Messages,
                    contentDescription = null,
                    size = 18.dp,
                    tint = MiuixTheme.colorScheme.primary,
                )
                Text(
                    text = "短信扫描",
                    style = MiuixTheme.textStyles.headline2,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            StatusPill(text = if (smsReady) "已授权" else "未授权", active = smsReady)
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SMS_DAY_OPTIONS.forEach { (days, label) ->
                PillChip(
                    text = label,
                    selected = autoStatus.smsScanDays == days,
                    onClick = { onSetSmsDays(days) },
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        SwitchPreference(
            checked = autoStatus.smsAutoSync,
            onCheckedChange = onSetSmsAutoSync,
            title = "打开应用时自动扫描新短信",
            insideMargin = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(
                text = when {
                    smsScanBusy -> "正在扫描短信…"
                    smsReady -> "立即扫描${daysLabel}短信"
                    else -> "授权并扫描短信"
                },
                onClick = onTriggerSmsScan,
                enabled = !smsScanBusy,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                minHeight = 40.dp,
                insideMargin = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                modifier = Modifier.weight(1.2f),
            )
            TextButton(
                text = "只认此后新短信",
                onClick = onSetSmsIgnoreNow,
                minHeight = 40.dp,
                insideMargin = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                modifier = Modifier.weight(1f),
            )
        }

        if (autoStatus.smsIgnoreBeforeTs > 0L) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "仅扫描 ${formatShortTime(autoStatus.smsIgnoreBeforeTs)} 后的新短信",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "重置",
                    style = MiuixTheme.textStyles.footnote2,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable(onClick = onClearSmsIgnore)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }

        if (smsLastResultText.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = smsLastResultText,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SymbolIcon(
                    symbol = MiuixIcons.Symbol.Alarm,
                    contentDescription = null,
                    size = 18.dp,
                    tint = MiuixTheme.colorScheme.primary,
                )
                Text(
                    text = "通知导入",
                    style = MiuixTheme.textStyles.headline2,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            StatusPill(
                text = when {
                    notifyConnected -> "监听中"
                    notifyEnabled -> "待连接"
                    notifyGranted -> "已暂停"
                    else -> "未开启"
                },
                active = notifyConnected,
                warn = notifyGranted && !notifyConnected,
            )
        }

        Spacer(Modifier.height(6.dp))
        SwitchPreference(
            checked = autoStatus.notifyEnabled,
            onCheckedChange = onSetNotifyEnabled,
            enabled = notifyGranted,
            title = "收到取件通知自动入库",
            insideMargin = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (notifyGranted) {
                TextButton(
                    text = if (notifyConnected) "同步通知栏" else "唤醒并同步",
                    onClick = onSyncNotificationsNow,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    minHeight = 40.dp,
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                    modifier = Modifier.weight(1.1f),
                )
                TextButton(
                    text = "管理权限",
                    onClick = onOpenNotifySettings,
                    minHeight = 40.dp,
                    insideMargin = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                    modifier = Modifier.weight(0.9f),
                )
                TextButton(
                    text = "应用信息",
                    onClick = onOpenAppSettings,
                    minHeight = 40.dp,
                    insideMargin = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                    modifier = Modifier.weight(0.9f),
                )
            } else {
                TextButton(
                    text = "去开启通知使用权",
                    onClick = onOpenNotifySettings,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    minHeight = 40.dp,
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                    modifier = Modifier.weight(1.2f),
                )
                TextButton(
                    text = "打开应用信息",
                    onClick = onOpenAppSettings,
                    minHeight = 40.dp,
                    insideMargin = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (notifyGranted && autoStatus.notifyCapturedCount > 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "已捕获 ${autoStatus.notifyCapturedCount} 条通知",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { oemGuideExpanded = !oemGuideExpanded }
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "首次开启通知使用权步骤",
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            SymbolIcon(
                symbol = MiuixIcons.Symbol.ChevronForward,
                contentDescription = null,
                size = 15.dp,
                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
            )
        }

        AnimatedVisibility(visible = oemGuideExpanded) {
            Column(
                modifier = Modifier.padding(bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "1. 部分安卓 13 及以上机型若无法直接勾选，先点上方「打开应用信息」→ 右上角 ⋮（或底部更多）→ 开启「允许受限制的设置」。",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Text(
                    text = "2. 返回点「去开启通知使用权」→ 打开「易取件」；如系统提示允许读取通知类短信或后台运行，按提示放行即可。",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Text(
                    text = "3. 在微信「设置 → 消息通知」确认开启「通知显示消息详情」，且易递通等服务号未设为免打扰。",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Text(
                    text = "4. ColorOS / 一加 / OPPO 机型建议在「应用信息 → 耗电管理」开启「允许完全后台行为 / 允许自启动」；覆盖升级后若显示「待连接」，点上方「唤醒并同步」或重新开关一次通知使用权即可。",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SymbolIcon(
            symbol = MiuixIcons.Symbol.Lock,
            contentDescription = null,
            size = 14.dp,
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = "零联网权限 · 取件信息仅保存在本机",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}
