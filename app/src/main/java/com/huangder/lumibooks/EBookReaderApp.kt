package com.huangder.lumibooks

import com.huangder.lumibooks.domain.model.NotePhotos
import com.huangder.lumibooks.util.diagnostics.StartupTrace
import android.app.Application
import android.app.Activity
import android.content.Context
import android.os.Bundle
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.service.FloatingSubtitleOverlayController
import com.huangder.lumibooks.util.LaunchThemeController
import com.huangder.lumibooks.util.LocaleHelper
import com.huangder.lumibooks.widget.WidgetRefreshCoordinator
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import com.huangder.lumibooks.data.sync.WebdavAutoSyncScheduler
import com.huangder.lumibooks.util.diagnostics.DiagnosticLevel
import com.huangder.lumibooks.util.diagnostics.DiagnosticLogger
import com.huangder.lumibooks.util.diagnostics.DiagnosticLoggerRegistry
import com.huangder.lumibooks.util.ErrorHandler
import com.huangder.lumibooks.util.performance.tracePerformance

@HiltAndroidApp
class EBookReaderApp : Application(), Application.ActivityLifecycleCallbacks, Configuration.Provider {

    @Inject
    lateinit var noteDao: dagger.Lazy<com.huangder.lumibooks.data.local.dao.NoteDao>

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var widgetRefreshCoordinator: dagger.Lazy<WidgetRefreshCoordinator>

    @Inject
    lateinit var dataStoreManager: DataStoreManager

    @Inject
    lateinit var floatingSubtitleOverlayController: FloatingSubtitleOverlayController

    @Inject
    lateinit var webdavAutoSyncScheduler: WebdavAutoSyncScheduler

    @Inject
    lateinit var dictionaryRepository: com.huangder.lumibooks.dictionary.DictionaryRepository

    @Inject
    lateinit var diagnosticLogger: DiagnosticLogger

    @Inject
    lateinit var hiddenLibrarySession: com.huangder.lumibooks.privacy.HiddenLibrarySession

    @Inject
    lateinit var readingJournalRecorder: dagger.Lazy<com.huangder.lumibooks.reading.journal.ReadingJournalRecorder>

    @Inject
    lateinit var editionAccess: dagger.Lazy<com.huangder.lumibooks.edition.PremiumAccess>

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    private var startedActivityCount = 0
    private val postFirstFrameStarted = AtomicBoolean(false)
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LocaleHelper.applyLanguage(base))
    }

    override fun onCreate() {
        super.onCreate()
        tracePerformance("Lumi.start.dictionary") { dictionaryRepository.start() }
        installDiagnosticExceptionHandler()
        ErrorHandler.installDiagnosticLogger(diagnosticLogger)
        DiagnosticLoggerRegistry.logger = diagnosticLogger
        diagnosticLogger.log("app", "process_started", DiagnosticLevel.INFO)
        StartupTrace.event("process_started", mapOf(
            "buildType" to BuildConfig.BUILD_TYPE,
            "version" to BuildConfig.VERSION_NAME,
            "startupTraceEnabled" to BuildConfig.STARTUP_TRACE_ENABLED,
            "diagnosticBuild" to BuildConfig.DIAGNOSTIC_BUILD,
            "debuggable" to ((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0)
        ))
        registerActivityLifecycleCallbacks(this)
        tracePerformance("Lumi.start.webdav_scheduler") { webdavAutoSyncScheduler.start() }
        applicationScope.launch(Dispatchers.IO) {
            val folder = java.io.File(filesDir, NotePhotos.DIR)
            // Keep a grace period for in-flight saves, restores and concurrent readers.
            noteDao.get().observePhotoReferences().distinctUntilChanged().collectLatest { rows ->
                val live = rows.flatMap(NotePhotos::decode).toSet()
                val cutoff = System.currentTimeMillis() - 86_400_000L
                folder.listFiles()?.forEach { file ->
                    if (file.extension == "jpg" && file.lastModified() < cutoff &&
                        file.nameWithoutExtension !in live) file.delete()
                }
            }
        }
        applicationScope.launch(Dispatchers.IO) {
            dataStoreManager.launchThemeSnapshot.collectLatest { snapshot ->
                LaunchThemeController.updateThemeSnapshot(this@EBookReaderApp, snapshot)
                LaunchThemeController.synchronizeLauncherComponents(this@EBookReaderApp)
            }
        }
        applicationScope.launch(Dispatchers.IO) {
            dataStoreManager.startupNavigationSnapshot.distinctUntilChanged().collect { snapshot ->
                LaunchThemeController.updateStartupNavigationSnapshot(this@EBookReaderApp, snapshot)
            }
        }
        applicationScope.launch(Dispatchers.IO) {
            dataStoreManager.welcomeLaunchSnapshot.collectLatest { snapshot ->
                if (BuildConfig.STARTUP_TRACE_ENABLED) StartupTrace.event("persisted_welcome_observed", mapOf("completedInstallTime" to snapshot.completedInstallTime, "splashEnabled" to snapshot.splashEnabled, "languageCompleted" to snapshot.hasCompletedLanguageSetup, "mirrorBefore" to LaunchThemeController.welcomeSnapshot(this@EBookReaderApp).toString(), "mirrorMismatch" to (LaunchThemeController.welcomeSnapshot(this@EBookReaderApp) != snapshot)))
                LaunchThemeController.updateWelcomeSnapshot(
                    context = this@EBookReaderApp,
                    completedInstallTime = snapshot.completedInstallTime,
                    splashEnabled = snapshot.splashEnabled,
                    hasCompletedLanguageSetup = snapshot.hasCompletedLanguageSetup
                )
                LaunchThemeController.synchronizeLauncherComponents(this@EBookReaderApp)
            }
        }
    }

    override fun onActivityStarted(activity: Activity) {
        StartupTrace.activity(activity, "activity_started")
        val wasInBackground = startedActivityCount == 0
        startedActivityCount++
        if (wasInBackground) floatingSubtitleOverlayController.setAppInForeground(true)
        diagnosticLogger.log("app", "activity_started", screen = activity.javaClass.simpleName)
    }

    override fun onActivityStopped(activity: Activity) {
        StartupTrace.activity(activity, "activity_stopped")
        startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
        if (startedActivityCount == 0 && !activity.isChangingConfigurations) {
            // Home, recents, screen off or another app: the hidden library needs the passcode again.
            hiddenLibrarySession.lock()
            floatingSubtitleOverlayController.setAppInForeground(false)
            LaunchThemeController.applyPendingSplashSetting(this)
            webdavAutoSyncScheduler.onAppBackgrounded()
            diagnosticLogger.log("app", "app_backgrounded", screen = activity.javaClass.simpleName)
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        StartupTrace.activity(activity, "activity_created", savedInstanceState != null)
        StartupTrace.observeFirstDraw(activity)
    }
    override fun onActivityResumed(activity: Activity) {
        StartupTrace.activity(activity, "activity_resumed")
        if (!postFirstFrameStarted.compareAndSet(false, true)) return
        activity.window.decorView.post {
            activity.window.decorView.post {
                applicationScope.launch {
                    PDFBoxResourceLoader.init(this@EBookReaderApp)
                    widgetRefreshCoordinator.get().start()
                    readingJournalRecorder.get().start()
                    dataStoreManager.hasAcceptedBundledPolicies.first { it }
                    editionAccess.get().start()
                }
            }
        }
    }
    override fun onActivityPaused(activity: Activity) { StartupTrace.activity(activity, "activity_paused") }
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) { StartupTrace.activity(activity, "activity_destroyed") }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        floatingSubtitleOverlayController.onDisplayConfigurationChanged()
    }

    private fun installDiagnosticExceptionHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            diagnosticLogger.recordCrashSynchronously(throwable, thread.name)
            previous?.uncaughtException(thread, throwable)
        }
    }
}
