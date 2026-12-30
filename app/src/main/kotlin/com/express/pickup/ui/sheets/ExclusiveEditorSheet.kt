package com.express.pickup.ui.sheets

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.express.pickup.core.Code128Encoder
import com.express.pickup.core.ExclusiveCodeItem
import com.express.pickup.ui.components.ExclusiveBarcodeStage
import com.express.pickup.ui.components.PillChip
import com.express.pickup.ui.components.StatusPill
import com.express.pickup.ui.components.SymbolIcon
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.CheckmarkWithCircleBottom
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Down
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Up
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val QUICK_EXCLUSIVE_LABELS = listOf("我的", "家人", "室友", "公司")

@Composable
fun ExclusiveEditorSheet(
    show: Boolean,
    editingItem: ExclusiveCodeItem?,
    draftImagePath: String,
    onPickBarcodeImage: () -> Unit,
    onClearBarcodeImage: () -> Unit,
    onSave: (code: String, label: String) -> String?,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val codeState = rememberTextFieldState(initialText = editingItem?.code.orEmpty())
    val labelState = rememberTextFieldState(initialText = editingItem?.label.orEmpty())
    var errorMessage by remember { mutableStateOf("") }

    LaunchedEffect(show, editingItem?.id) {
        if (show) {
            codeState.setTextAndPlaceCursorAtEnd(editingItem?.code.orEmpty())
            labelState.setTextAndPlaceCursorAtEnd(editingItem?.label.orEmpty())
            errorMessage = ""
        }
    }

    OverlayBottomSheet(
        show = show,
        title = if (editingItem != null) "编辑专属码" else "添加专属码",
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
        val normalizedCode = Code128Encoder.normalizeExclusiveCode(codeState.text.toString())

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "专属码（必填）",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            TextField(
                state = codeState,
                label = "例如：A12BC345",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth(),
            )
            if (errorMessage.isNotEmpty()) {
                Text(
                    text = errorMessage,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.error,
                )
            }

            Text(
                text = "归属 / 备注（选填）",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            TextField(
                state = labelState,
                label = "例如：我的、家人、室友",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QUICK_EXCLUSIVE_LABELS.forEach { preset ->
                    PillChip(
                        text = preset,
                        selected = labelState.text.toString().trim() == preset,
                        onClick = { labelState.setTextAndPlaceCursorAtEnd(preset) },
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "条码预览",
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.Medium,
                    )
                    StatusPill(
                        text = if (draftImagePath.isNotBlank()) "微信原图" else "标准条码",
                        active = draftImagePath.isNotBlank(),
                    )
                }
                Spacer(Modifier.height(10.dp))
                if (draftImagePath.isNotBlank() || normalizedCode.isNotEmpty()) {
                    ExclusiveBarcodeStage(
                        code = normalizedCode,
                        imagePath = draftImagePath,
                        barHeight = 72.dp,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                            .padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "输入专属码后实时预览条码",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = onPickBarcodeImage,
                        modifier = Modifier.weight(1f),
                        minHeight = 38.dp,
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        SymbolIcon(
                            symbol = MiuixIcons.Symbol.Image,
                            contentDescription = null,
                            size = 16.dp,
                            tint = MiuixTheme.colorScheme.onSecondaryVariant,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "导入微信条码截图",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSecondaryVariant,
                        )
                    }
                    if (draftImagePath.isNotBlank()) {
                        TextButton(
                            text = "恢复自动条码",
                            onClick = onClearBarcodeImage,
                            minHeight = 38.dp,
                            insideMargin = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val err = onSave(codeState.text.toString(), labelState.text.toString())
                    errorMessage = err.orEmpty()
                },
                colors = ButtonDefaults.buttonColorsPrimary(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SymbolIcon(
                    symbol = MiuixIcons.Symbol.CheckmarkWithCircleBottom,
                    contentDescription = null,
                    size = 18.dp,
                    tint = MiuixTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "保存专属码",
                    style = MiuixTheme.textStyles.button,
                    color = MiuixTheme.colorScheme.onPrimary,
                )
            }

            if (editingItem != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onDelete)
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SymbolIcon(
                        symbol = MiuixIcons.Symbol.Delete,
                        contentDescription = null,
                        size = 16.dp,
                        tint = MiuixTheme.colorScheme.error,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "删除这个专属码",
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
fun ExclusiveReorderDialog(
    show: Boolean,
    items: List<ExclusiveCodeItem>,
    displayNames: Map<String, String>,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    OverlayDialog(
        show = show,
        title = "调整专属码顺序",
        summary = "点击上下箭头调整显示顺序",
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(vertical = 4.dp),
            ) {
                items.forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayNames[item.id] ?: "专属码",
                                style = MiuixTheme.textStyles.body2,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = item.code,
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { onMove(index, index - 1) },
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
                                onClick = { onMove(index, index + 1) },
                                enabled = index < items.lastIndex,
                                minWidth = 34.dp,
                                minHeight = 34.dp,
                            ) {
                                SymbolIcon(
                                    symbol = MiuixIcons.Symbol.Down,
                                    contentDescription = "下移",
                                    size = 18.dp,
                                    tint = if (index < items.lastIndex) {
                                        MiuixTheme.colorScheme.onSurface
                                    } else {
                                        MiuixTheme.colorScheme.disabledOnSurface
                                    },
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            TextButton(
                text = "完成",
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
