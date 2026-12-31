package com.express.pickup.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.express.pickup.PickupMessageStore
import com.express.pickup.PickupNotificationService
import com.express.pickup.core.AppTab
import com.express.pickup.core.AutoImportStatus
import com.express.pickup.core.Code128Encoder
import com.express.pickup.core.ExclusiveCodeItem
import com.express.pickup.core.IllustrationSettings
import com.express.pickup.core.ImportPreviewItem
import com.express.pickup.core.ParsedArrival
import com.express.pickup.core.PickedHistoryItem
import com.express.pickup.core.PickupCodeItem
import com.express.pickup.core.PickupParser
import com.express.pickup.core.PickupStateEngine
import com.express.pickup.core.PickupStateEngine.PickupState
import com.express.pickup.core.PlatformCatalog
import com.express.pickup.core.PlatformEntry
import com.express.pickup.core.PlatformGroup
import com.express.pickup.core.PlatformOrderState
import com.express.pickup.core.RawMessageRecord
import com.express.pickup.data.AppRepository
import com.express.pickup.data.BarcodeImageCropper
import com.express.pickup.data.PlatformLauncher
import com.express.pickup.data.SmsScanner
import com.express.pickup.ui.components.formatShortTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ImportSheetTab {
    PASTE,
    AUTO,
}

data class AppUiState(
    val activeTab: AppTab = AppTab.EXCLUSIVE,
    val exclusiveCodes: List<ExclusiveCodeItem> = emptyList(),
    val activeExclusiveId: String = "",
    val illustrationSettings: IllustrationSettings = IllustrationSettings(),
    val pickupCodes: List<PickupCodeItem> = emptyList(),
    val pickedHistory: List<PickedHistoryItem> = emptyList(),
    val handledMap: Map<String, Long> = emptyMap(),
    val expandedGroupLabels: Set<String> = emptySet(),
    val clipboardCandidates: List<ParsedArrival> = emptyList(),
    val platformOrder: PlatformOrderState = PlatformOrderState(),
    val autoStatus: AutoImportStatus = AutoImportStatus(),
    val smsScanBusy: Boolean = false,
    val smsLastResultText: String = "",
    // Sheets & Dialogs
    val showFullscreenBarcode: Boolean = false,
    val showHelpDialog: Boolean = false,
    val showIllustrationSheet: Boolean = false,
    val showPlatformSheet: Boolean = false,
    val showExclusiveReorderDialog: Boolean = false,
    val editingExclusive: ExclusiveCodeItem? = null,
    val showExclusiveEditor: Boolean = false,
    val draftBarcodeImagePath: String = "",
    val editingPickup: PickupCodeItem? = null,
    val showPickupEditor: Boolean = false,
    val deletingPickupId: String? = null,
    val showImportSheet: Boolean = false,
    val importSheetTab: ImportSheetTab = ImportSheetTab.PASTE,
    val importRawText: String = "",
    val importPreviewItems: List<ImportPreviewItem> = emptyList(),
    val importSkippedSignedCount: Int = 0,
) {
    val activeExclusive: ExclusiveCodeItem?
        get() = exclusiveCodes.find { it.id == activeExclusiveId } ?: exclusiveCodes.firstOrNull()

    val exclusiveDisplayNames: Map<String, String>
        get() = PickupStateEngine.buildExclusiveDisplayNames(exclusiveCodes)
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val repo = AppRepository(appContext)

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()

    private val _requestSmsPermission = MutableSharedFlow<Int>(extraBufferCapacity = 2)
    val requestSmsPermission: SharedFlow<Int> = _requestSmsPermission.asSharedFlow()

    private var lastClipboardRaw: String = ""
    private var lastDismissedClipboardRaw: String = ""
    private var lastAutoSmsRunMs: Long = 0L

    init {
        refreshAutoImportStatus()
        drainPendingMessages()
    }

    private fun loadInitialState(): AppUiState {
        val exclusives = repo.loadExclusiveCodes()
        return AppUiState(
            exclusiveCodes = exclusives,
            activeExclusiveId = exclusives.firstOrNull()?.id.orEmpty(),
            illustrationSettings = repo.loadIllustrationSettings(),
            pickupCodes = repo.loadPickupCodes(),
            pickedHistory = repo.loadPickedHistory(),
            handledMap = repo.loadHandledMap(),
            platformOrder = repo.loadPlatformOrder(),
        )
    }

    private fun emitToast(message: String) {
        _toasts.tryEmit(message)
    }

    private fun currentPickupState(): PickupState {
        val s = _uiState.value
        return PickupState(s.pickupCodes, s.pickedHistory, s.handledMap)
    }

    private fun commitPickupState(next: PickupState) {
        repo.savePickupCodes(next.codes)
        repo.savePickedHistory(next.history)
        repo.saveHandledMap(next.handledMap)
        _uiState.update { state ->
            val filteredClipboard = state.clipboardCandidates.filter { item ->
                !PickupStateEngine.hasSavedCode(next.codes, item.code) &&
                    !PickupStateEngine.isBlockedByHandled(next.handledMap, item.code, item.timestamp, "clipboard")
            }
            state.copy(
                pickupCodes = next.codes,
                pickedHistory = next.history,
                handledMap = next.handledMap,
                clipboardCandidates = filteredClipboard,
            )
        }
    }

    fun switchTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab, showPlatformSheet = false) }
    }

    fun handleBackPress(): Boolean {
        val s = _uiState.value
        return when {
            s.showFullscreenBarcode -> {
                _uiState.update { it.copy(showFullscreenBarcode = false) }
                true
            }
            s.showPlatformSheet -> {
                _uiState.update { it.copy(showPlatformSheet = false) }
                true
            }
            s.showExclusiveEditor -> {
                closeExclusiveEditor()
                true
            }
            s.showExclusiveReorderDialog -> {
                _uiState.update { it.copy(showExclusiveReorderDialog = false) }
                true
            }
            s.showPickupEditor -> {
                _uiState.update { it.copy(showPickupEditor = false, editingPickup = null) }
                true
            }
            s.deletingPickupId != null -> {
                _uiState.update { it.copy(deletingPickupId = null) }
                true
            }
            s.showImportSheet -> {
                _uiState.update { it.copy(showImportSheet = false) }
                true
            }
            s.showIllustrationSheet -> {
                _uiState.update { it.copy(showIllustrationSheet = false) }
                true
            }
            s.showHelpDialog -> {
                _uiState.update { it.copy(showHelpDialog = false) }
                true
            }
            s.activeTab == AppTab.PICKUP -> {
                _uiState.update { it.copy(activeTab = AppTab.EXCLUSIVE) }
                true
            }
            else -> false
        }
    }

    // region Exclusive Codes

    fun selectExclusive(id: String) {
        _uiState.update { it.copy(activeExclusiveId = id) }
    }

    fun stepActiveExclusive(delta: Int) {
        val list = _uiState.value.exclusiveCodes
        if (list.size <= 1) return
        val currentIdx = list.indexOfFirst { it.id == _uiState.value.activeExclusiveId }.coerceAtLeast(0)
        val nextIdx = (currentIdx + delta + list.size) % list.size
        _uiState.update { it.copy(activeExclusiveId = list[nextIdx].id) }
    }

    fun openExclusiveEditor(item: ExclusiveCodeItem? = null) {
        _uiState.update {
            it.copy(
                editingExclusive = item,
                draftBarcodeImagePath = item?.imagePath.orEmpty(),
                showExclusiveEditor = true,
            )
        }
    }

    fun closeExclusiveEditor() {
        val s = _uiState.value
        val draft = s.draftBarcodeImagePath
        val original = s.editingExclusive?.imagePath.orEmpty()
        if (draft.isNotBlank() && draft != original) {
            repo.deleteFileQuietly(draft)
        }
        _uiState.update {
            it.copy(
                showExclusiveEditor = false,
                editingExclusive = null,
                draftBarcodeImagePath = "",
            )
        }
    }

    fun importBarcodeScreenshot(uri: Uri) {
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                BarcodeImageCropper.extractAndSaveBarcode(appContext, uri, repo.barcodeDir)
            }
            if (savedPath == null) {
                emitToast("图片解析失败，请重试")
                return@launch
            }
            val oldDraft = _uiState.value.draftBarcodeImagePath
            val original = _uiState.value.editingExclusive?.imagePath.orEmpty()
            if (oldDraft.isNotBlank() && oldDraft != original) {
                repo.deleteFileQuietly(oldDraft)
            }
            _uiState.update { it.copy(draftBarcodeImagePath = savedPath) }
            emitToast("已导入条码图片")
        }
    }

    fun clearDraftBarcodeImage() {
        val oldDraft = _uiState.value.draftBarcodeImagePath
        val original = _uiState.value.editingExclusive?.imagePath.orEmpty()
        if (oldDraft.isNotBlank() && oldDraft != original) {
            repo.deleteFileQuietly(oldDraft)
        }
        _uiState.update { it.copy(draftBarcodeImagePath = "") }
    }

    fun saveExclusive(rawCode: String, rawLabel: String): String? {
        val normalized = Code128Encoder.normalizeExclusiveCode(rawCode)
        val state = _uiState.value
        val editing = state.editingExclusive
        val imagePath = state.draftBarcodeImagePath

        if (normalized.isEmpty()) return "请输入专属码"
        if (imagePath.isBlank() && !Code128Encoder.isValidCode128B(normalized)) {
            return "专属码需为 2–32 位字母、数字或常用符号"
        }
        if (state.exclusiveCodes.any { it.code.equals(normalized, ignoreCase = true) && it.id != editing?.id }) {
            return "这个专属码已经保存过了"
        }

        val label = rawLabel.trim().take(16)
        val updatedList = state.exclusiveCodes.toMutableList()
        val targetId: String
        if (editing != null) {
            val idx = updatedList.indexOfFirst { it.id == editing.id }
            if (idx < 0) return null
            if (editing.imagePath.isNotBlank() && editing.imagePath != imagePath) {
                repo.deleteFileQuietly(editing.imagePath)
            }
            updatedList[idx] = editing.copy(code = normalized, label = label, imagePath = imagePath)
            targetId = editing.id
        } else {
            targetId = PickupStateEngine.newId()
            updatedList.add(
                ExclusiveCodeItem(
                    id = targetId,
                    code = normalized,
                    label = label,
                    imagePath = imagePath,
                    createdAt = System.currentTimeMillis(),
                ),
            )
        }

        val capped = updatedList.take(PickupStateEngine.MAX_EXCLUSIVE_CODES)
        repo.saveExclusiveCodes(capped)
        _uiState.update {
            it.copy(
                exclusiveCodes = capped,
                activeExclusiveId = targetId,
                showExclusiveEditor = false,
                editingExclusive = null,
                draftBarcodeImagePath = "",
            )
        }
        emitToast(if (editing != null) "专属码已更新" else "已添加并切换到新专属码")
        return null
    }

    fun deleteEditingExclusive() {
        val editing = _uiState.value.editingExclusive ?: return
        val draft = _uiState.value.draftBarcodeImagePath
        if (draft.isNotBlank() && draft != editing.imagePath) {
            repo.deleteFileQuietly(draft)
        }
        repo.deleteFileQuietly(editing.imagePath)
        val updated = _uiState.value.exclusiveCodes.filterNot { it.id == editing.id }
        repo.saveExclusiveCodes(updated)
        _uiState.update {
            it.copy(
                exclusiveCodes = updated,
                activeExclusiveId = updated.firstOrNull()?.id.orEmpty(),
                showExclusiveEditor = false,
                editingExclusive = null,
                draftBarcodeImagePath = "",
            )
        }
        emitToast("专属码已删除")
    }

    fun moveExclusiveCode(fromIndex: Int, toIndex: Int) {
        val list = _uiState.value.exclusiveCodes.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        repo.saveExclusiveCodes(list)
        _uiState.update { it.copy(exclusiveCodes = list) }
        emitToast("已调整专属码顺序")
    }

    fun setShowExclusiveReorderDialog(show: Boolean) {
        _uiState.update { it.copy(showExclusiveReorderDialog = show) }
    }

    fun setShowFullscreenBarcode(show: Boolean) {
        if (show && _uiState.value.activeExclusive == null) return
        _uiState.update { it.copy(showFullscreenBarcode = show) }
    }

    fun setShowHelpDialog(show: Boolean) {
        _uiState.update { it.copy(showHelpDialog = show) }
    }

    fun copyActiveExclusive() {
        val active = _uiState.value.activeExclusive ?: return
        if (PlatformLauncher.copyToClipboard(appContext, active.code)) {
            emitToast("专属码 ${active.code} 已复制")
        } else {
            emitToast("请手动复制：${active.code}")
        }
    }

    // endregion

    // region Top Illustration

    fun setShowIllustrationSheet(show: Boolean) {
        _uiState.update { it.copy(showIllustrationSheet = show) }
    }

    fun setIllustrationEnabled(enabled: Boolean) {
        val next = _uiState.value.illustrationSettings.copy(enabled = enabled)
        repo.saveIllustrationSettings(next)
        _uiState.update { it.copy(illustrationSettings = next) }
    }

    fun updateCustomIllustration(uri: Uri) {
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                BarcodeImageCropper.cropAndSaveIllustration(appContext, uri, repo.illustrationFile)
            }
            if (savedPath == null) {
                emitToast("无法读取这张图片，请换一张重试")
                return@launch
            }
            val next = _uiState.value.illustrationSettings.copy(imagePath = savedPath)
            repo.saveIllustrationSettings(next)
            _uiState.update { it.copy(illustrationSettings = next) }
            emitToast("插图已更新")
        }
    }

    fun resetIllustration() {
        repo.deleteFileQuietly(_uiState.value.illustrationSettings.imagePath)
        val next = _uiState.value.illustrationSettings.copy(imagePath = "")
        repo.saveIllustrationSettings(next)
        _uiState.update { it.copy(illustrationSettings = next) }
        emitToast("已恢复默认插图")
    }

    // endregion

    // region Pickup Codes & History

    fun toggleGroupExpanded(label: String) {
        _uiState.update { state ->
            val next = if (label in state.expandedGroupLabels) {
                state.expandedGroupLabels - label
            } else {
                state.expandedGroupLabels + label
            }
            state.copy(expandedGroupLabels = next)
        }
    }

    fun openPickupEditor(item: PickupCodeItem? = null) {
        _uiState.update { it.copy(editingPickup = item, showPickupEditor = true) }
    }

    fun closePickupEditor() {
        _uiState.update { it.copy(showPickupEditor = false, editingPickup = null) }
    }

    fun savePickupCode(rawCode: String, rawLabel: String): String? {
        val code = rawCode.trim().replace(Regex("\\s+"), " ")
        val state = _uiState.value
        val editing = state.editingPickup
        if (code.isEmpty()) return "请输入取件码"
        if (state.pickupCodes.any { it.code.equals(code, ignoreCase = true) && it.id != editing?.id }) {
            return "这个取件码已经保存过了"
        }

        val label = rawLabel.trim().take(24)
        val updatedCodes = state.pickupCodes.toMutableList()
        if (editing != null) {
            val idx = updatedCodes.indexOfFirst { it.id == editing.id }
            if (idx < 0) return null
            updatedCodes[idx] = editing.copy(code = code, label = label)
        } else {
            updatedCodes.add(
                0,
                PickupCodeItem(
                    id = PickupStateEngine.newId(),
                    code = code,
                    label = label,
                    source = "manual",
                    createdAt = System.currentTimeMillis(),
                ),
            )
        }
        val nextHandled = PickupStateEngine.unmarkHandled(state.handledMap, code)
        commitPickupState(
            PickupState(
                codes = updatedCodes.take(PickupStateEngine.MAX_PENDING_CODES),
                history = state.pickedHistory,
                handledMap = nextHandled,
            ),
        )
        _uiState.update { it.copy(showPickupEditor = false, editingPickup = null) }
        emitToast(if (editing != null) "取件码已更新" else "取件码已保存")
        return null
    }

    fun copyPickupCode(code: String) {
        if (PlatformLauncher.copyToClipboard(appContext, code)) {
            emitToast("取件码已复制")
        } else {
            emitToast("请手动复制：$code")
        }
    }

    fun markCodePicked(id: String) {
        val next = PickupStateEngine.markCodePicked(currentPickupState(), id)
        commitPickupState(next)
        emitToast("已标为已取件，旧短信不再重复识别")
    }

    fun markAllPicked() {
        val (next, count) = PickupStateEngine.markAllPicked(currentPickupState())
        if (count == 0) return
        commitPickupState(next)
        emitToast("已将 $count 个取件码标为已取，旧短信不再复活")
    }

    fun requestDeletePickup(id: String) {
        _uiState.update { it.copy(deletingPickupId = id) }
    }

    fun cancelDeletePickup() {
        _uiState.update { it.copy(deletingPickupId = null) }
    }

    fun confirmDeletePickup() {
        val id = _uiState.value.deletingPickupId ?: return
        val next = PickupStateEngine.deleteCode(currentPickupState(), id)
        commitPickupState(next)
        _uiState.update { it.copy(deletingPickupId = null) }
        emitToast("已删除，旧短信不再重复识别")
    }

    fun restoreFromHistory(historyId: String) {
        val (next, entry) = PickupStateEngine.restoreFromHistory(currentPickupState(), historyId)
        if (entry == null) return
        commitPickupState(next)
        emitToast("已恢复取件码 ${entry.code}")
    }

    fun clearHistory() {
        if (_uiState.value.pickedHistory.isEmpty()) return
        commitPickupState(currentPickupState().copy(history = emptyList()))
        emitToast("已清空记录（旧短信码仍不会重复识别）")
    }

    // endregion

    // region Import Sheet & Clipboard

    fun openImportSheet(tab: ImportSheetTab = ImportSheetTab.PASTE, prefillText: String? = null) {
        if (tab == ImportSheetTab.AUTO) refreshAutoImportStatus()
        _uiState.update { state ->
            val rawText = if (!prefillText.isNullOrEmpty()) prefillText else state.importRawText
            val (preview, skipped) = buildImportPreview(rawText, state.pickupCodes, state.handledMap)
            state.copy(
                showImportSheet = true,
                importSheetTab = tab,
                importRawText = rawText,
                importPreviewItems = preview,
                importSkippedSignedCount = skipped,
            )
        }
    }

    fun closeImportSheet() {
        _uiState.update { it.copy(showImportSheet = false) }
    }

    fun selectImportSheetTab(tab: ImportSheetTab) {
        if (tab == ImportSheetTab.AUTO) refreshAutoImportStatus()
        _uiState.update { it.copy(importSheetTab = tab) }
    }

    fun updateImportRawText(text: String) {
        _uiState.update { state ->
            val (preview, skipped) = buildImportPreview(text, state.pickupCodes, state.handledMap)
            state.copy(
                importRawText = text,
                importPreviewItems = preview,
                importSkippedSignedCount = skipped,
            )
        }
    }

    fun togglePreviewSelection(index: Int, checked: Boolean) {
        _uiState.update { state ->
            val updated = state.importPreviewItems.mapIndexed { idx, item ->
                if (idx == index && !item.duplicate) item.copy(selected = checked) else item
            }
            state.copy(importPreviewItems = updated)
        }
    }

    fun updatePreviewLabel(index: Int, label: String) {
        _uiState.update { state ->
            val updated = state.importPreviewItems.mapIndexed { idx, item ->
                if (idx == index) item.copy(label = label.take(24)) else item
            }
            state.copy(importPreviewItems = updated)
        }
    }

    fun confirmImportSelected() {
        val state = _uiState.value
        val chosen = state.importPreviewItems
            .filter { it.selected && !it.duplicate }
            .map {
                ParsedArrival(
                    code = it.code,
                    label = it.label,
                    source = it.source,
                    sourceApp = "",
                    timestamp = it.timestamp,
                    snippet = "",
                )
            }
        val outcome = PickupStateEngine.importParsedItems(
            state = currentPickupState(),
            items = chosen,
            fallbackSource = "paste",
            respectHandled = false,
        )
        if (outcome.addedCount > 0) {
            commitPickupState(outcome.state)
            _uiState.update {
                it.copy(
                    showImportSheet = false,
                    importRawText = "",
                    importPreviewItems = emptyList(),
                    importSkippedSignedCount = 0,
                )
            }
            emitToast("已导入 ${outcome.addedCount} 个取件码")
        } else {
            emitToast("没有可导入的新取件码")
        }
    }

    fun readClipboardExplicit() {
        val text = PlatformLauncher.readClipboardText(appContext)
        if (text.isBlank()) {
            emitToast("剪贴板里暂时没有文字")
            return
        }
        updateImportRawText(text)
        val count = _uiState.value.importPreviewItems.size
        if (count > 0) {
            emitToast("从剪贴板识别到 $count 个取件码")
        } else {
            emitToast("已粘贴剪贴板内容，未发现取件码")
        }
    }

    fun checkClipboardSilently() {
        val text = PlatformLauncher.readClipboardText(appContext)
        if (text.isBlank() || text == lastDismissedClipboardRaw) return
        val state = _uiState.value
        if (state.exclusiveCodes.any { it.code.equals(text, ignoreCase = true) }) return

        val detailed = PickupParser.parseMessagesDetailed(text, source = "clipboard")
        val completedKeys = detailed.completed.map { PickupParser.dedupKey(it.code) }.toSet()
        val fresh = detailed.arrivals.filter { item ->
            PickupParser.dedupKey(item.code) !in completedKeys &&
                !PickupStateEngine.hasSavedCode(state.pickupCodes, item.code) &&
                !PickupStateEngine.isBlockedByHandled(state.handledMap, item.code, item.timestamp, "clipboard")
        }
        if (fresh.isEmpty()) return
        lastClipboardRaw = text
        _uiState.update { it.copy(clipboardCandidates = fresh) }
    }

    fun importClipboardBanner() {
        val candidates = _uiState.value.clipboardCandidates
        val outcome = PickupStateEngine.importParsedItems(
            state = currentPickupState(),
            items = candidates,
            fallbackSource = "clipboard",
            respectHandled = false,
        )
        lastDismissedClipboardRaw = lastClipboardRaw
        commitPickupState(outcome.state)
        _uiState.update { it.copy(clipboardCandidates = emptyList()) }
        if (outcome.addedCount > 0) {
            emitToast("已从剪贴板导入 ${outcome.addedCount} 个取件码")
        }
    }

    fun dismissClipboardBanner() {
        lastDismissedClipboardRaw = lastClipboardRaw
        _uiState.update { it.copy(clipboardCandidates = emptyList()) }
    }

    private fun buildImportPreview(
        rawText: String,
        existingCodes: List<PickupCodeItem>,
        handledMap: Map<String, Long>,
    ): Pair<List<ImportPreviewItem>, Int> {
        if (rawText.isBlank()) return emptyList<ImportPreviewItem>() to 0
        val detailed = PickupParser.parseMessagesDetailed(rawText, source = "paste")
        val completedKeys = detailed.completed.map { PickupParser.dedupKey(it.code) }.toSet()
        val arrivals = detailed.arrivals.filter { PickupParser.dedupKey(it.code) !in completedKeys }
        val preview = arrivals.map { item ->
            val duplicate = PickupStateEngine.hasSavedCode(existingCodes, item.code)
            val previouslyHandled = !duplicate && handledMap.containsKey(PickupParser.dedupKey(item.code))
            ImportPreviewItem(
                code = item.code,
                label = item.label,
                source = item.source,
                timestamp = item.timestamp,
                duplicate = duplicate,
                previouslyHandled = previouslyHandled,
                selected = !duplicate && !previouslyHandled,
            )
        }
        return preview to detailed.completed.size
    }

    // endregion

    // region SMS & Notification Auto-Import

    fun refreshAutoImportStatus() {
        val status = AutoImportStatus(
            hasSmsPermission = SmsScanner.hasSmsPermission(appContext),
            smsAutoSync = PickupMessageStore.isSmsAutoSyncEnabled(appContext),
            smsScanDays = PickupMessageStore.getSmsScanDays(appContext),
            hasNotificationAccess = PickupNotificationService.isAccessGranted(appContext),
            isNotifyConnected = PickupNotificationService.isServiceConnected(),
            notifyEnabled = PickupMessageStore.isNotifyCaptureEnabled(appContext),
            notifyCapturedCount = PickupMessageStore.getNotifyCapturedCount(appContext),
            pendingCount = PickupMessageStore.getPendingCount(appContext),
            lastSmsSyncTs = PickupMessageStore.getLastSmsSyncTs(appContext),
            lastNotifyTs = PickupMessageStore.getLastNotifyTs(appContext),
            smsIgnoreBeforeTs = PickupMessageStore.getSmsIgnoreBeforeTs(appContext),
        )
        _uiState.update { state ->
            val lastText = if (state.smsLastResultText.isEmpty() && status.lastSmsSyncTs > 0L) {
                "上次扫描 ${formatShortTime(status.lastSmsSyncTs)}"
            } else {
                state.smsLastResultText
            }
            state.copy(autoStatus = status, smsLastResultText = lastText)
        }
    }

    fun onAppFocused() {
        PickupNotificationService.ensureBoundOrScan(appContext)
        refreshAutoImportStatus()
        drainPendingMessages()
        maybeRunAutoSmsSync()
        checkClipboardSilently()
    }

    fun syncNotificationsNow() {
        if (!PickupNotificationService.isAccessGranted(appContext)) {
            openNotificationSettings()
            return
        }
        val wasConnected = PickupNotificationService.isServiceConnected()
        val captured = PickupNotificationService.ensureBoundOrScan(appContext)
        val processedCount = drainPendingMessages()
        refreshAutoImportStatus()
        when {
            processedCount > 0 -> Unit
            captured > 0 -> emitToast("已扫描状态栏通知，旧码或非待取通知已过滤")
            !wasConnected -> emitToast("已请求重新绑定通知监听；若 ColorOS 仍显示待连接，请重开一次通知使用权")
            else -> emitToast("已扫描当前通知栏，暂未发现新的取件通知")
        }
    }

    fun drainPendingMessages(): Int {
        val records = PickupMessageStore.peekPendingRecords(appContext)
        if (records.isEmpty()) return 0
        val processed = handleIncomingRecords(records)
        PickupMessageStore.ackPendingRecords(appContext, records.size)
        refreshAutoImportStatus()
        return processed
    }

    private fun handleIncomingRecords(records: List<RawMessageRecord>): Int {
        val shareRecords = records.filter { it.source == "share" }
        val autoRecords = records.filter { it.source != "share" }
        var changedCount = 0

        if (autoRecords.isNotEmpty()) {
            val detailed = PickupParser.parseRecordsDetailed(autoRecords)
            val signOff = PickupStateEngine.applyCompletedItems(currentPickupState(), detailed.completed)
            val imported = PickupStateEngine.importParsedItems(
                state = signOff.state,
                items = detailed.arrivals,
                fallbackSource = "notification",
                respectHandled = true,
            )
            if (signOff.clearedCount > 0 || signOff.recordedCount > 0 || imported.addedCount > 0) {
                commitPickupState(imported.state)
            }
            changedCount += imported.addedCount + signOff.clearedCount
            when {
                imported.addedCount > 0 && signOff.clearedCount > 0 ->
                    emitToast("新导入 ${imported.addedCount} 个取件码，自动核销 ${signOff.clearedCount} 个已签收件")
                imported.addedCount > 0 ->
                    emitToast("自动识别并导入了 ${imported.addedCount} 个取件码")
                signOff.clearedCount > 0 ->
                    emitToast("已自动核销 ${signOff.clearedCount} 个已签收的取件码")
            }
        }

        if (shareRecords.isNotEmpty()) {
            val combined = shareRecords
                .map { listOf(it.title, it.text).filter { s -> s.isNotBlank() }.joinToString("\n") }
                .filter { it.isNotBlank() }
                .joinToString("\n\n")
            if (combined.isNotEmpty()) {
                changedCount++
                switchTab(AppTab.PICKUP)
                openImportSheet(ImportSheetTab.PASTE, prefillText = combined)
            }
        }
        return changedCount
    }

    fun maybeRunAutoSmsSync() {
        if (!SmsScanner.hasSmsPermission(appContext)) return
        if (!PickupMessageStore.isSmsAutoSyncEnabled(appContext)) return
        val now = System.currentTimeMillis()
        if (now - lastAutoSmsRunMs < AUTO_SMS_COOLDOWN_MS) return
        lastAutoSmsRunMs = now
        runSmsScan(PickupMessageStore.getSmsScanDays(appContext), silent = true)
    }

    fun triggerSmsScan(silent: Boolean = false) {
        val days = _uiState.value.autoStatus.smsScanDays
        if (SmsScanner.hasSmsPermission(appContext)) {
            runSmsScan(days, silent = silent)
        } else if (!silent) {
            _requestSmsPermission.tryEmit(days)
        }
    }

    fun onSmsPermissionResult(granted: Boolean, canAskAgain: Boolean) {
        refreshAutoImportStatus()
        if (granted) {
            runSmsScan(_uiState.value.autoStatus.smsScanDays, silent = false)
        } else {
            _uiState.update { it.copy(smsScanBusy = false) }
            emitToast(
                if (canAskAgain) "未授予短信权限，无法扫描短信"
                else "短信权限被禁用，请点「打开应用信息」开启",
            )
            if (!canAskAgain) openImportSheet(ImportSheetTab.AUTO)
        }
    }

    private fun runSmsScan(days: Int, silent: Boolean) {
        if (_uiState.value.smsScanBusy) return
        val safeDays = PickupMessageStore.clampSmsScanDays(days)
        PickupMessageStore.setSmsScanDays(appContext, safeDays)
        _uiState.update { it.copy(smsScanBusy = true) }

        viewModelScope.launch {
            val scanResult = SmsScanner.scanInbox(appContext, safeDays)
            _uiState.update { it.copy(smsScanBusy = false) }
            refreshAutoImportStatus()

            if (!scanResult.errorMessage.isNullOrBlank()) {
                if (!silent) emitToast(scanResult.errorMessage)
                return@launch
            }

            val detailed = PickupParser.parseRecordsDetailed(scanResult.records)
            val signOff = PickupStateEngine.applyCompletedItems(currentPickupState(), detailed.completed)
            val imported = PickupStateEngine.importParsedItems(
                state = signOff.state,
                items = detailed.arrivals,
                fallbackSource = "sms",
                respectHandled = true,
            )
            if (signOff.clearedCount > 0 || signOff.recordedCount > 0 || imported.addedCount > 0) {
                commitPickupState(imported.state)
            }

            val nowText = formatShortTime(System.currentTimeMillis())
            val skippedTotal = imported.duplicateCount + imported.skippedHandledCount
            val daysLabel = if (safeDays == 1) "今天" else "近 $safeDays 天"

            when {
                imported.addedCount > 0 -> {
                    val extras = buildList {
                        if (signOff.clearedCount > 0) add("自动核销 ${signOff.clearedCount} 个已签收")
                        if (skippedTotal > 0) add("跳过 $skippedTotal 个旧/重复码")
                    }
                    val resultText = "$nowText 扫描完成：新导入 ${imported.addedCount} 个取件码" +
                        if (extras.isNotEmpty()) "（${extras.joinToString("，")}）" else ""
                    _uiState.update { it.copy(smsLastResultText = resultText) }
                    val toastText = when {
                        silent -> "自动同步短信，新导入 ${imported.addedCount} 个取件码"
                        signOff.clearedCount > 0 -> "新导入 ${imported.addedCount} 个，自动核销 ${signOff.clearedCount} 个已签收"
                        else -> "扫描完成，新导入 ${imported.addedCount} 个取件码"
                    }
                    emitToast(toastText)
                }

                signOff.clearedCount > 0 -> {
                    _uiState.update {
                        it.copy(smsLastResultText = "$nowText 扫描完成：自动核销 ${signOff.clearedCount} 个已签收包裹")
                    }
                    emitToast("已自动核销 ${signOff.clearedCount} 个已签收的取件码")
                }

                !silent -> {
                    val resultText = if (skippedTotal > 0) {
                        "$nowText 扫描完成：已跳过 $skippedTotal 个已保存或已取件的旧码"
                    } else {
                        "$nowText 扫描了${daysLabel}短信，暂未发现新的取件码"
                    }
                    _uiState.update { it.copy(smsLastResultText = resultText) }
                    emitToast(if (skippedTotal > 0) "短信里的旧取件码已全部处理过" else "${daysLabel}暂无新的取件码")
                }
            }
        }
    }

    fun setSmsScanDays(days: Int) {
        PickupMessageStore.setSmsScanDays(appContext, days)
        refreshAutoImportStatus()
    }

    fun setSmsAutoSync(enabled: Boolean) {
        PickupMessageStore.setSmsAutoSyncEnabled(appContext, enabled)
        refreshAutoImportStatus()
    }

    fun setSmsIgnoreBeforeNow() {
        PickupMessageStore.setSmsIgnoreBeforeTs(appContext, System.currentTimeMillis())
        refreshAutoImportStatus()
        emitToast("已设截断线：只识别此后收到的新短信")
    }

    fun clearSmsIgnoreBefore() {
        PickupMessageStore.setSmsIgnoreBeforeTs(appContext, 0L)
        refreshAutoImportStatus()
        emitToast("已重置短信时间线")
    }

    fun setNotifyCaptureEnabled(enabled: Boolean) {
        PickupMessageStore.setNotifyCaptureEnabled(appContext, enabled)
        refreshAutoImportStatus()
    }

    fun openNotificationSettings() {
        PlatformLauncher.openNotificationListenerSettings(appContext)
    }

    fun openAppSettings() {
        PlatformLauncher.openAppDetailsSettings(appContext)
    }

    // endregion

    // region Platform Launcher

    fun setShowPlatformSheet(show: Boolean) {
        _uiState.update { it.copy(showPlatformSheet = show) }
    }

    fun openPlatformEntry(entry: PlatformEntry) {
        _uiState.update { it.copy(showPlatformSheet = false) }
        val outcome = PlatformLauncher.openPlatformEntry(appContext, entry)
        emitToast(outcome.message)
    }

    fun movePlatformEntry(group: PlatformGroup, fromIndex: Int, toIndex: Int) {
        val currentOrder = _uiState.value.platformOrder
        val currentEntries = PlatformCatalog.getOrderedEntries(
            group,
            if (group == PlatformGroup.IDENTITY) currentOrder.identity else currentOrder.pickup,
        ).map { it.id }.toMutableList()
        if (fromIndex !in currentEntries.indices || toIndex !in currentEntries.indices || fromIndex == toIndex) return
        val item = currentEntries.removeAt(fromIndex)
        currentEntries.add(toIndex, item)
        val nextOrder = if (group == PlatformGroup.IDENTITY) {
            currentOrder.copy(identity = currentEntries)
        } else {
            currentOrder.copy(pickup = currentEntries)
        }
        repo.savePlatformOrder(nextOrder)
        _uiState.update { it.copy(platformOrder = nextOrder) }
        emitToast("已更新平台顺序")
    }

    // endregion

    companion object {
        private const val AUTO_SMS_COOLDOWN_MS = 15_000L
    }
}
