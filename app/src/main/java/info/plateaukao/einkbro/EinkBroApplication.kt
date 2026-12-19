@file:Suppress("DEPRECATION")

package info.plateaukao.einkbro

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.preference.PreferenceManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import info.plateaukao.einkbro.activity.BrowserActivity
import info.plateaukao.einkbro.activity.SettingActivity
import info.plateaukao.einkbro.browser.AdBlock
import info.plateaukao.einkbro.view.compose.UiThemeState
import info.plateaukao.einkbro.browser.Cookie
import info.plateaukao.einkbro.browser.Javascript
import info.plateaukao.einkbro.database.BookmarkManager
import info.plateaukao.einkbro.database.RecordRepository
import info.plateaukao.einkbro.preference.ConfigManager
import info.plateaukao.einkbro.search.suggestion.SearchSuggestionViewModel
import info.plateaukao.einkbro.data.remote.GoogleDriveRepository
import info.plateaukao.einkbro.data.remote.InstapaperRepository
import info.plateaukao.einkbro.data.remote.SharedHttpClient
import info.plateaukao.einkbro.service.TtsManager
import info.plateaukao.einkbro.service.TtsNotificationManager
import info.plateaukao.einkbro.service.WebSpeechHandler
import info.plateaukao.einkbro.unit.EinkImageCache
import info.plateaukao.einkbro.unit.LocaleManager
import info.plateaukao.einkbro.util.WebViewUtil
import io.github.edsuns.adfilter.AdFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import info.plateaukao.einkbro.viewmodel.ActionModeMenuViewModel
import info.plateaukao.einkbro.viewmodel.ExternalSearchViewModel
import info.plateaukao.einkbro.viewmodel.GptQueryViewModel
import info.plateaukao.einkbro.viewmodel.HighlightViewModel
import info.plateaukao.einkbro.viewmodel.InstapaperViewModel
import info.plateaukao.einkbro.viewmodel.RemoteConnViewModel
import info.plateaukao.einkbro.viewmodel.SavedPageViewModel
import info.plateaukao.einkbro.viewmodel.TranslationViewModel
import info.plateaukao.einkbro.viewmodel.TtsViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.core.context.GlobalContext.startKoin
import org.koin.dsl.module
import timber.log.Timber

class EinkBroApplication : Application() {

    private val sp: SharedPreferences by lazy {
        PreferenceManager.getDefaultSharedPreferences(applicationContext)
    }

    private val einkImageCache: EinkImageCache by lazy { EinkImageCache(this) }

    private val config: ConfigManager by lazy {
        ConfigManager(applicationContext, sp)
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val ttsManager: TtsManager = TtsManager(this, appScope)

    private val myModule = module {
        single<CoroutineScope> { appScope }
        single { SharedHttpClient.default }
        single { config }
        single { sp }
        single { BookmarkManager(androidContext()) }
        single { info.plateaukao.einkbro.unit.FaviconFetcher(get(), get()) }
        single { einkImageCache }
        single { info.plateaukao.einkbro.userscript.UserScriptManager(androidContext(), get()) }
        single { RecordRepository() }
        single { AdBlock(androidContext()) }
        single { Javascript(androidContext()) }
        single { Cookie(androidContext()) }
        single { ttsManager }
        single { TtsNotificationManager(androidContext()) }
        single { WebSpeechHandler(androidContext()) }
        single { InstapaperRepository(get()) }
        single { GoogleDriveRepository(get()) }
        single { SearchSuggestionViewModel() }
        viewModel { TranslationViewModel(get(), get()) }
        viewModel { TtsViewModel(get(), get(), get()) }
        viewModel { ActionModeMenuViewModel(get()) }
        viewModel { ExternalSearchViewModel(get()) }
        viewModel { RemoteConnViewModel(get()) }
        viewModel { InstapaperViewModel(get()) }
        viewModel { GptQueryViewModel(get()) }
        viewModel { HighlightViewModel(get()) }
        viewModel { SavedPageViewModel(get()) }
    }

    override fun onCreate() {
        super.onCreate()

        startKoin {
            androidContext(this@EinkBroApplication)
            modules(myModule)
        }


        UiThemeState.current.value = config.display.uiTheme
        UiThemeState.darkMode.value = config.display.darkMode
        UiThemeState.customColor.value = androidx.compose.ui.graphics.Color(config.display.customThemeColor)
        UiThemeState.uiBorder.value = config.display.uiBorder
        UiThemeState.uiFill.value = config.display.uiFill
        UiThemeState.inverted.value = config.display.uiThemeInverted
        UiThemeState.gradientAngle.value = config.display.gradientAngle
        UiThemeState.gradientLevel.value = config.display.gradientLevel

        if (config.uiLocaleLanguage.isNotEmpty()) {
            LocaleManager.setLocale(this, config.uiLocaleLanguage)
        }

        setupAdBlock()
    }

    private fun setupAdBlock() {
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }

        val filter = AdFilter.create(this)
        // Enabling loads every processed filter blob (multi-MB file reads plus
        // native parsing), so it must not run on the main thread before the
        // first frame. Until it finishes the detector simply has no clients
        // and shouldIntercept blocks nothing.
        appScope.launch(Dispatchers.IO) {
            filter.setEnabled(config.browser.adBlock)
        }
        if (config.browser.adBlock) {
            appScope.launch {
                filter.viewModel.activeDownloads.collect { notifyDownloading(it.isEmpty()) }
            }
        }
    }

    // The image cache is process-wide, so it is trimmed from the Application
    // rather than from an Activity that may already be gone when the system
    // asks for memory back.
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        einkImageCache.trimMemory(level)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        einkImageCache.clearMemory()
    }

    override fun onTerminate() {
        super.onTerminate()
        ttsManager.release()
    }


    private var isDownloading = false
    private val channelId = "DOWNLOAD"
    private val notificationId = 1

    private fun notifyDownloading(finished: Boolean) {
        if (isDownloading != finished) {// only accept valid event
            return
        }

        val clazz = if (finished) BrowserActivity::class.java else SettingActivity::class.java
        val intent = Intent(this, clazz).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        val builder = NotificationCompat.Builder(this, channelId).apply {
            setContentTitle("Adblock Filter Download")
            setContentIntent(pendingIntent)
            setDefaults(NotificationCompat.DEFAULT_ALL)
            setVibrate(longArrayOf(0L))
            setSound(null)
            priority = NotificationCompat.PRIORITY_HIGH
        }
        if (finished) {
            isDownloading = false
            builder.apply {
                //setContentText(getString(R.string.download_complete))
                setContentText("Download Complete")
                setSmallIcon(android.R.drawable.stat_sys_download_done)
                setProgress(0, 0, false)
                setOngoing(false)
            }
        } else {
            isDownloading = true
            builder.apply {
                //setContentText(getString(R.string.download_in_progress))
                setContentText("Download in Progress")
                setSmallIcon(android.R.drawable.stat_sys_download)
                setProgress(0, 0, true)
                setOngoing(true)// make the notification unable to be cleared
            }
        }
        NotificationManagerCompat.from(this).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val name: CharSequence = "Filter Download"
                val description: String = "Filter Download Description"
                val importance = NotificationManager.IMPORTANCE_HIGH
                val channel = NotificationChannel(channelId, name, importance)
                channel.setSound(null, null)
                channel.description = description

                // Add the channel
                createNotificationChannel(channel)
            }
            // Check if notification permission is granted (required on Android 13+).
            val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    this@EinkBroApplication,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            if (canNotify) {
                val notification = builder.build()
                cancel(notificationId)
                notify(notificationId, notification)
            }
        }
    }

    // Chromium's BuildInfo/ApkInfo reads getPackageName() once during initial WebView
    // bootstrap to populate the X-Requested-With header. Once chromiumInitialized is
    // marked true after the first WebView finishes configuring, this becomes a single
    // volatile read with zero stack-trace overhead. Before then, inspect only the
    // calling thread (never Looper.mainLooper from another thread, which triggers ART
    // safepoint pauses).
    override fun getPackageName(): String {
        if (!chromiumInitialized && resolvingSpoofedPackage.get() != true) {
            try {
                for (trace in Throwable().stackTrace) {
                    val cls = trace.className
                    if ((cls.equals(CHROMIUM_BUILD_INFO, ignoreCase = true) ||
                            cls.equals(CHROMIUM_APK_INFO, ignoreCase = true)) &&
                        (trace.methodName.equals("getAll", ignoreCase = true) ||
                            trace.methodName.equals("getPackageName", ignoreCase = true) ||
                            trace.methodName == "<init>")
                    ) {
                        resolvingSpoofedPackage.set(true)
                        return try {
                            WebViewUtil.spoofedPackageName(applicationContext)
                        } finally {
                            resolvingSpoofedPackage.set(false)
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        return super.getPackageName()
    }

    companion object {
        private const val CHROMIUM_BUILD_INFO = "org.chromium.base.BuildInfo"
        private const val CHROMIUM_APK_INFO = "org.chromium.base.ApkInfo"

        @Volatile
        private var chromiumInitialized = false

        private val resolvingSpoofedPackage = object : ThreadLocal<Boolean>() {
            override fun initialValue(): Boolean = false
        }

        fun markChromiumInitialized() {
            chromiumInitialized = true
        }
    }

}
