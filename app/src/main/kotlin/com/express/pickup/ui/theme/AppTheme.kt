package com.express.pickup.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

val YiqujianBrandGreen = Color(0xFF07C160)

@Composable
fun YiqujianTheme(
    content: @Composable () -> Unit,
) {
    val controller = remember {
        ThemeController(
            colorSchemeMode = ColorSchemeMode.MonetSystem,
            keyColor = YiqujianBrandGreen,
        )
    }
    MiuixTheme(
        controller = controller,
        content = content,
    )
}
