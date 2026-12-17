package com.huangder.lumibooks.ui

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.theme.*
import com.huangder.lumibooks.ui.welcome.readWelcomeInstallState

internal class Discovery(context: Context) {
    private val prefs = context.getSharedPreferences("feature_tours", Context.MODE_PRIVATE)
    private val update = context.readWelcomeInstallState().isUpdate
    private val releases = setOf("cleanup.19", "toc.19", "focus.19")
    private var seen by mutableStateOf(prefs.getStringSet("seen", null)?.toSet() ?: if (update) emptySet() else releases)
    private val enabled = prefs.getBoolean("hints", true)
    init {
        if (!prefs.contains("seen")) prefs.edit().putStringSet("seen", seen).apply()
    }
    fun unread(key: String) = enabled && releases.any { it.startsWith(key) && it !in seen }
    fun read(key: String) {
        seen = seen + releases.filter { it.startsWith(key) }
        prefs.edit().putStringSet("seen", seen).apply()
    }
    companion object {
        private var instance: Discovery? = null
        fun get(context: Context) = instance ?: Discovery(context.applicationContext).also { instance = it }
    }
}

@Composable internal fun discovery() = Discovery.get(LocalContext.current)

@Composable
internal fun FeatureMark(key: String, dot: Boolean = false) {
    AnimatedVisibility(discovery().unread(key)) {
        if (dot) Box(Modifier.padding(5.dp).size(6.dp).background(Color(0xffe34f58), CircleShape))
        else Text(stringResource(R.string.learn_new), color = AppColors.Accent, fontSize = AppType.Caption,
            modifier = Modifier.padding(horizontal = 6.dp).background(AppColors.Accent.copy(alpha = .12f), CircleShape)
                .padding(horizontal = 7.dp, vertical = 2.dp))
    }
}
