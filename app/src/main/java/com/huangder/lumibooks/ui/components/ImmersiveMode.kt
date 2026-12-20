package com.huangder.lumibooks.ui.components

import android.app.Activity
import android.os.Build
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.huangder.lumibooks.ui.theme.LocalIsDarkTheme

/** Keep three-button navigation transparent as well as gesture navigation. */
internal fun Window.applyTransparentNavigationBar() {
    navigationBarColor = android.graphics.Color.TRANSPARENT
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        navigationBarDividerColor = android.graphics.Color.TRANSPARENT
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        // enableEdgeToEdge() enables this scrim by default, even with a transparent color.
        isNavigationBarContrastEnforced = false
    }
}

/**
 * 阅读页沉浸模式（隐藏状态栏 + 导航栏）
 * 使用 BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE 实现平滑过渡
 */
@Composable
fun ImmersiveMode(showStatusBar: Boolean = false) {
    val view = LocalView.current
    val isDarkTheme = rememberUpdatedState(LocalIsDarkTheme.current)
    if (view.isInEditMode) return

    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window ?: return@DisposableEffect onDispose {}
        window.applyTransparentNavigationBar()
        val controller = WindowCompat.getInsetsController(window, view)

        // 隐藏系统栏，使用滑动临时显示的方式
        controller.hide(WindowInsetsCompat.Type.navigationBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        onDispose {
            // 恢复系统栏
            window.statusBarColor = Color.Transparent.toArgb()
            window.applyTransparentNavigationBar()
            controller.isAppearanceLightStatusBars = !isDarkTheme.value
            controller.isAppearanceLightNavigationBars = !isDarkTheme.value
            controller.show(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
        }
    }

    DisposableEffect(view, showStatusBar) {
        val window = (view.context as? Activity)?.window ?: return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        val statusBars = WindowInsetsCompat.Type.statusBars()
        if (showStatusBar) controller.show(statusBars) else controller.hide(statusBars)
        onDispose {}
    }
}

internal val LocalReaderStatusBarVisible = compositionLocalOf { false }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun readerStatusBarInset(): Dp =
    if (LocalReaderStatusBarVisible.current) {
        WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    } else {
        0.dp
    }

/** Restores edge-to-edge system bars after leaving the reader route. */
@Composable
fun MainSystemBarStyle() {
    val view = LocalView.current
    val isDarkTheme = LocalIsDarkTheme.current
    if (view.isInEditMode) return

    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        window.statusBarColor = Color.Transparent.toArgb()
        window.applyTransparentNavigationBar()
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !isDarkTheme
            isAppearanceLightNavigationBars = !isDarkTheme
        }
    }
}

/** Let the page paint behind the system icons, including on pre-Android 15 devices. */
@Composable
fun ReaderSystemBarStyle(useDarkIcons: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return

    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        window.statusBarColor = Color.Transparent.toArgb()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
        }
        window.applyTransparentNavigationBar()
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = useDarkIcons
            isAppearanceLightNavigationBars = useDarkIcons
        }
    }
}
