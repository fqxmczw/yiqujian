package com.express.pickup.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.express.pickup.core.PickupCodeItem
import com.express.pickup.ui.components.PillChip
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val QUICK_PICKUP_LABELS = listOf("快递驿站", "智能柜", "门卫处")

@Composable
fun PickupEditorDialog(
    show: Boolean,
    editingItem: PickupCodeItem?,
    onSave: (code: String, label: String) -> String?,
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

    OverlayDialog(
        show = show,
        title = if (editingItem != null) "编辑取件码" else "添加取件码",
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "取件码（必填）",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            TextField(
                state = codeState,
                label = "例如：8-2-3065",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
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
                text = "备注（选填）",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            TextField(
                state = labelState,
                label = "例如：中通快递 · 北门驿站",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QUICK_PICKUP_LABELS.forEach { preset ->
                    PillChip(
                        text = preset,
                        selected = labelState.text.toString().trim() == preset,
                        onClick = { labelState.setTextAndPlaceCursorAtEnd(preset) },
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "保存取件码",
                    onClick = {
                        val err = onSave(codeState.text.toString(), labelState.text.toString())
                        errorMessage = err.orEmpty()
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun DeletePickupDialog(
    show: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    OverlayDialog(
        show = show,
        title = "删除这个取件码？",
        summary = "删除后将无法恢复，且旧短信不会再重复识别该取件码。",
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TextButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                text = "删除",
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    color = MiuixTheme.colorScheme.error,
                    textColor = MiuixTheme.colorScheme.onError,
                ),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
fun OutboundHelpDialog(
    show: Boolean,
    onDismiss: () -> Unit,
) {
    val steps = listOf(
        "1. 获取专属码" to "微信「易递通」→ 快递服务 → 我的专属码。数字专属码也可填入收件地址。",
        "2. 高拍仪扫码" to "打开全屏扫码，与扫描区保持 10–15 厘米。点击条码区域可退出全屏。",
        "3. 切换专属码" to "点击顶部标签，或在专属码卡片上左右滑动快速切换。",
        "4. 动态身份码或原图" to "从左上角进入对应平台出示动态身份码；易递通原图可在「编辑」中导入。",
    )
    OverlayDialog(
        show = show,
        title = "出站帮助",
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            steps.forEach { (title, body) ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MiuixTheme.textStyles.body2,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = body,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            TextButton(
                text = "我知道了",
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
