package com.huangder.lumibooks.ui.reader

import android.content.Context
import android.util.Log
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewOutcomeReceiver
import androidx.webkit.WebViewStartUpConfig
import androidx.webkit.WebViewStartUpResult
import androidx.webkit.WebViewStartupException
import com.huangder.lumibooks.util.performance.ReaderOpenPerformance
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.Dispatchers

/** Starts the process-wide WebView provider while the book is being parsed. */
internal object EpubWebViewStartup {
    private val requested = AtomicBoolean(false)

    fun prepare(context: Context, includeUiTasks: Boolean = false) {
        if (!requested.compareAndSet(false, true)) return
        val executor = Executor { task ->
            Dispatchers.IO.dispatch(EmptyCoroutineContext) {
                try {
                    ReaderOpenPerformance.trace("reader_epub_webview_startup", task::run)
                } catch (error: RuntimeException) {
                    requested.set(false)
                    Log.w("EpubWebViewStartup", "WebView preparation failed", error)
                }
            }
        }
        val config = WebViewStartUpConfig.Builder(executor)
            .setShouldRunUiThreadStartUpTasks(includeUiTasks)
            .build()
        WebViewCompat.startUpWebView(
            context.applicationContext,
            config,
            object : WebViewOutcomeReceiver<WebViewStartUpResult, WebViewStartupException> {
                override fun onResult(result: WebViewStartUpResult) = Unit

                override fun onError(error: WebViewStartupException) {
                    requested.set(false)
                    Log.w("EpubWebViewStartup", "WebView preparation failed", error)
                }
            }
        )
    }
}
