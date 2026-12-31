package com.express.pickup.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.express.pickup.core.AppTab
import com.express.pickup.core.PlatformGroup
import com.express.pickup.ui.components.SymbolIcon
import com.express.pickup.ui.screens.ExclusiveScreen
import com.express.pickup.ui.screens.PickupScreen
import com.express.pickup.ui.sheets.DeletePickupDialog
import com.express.pickup.ui.sheets.ExclusiveEditorSheet
import com.express.pickup.ui.sheets.ExclusiveReorderDialog
import com.express.pickup.ui.sheets.FullscreenBarcodeDialog
import com.express.pickup.ui.sheets.IllustrationSheet
import com.express.pickup.ui.sheets.ImportSheet
import com.express.pickup.ui.sheets.OutboundHelpDialog
import com.express.pickup.ui.sheets.PickupEditorDialog
import com.express.pickup.ui.sheets.PlatformLauncherSheet
import com.express.pickup.ui.theme.YiqujianTheme
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Coupon
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.Photos
import top.yukonga.miuix.kmp.icon.symbol.Scan
import top.yukonga.miuix.kmp.symbol.toImageVector

@Composable
fun YiqujianApp(
    viewModel: AppViewModel,
    onPickBarcodeImage: () -> Unit,
    onPickIllustrationImage: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = if (state.activeTab == AppTab.EXCLUSIVE) 0 else 1,
        pageCount = { 2 },
    )

    val scanIcon = remember { MiuixIcons.Symbol.Scan.toImageVector() }
    val couponIcon = remember { MiuixIcons.Symbol.Coupon.toImageVector() }

    LaunchedEffect(Unit) {
        viewModel.toasts.collect { message ->
            launch {
                snackbarHostState.showSnackbar(
                    message = message,
                    duration = SnackbarDuration.Custom(2400L),
                )
            }
        }
    }

    LaunchedEffect(state.activeTab) {
        val target = if (state.activeTab == AppTab.EXCLUSIVE) 0 else 1
        if (pagerState.currentPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        val tab = if (pagerState.currentPage == 0) AppTab.EXCLUSIVE else AppTab.PICKUP
        if (state.activeTab != tab) {
            viewModel.switchTab(tab)
        }
    }

    val interceptBack = state.showFullscreenBarcode ||
        state.showPlatformSheet ||
        state.showExclusiveEditor ||
        state.showExclusiveReorderDialog ||
        state.showPickupEditor ||
        state.deletingPickupId != null ||
        state.showImportSheet ||
        state.showIllustrationSheet ||
        state.showHelpDialog ||
        state.activeTab == AppTab.PICKUP

    BackHandler(enabled = interceptBack) {
        viewModel.handleBackPress()
    }

    YiqujianTheme {
        Scaffold(
            topBar = {
                val isExclusive = state.activeTab == AppTab.EXCLUSIVE
                SmallTopAppBar(
                    title = if (isExclusive) "我的专属码" else "我的取件码",
                    navigationIcon = {
                        IconButton(
                            onClick = { viewModel.setShowPlatformSheet(true) },
                            modifier = Modifier.padding(start = 8.dp),
                        ) {
                            SymbolIcon(
                                symbol = MiuixIcons.Symbol.GridView,
                                contentDescription = if (isExclusive) "平台身份码" else "平台实时取件",
                                size = 22.dp,
                            )
                        }
                    },
                    actions = {
                        if (isExclusive) {
                            IconButton(
                                onClick = { viewModel.setShowIllustrationSheet(true) },
                                modifier = Modifier.padding(end = 8.dp),
                            ) {
                                SymbolIcon(
                                    symbol = MiuixIcons.Symbol.Photos,
                                    contentDescription = "自定义顶部插图",
                                    size = 22.dp,
                                )
                            }
                        } else {
                            IconButton(
                                onClick = { viewModel.openPickupEditor(null) },
                                modifier = Modifier.padding(end = 8.dp),
                            ) {
                                SymbolIcon(
                                    symbol = MiuixIcons.Symbol.Add,
                                    contentDescription = "添加取件码",
                                    size = 22.dp,
                                )
                            }
                        }
                    },
                )
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.EXCLUSIVE,
                        onClick = {
                            viewModel.switchTab(AppTab.EXCLUSIVE)
                            coroutineScope.launch { pagerState.animateScrollToPage(0) }
                        },
                        icon = scanIcon,
                        label = "专属码",
                    )
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.PICKUP,
                        onClick = {
                            viewModel.switchTab(AppTab.PICKUP)
                            coroutineScope.launch { pagerState.animateScrollToPage(1) }
                        },
                        icon = couponIcon,
                        label = "取件码",
                        badge = if (state.pickupCodes.isNotEmpty()) {
                            {
                                val text = if (state.pickupCodes.size > 99) "99+" else state.pickupCodes.size.toString()
                                Badge { Text(text) }
                            }
                        } else {
                            null
                        },
                    )
                }
            },
            snackbarHost = { SnackbarHost(state = snackbarHostState) },
        ) { contentPadding ->
            Box(modifier = Modifier.fillMaxSize()) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    if (page == 0) {
                        ExclusiveScreen(
                            state = state,
                            contentPadding = contentPadding,
                            onSelectExclusive = viewModel::selectExclusive,
                            onStepExclusive = viewModel::stepActiveExclusive,
                            onOpenEditor = viewModel::openExclusiveEditor,
                            onOpenReorder = { viewModel.setShowExclusiveReorderDialog(true) },
                            onOpenFullscreen = { viewModel.setShowFullscreenBarcode(true) },
                            onOpenHelp = { viewModel.setShowHelpDialog(true) },
                        )
                    } else {
                        PickupScreen(
                            state = state,
                            contentPadding = contentPadding,
                            onOpenImport = { tab -> viewModel.openImportSheet(tab) },
                            onQuickSmsClick = {
                                if (state.autoStatus.hasSmsPermission) {
                                    viewModel.triggerSmsScan(silent = false)
                                } else {
                                    viewModel.openImportSheet(ImportSheetTab.AUTO)
                                }
                            },
                            onOpenAddPickup = { viewModel.openPickupEditor(null) },
                            onEditPickup = viewModel::openPickupEditor,
                            onCopyPickup = viewModel::copyPickupCode,
                            onMarkPicked = viewModel::markCodePicked,
                            onMarkAllPicked = viewModel::markAllPicked,
                            onDeletePickup = viewModel::requestDeletePickup,
                            onToggleGroup = viewModel::toggleGroupExpanded,
                            onImportClipboard = viewModel::importClipboardBanner,
                            onDismissClipboard = viewModel::dismissClipboardBanner,
                            onRestoreHistory = viewModel::restoreFromHistory,
                            onClearHistory = viewModel::clearHistory,
                        )
                    }
                }
            }

            ExclusiveEditorSheet(
                show = state.showExclusiveEditor,
                editingItem = state.editingExclusive,
                draftImagePath = state.draftBarcodeImagePath,
                onPickBarcodeImage = onPickBarcodeImage,
                onClearBarcodeImage = viewModel::clearDraftBarcodeImage,
                onSave = viewModel::saveExclusive,
                onDelete = viewModel::deleteEditingExclusive,
                onDismiss = viewModel::closeExclusiveEditor,
            )

            ExclusiveReorderDialog(
                show = state.showExclusiveReorderDialog,
                items = state.exclusiveCodes,
                displayNames = state.exclusiveDisplayNames,
                onMove = viewModel::moveExclusiveCode,
                onDismiss = { viewModel.setShowExclusiveReorderDialog(false) },
            )

            PickupEditorDialog(
                show = state.showPickupEditor,
                editingItem = state.editingPickup,
                onSave = viewModel::savePickupCode,
                onDismiss = viewModel::closePickupEditor,
            )

            DeletePickupDialog(
                show = state.deletingPickupId != null,
                onConfirm = viewModel::confirmDeletePickup,
                onDismiss = viewModel::cancelDeletePickup,
            )

            OutboundHelpDialog(
                show = state.showHelpDialog,
                onDismiss = { viewModel.setShowHelpDialog(false) },
            )

            ImportSheet(
                show = state.showImportSheet,
                activeTab = state.importSheetTab,
                rawText = state.importRawText,
                previewItems = state.importPreviewItems,
                skippedSignedCount = state.importSkippedSignedCount,
                autoStatus = state.autoStatus,
                smsScanBusy = state.smsScanBusy,
                smsLastResultText = state.smsLastResultText,
                onSelectTab = viewModel::selectImportSheetTab,
                onUpdateRawText = viewModel::updateImportRawText,
                onReadClipboard = viewModel::readClipboardExplicit,
                onTogglePreviewSelection = viewModel::togglePreviewSelection,
                onUpdatePreviewLabel = viewModel::updatePreviewLabel,
                onConfirmImport = viewModel::confirmImportSelected,
                onSetSmsDays = viewModel::setSmsScanDays,
                onSetSmsAutoSync = viewModel::setSmsAutoSync,
                onTriggerSmsScan = { viewModel.triggerSmsScan(silent = false) },
                onSetSmsIgnoreNow = viewModel::setSmsIgnoreBeforeNow,
                onClearSmsIgnore = viewModel::clearSmsIgnoreBefore,
                onSetNotifyEnabled = viewModel::setNotifyCaptureEnabled,
                onSyncNotificationsNow = viewModel::syncNotificationsNow,
                onOpenNotifySettings = viewModel::openNotificationSettings,
                onOpenAppSettings = viewModel::openAppSettings,
                onDismiss = viewModel::closeImportSheet,
            )

            PlatformLauncherSheet(
                show = state.showPlatformSheet,
                group = if (state.activeTab == AppTab.EXCLUSIVE) {
                    PlatformGroup.IDENTITY
                } else {
                    PlatformGroup.PICKUP
                },
                orderState = state.platformOrder,
                onSelectEntry = viewModel::openPlatformEntry,
                onMoveEntry = viewModel::movePlatformEntry,
                onDismiss = { viewModel.setShowPlatformSheet(false) },
            )

            IllustrationSheet(
                show = state.showIllustrationSheet,
                settings = state.illustrationSettings,
                onSetEnabled = viewModel::setIllustrationEnabled,
                onChooseImage = onPickIllustrationImage,
                onResetDefault = viewModel::resetIllustration,
                onDismiss = { viewModel.setShowIllustrationSheet(false) },
            )
        }

        val activeExclusive = state.activeExclusive
        if (state.showFullscreenBarcode && activeExclusive != null) {
            FullscreenBarcodeDialog(
                item = activeExclusive,
                onCopy = viewModel::copyActiveExclusive,
                onDismiss = { viewModel.setShowFullscreenBarcode(false) },
            )
        }
    }
}
