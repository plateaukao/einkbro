package info.plateaukao.einkbro.activity.delegates

import android.os.Handler
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.fragment.app.FragmentActivity
import info.plateaukao.einkbro.R
import info.plateaukao.einkbro.activity.BrowserState
import info.plateaukao.einkbro.browser.BrowserContainer
import info.plateaukao.einkbro.browser.LazyAlbumController
import info.plateaukao.einkbro.preference.ConfigManager
import info.plateaukao.einkbro.unit.ViewUnit
import info.plateaukao.einkbro.view.Album
import info.plateaukao.einkbro.view.EBToast
import info.plateaukao.einkbro.view.EBWebView
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TabManagerCrashRecoveryTest {
    private lateinit var activity: FragmentActivity
    private lateinit var config: ConfigManager
    private lateinit var state: BrowserState
    private lateinit var browserContainer: BrowserContainer
    private lateinit var mainContentLayout: FrameLayout
    private lateinit var uiHandler: Handler
    private var foreground = true
    private var nowMs = 20_000L
    private val createdWebViews = mutableListOf<EBWebView>()

    @Before
    fun setUp() {
        mockkStatic(EBToast::class)
        every { EBToast.show(any(), any<Int>()) } just Runs
        mockkObject(ViewUnit)
        every { ViewUnit.createCountString(any(), any()) } returns "1/1"

        activity = mockk(relaxed = true)
        config = mockk(relaxed = true)
        every { config.browser.adBlock } returns false
        every { config.tab.savedAlbumInfoList } returns emptyList()

        mainContentLayout = mockk(relaxed = true)
        state = BrowserState().apply {
            this.mainContentLayout = this@TabManagerCrashRecoveryTest.mainContentLayout
            progressBar = mockk(relaxed = true)
            progressBarVertical = mockk(relaxed = true)
            composeToolbarViewController = mockk(relaxed = true)
            fabImageViewController = mockk(relaxed = true)
            statusbarViewController = mockk(relaxed = true)
        }
        browserContainer = BrowserContainer()
        uiHandler = mockk(relaxed = true)
        createdWebViews.clear()
        foreground = true
        nowMs = 20_000L
    }

    @After
    fun tearDown() {
        unmockkStatic(EBToast::class)
        unmockkObject(ViewUnit)
    }

    private fun newTabManager(): TabManager = TabManager(
        activity = activity,
        config = config,
        state = state,
        browserContainer = browserContainer,
        albumViewModel = mockk(relaxed = true),
        bookmarkManager = mockk(relaxed = true),
        externalSearchViewModel = mockk(relaxed = true),
        createWebView = {
            mockWebView().also { createdWebViews.add(it) }
        },
        createTouchListener = { mockk(relaxed = true) },
        keyHandlerSetWebView = {},
        addHistoryAction = { _, _ -> },
        adFilterProvider = { mockk(relaxed = true) },
        updateLanguageLabel = {},
        isActivityForeground = { foreground },
        clock = { nowMs },
        uiHandler = uiHandler,
    )

    private fun mockWebView(
        url: String = "",
        title: String = "",
        incognito: Boolean = false,
        parent: ViewGroup? = null,
    ): EBWebView {
        val wv = mockk<EBWebView>(relaxed = true)
        var currentAlbum = Album(wv, null).apply {
            albumTitle = title
            isLoaded = url.isNotEmpty()
        }
        var currentIncognito = incognito
        var currentInitUrl = ""
        every { wv.album } answers { currentAlbum }
        every { wv.album = any() } answers { currentAlbum = firstArg() }
        every { wv.albumUrl } returns url
        every { wv.initAlbumUrl } answers { currentInitUrl }
        every { wv.initAlbumUrl = any() } answers { currentInitUrl = firstArg() }
        every { wv.albumTitle } answers { currentAlbum.albumTitle }
        every { wv.albumTitle = any() } answers { currentAlbum.albumTitle = firstArg() }
        every { wv.incognito } answers { currentIncognito }
        every { wv.incognito = any() } answers { currentIncognito = firstArg() }
        every { wv.isTranslatePage } returns false
        every { wv.isAIPage } returns false
        every { wv.parent } returns parent
        return wv
    }

    @Test
    fun `background renderer kill parks current tab lazily without creating WebView or toast`() {
        foreground = false
        val parent = mockk<ViewGroup>(relaxed = true)
        val crashed = mockWebView(
            url = "https://example.com/article",
            title = "Article",
            incognito = true,
            parent = parent,
        )
        val originalAlbum = crashed.album
        browserContainer.add(crashed)
        state.currentAlbumController = crashed
        state.ebWebView = crashed

        val tabManager = newTabManager()
        assertTrue(tabManager.recoverCrashedTab(crashed))

        verify(exactly = 1) { parent.removeView(crashed) }
        verify(exactly = 1) { crashed.destroy() }
        assertTrue(createdWebViews.isEmpty())
        verify(exactly = 0) { EBToast.show(any(), any<Int>()) }

        val parked = state.currentAlbumController as LazyAlbumController
        assertSame(parked, browserContainer[0])
        assertSame(originalAlbum, parked.album)
        assertFalse(originalAlbum.isLoaded)
        assertEquals("https://example.com/article", parked.initAlbumUrl)
        assertEquals("Article", parked.albumTitle)
        assertTrue(parked.incognito)
    }

    @Test
    fun `recoverDeferredCurrentTab materializes parked tab and resumes timers without toast`() {
        foreground = false
        val crashed = mockWebView(
            url = "https://example.com/article",
            title = "Article",
            incognito = true,
        )
        val originalAlbum = crashed.album
        browserContainer.add(crashed)
        state.currentAlbumController = crashed
        state.ebWebView = crashed

        val tabManager = newTabManager()
        tabManager.recoverCrashedTab(crashed)

        foreground = true
        val replacement = tabManager.recoverDeferredCurrentTab()

        assertSame(createdWebViews.single(), replacement)
        assertSame(replacement, browserContainer[0])
        assertSame(replacement, state.currentAlbumController)
        assertSame(replacement, state.ebWebView)
        assertSame(originalAlbum, replacement!!.album)
        assertEquals("https://example.com/article", replacement.initAlbumUrl)
        assertTrue(replacement.incognito)
        verify(exactly = 1) { replacement.resumeTimers() }
        verify(exactly = 1) { replacement.activate() }
        verify(exactly = 0) { EBToast.show(any(), any<Int>()) }

        // Already materialized — second call is a no-op.
        assertNull(tabManager.recoverDeferredCurrentTab())
    }

    @Test
    fun `foreground renderer kill rebuilds active tab immediately and shows toast`() {
        foreground = true
        val crashed = mockWebView(url = "https://example.com/video", title = "Video")
        browserContainer.add(crashed)
        state.currentAlbumController = crashed
        state.ebWebView = crashed

        val tabManager = newTabManager()
        assertTrue(tabManager.recoverCrashedTab(crashed))

        val replacement = createdWebViews.single()
        assertSame(replacement, state.currentAlbumController)
        assertSame(replacement, state.ebWebView)
        verify(exactly = 1) { crashed.destroy() }
        verify(exactly = 1) { replacement.loadUrl("https://example.com/video") }
        verify(exactly = 1) { EBToast.show(activity, R.string.page_crashed_reloading) }
    }

    @Test
    fun `foreground crash loop suppresses reload and toast on quick second death`() {
        foreground = true
        val first = mockWebView(url = "https://example.com/crash", title = "Crash")
        browserContainer.add(first)
        state.currentAlbumController = first
        state.ebWebView = first

        val tabManager = newTabManager()
        assertTrue(tabManager.recoverCrashedTab(first))

        val second = createdWebViews.single()
        every { second.albumUrl } returns "https://example.com/crash"
        nowMs += 5_000L

        assertTrue(tabManager.recoverCrashedTab(second))

        val third = createdWebViews[1]
        verify(exactly = 0) { third.loadUrl(any()) }
        verify(exactly = 1) { EBToast.show(activity, R.string.page_crashed_reloading) }
    }

    @Test
    fun `background tab crash parks lazily without WebView creation or toast when foregrounded`() {
        foreground = true
        val backgroundTab = mockWebView(url = "https://example.com/bg", title = "BG")
        val currentTab = mockWebView(url = "https://example.com/fg", title = "FG")
        browserContainer.add(backgroundTab)
        browserContainer.add(currentTab)
        state.currentAlbumController = currentTab
        state.ebWebView = currentTab

        val tabManager = newTabManager()
        assertTrue(tabManager.recoverCrashedTab(backgroundTab))

        assertTrue(browserContainer[0] is LazyAlbumController)
        assertEquals("https://example.com/bg", browserContainer[0].initAlbumUrl)
        assertSame(currentTab, state.currentAlbumController)
        assertTrue(createdWebViews.isEmpty())
        verify(exactly = 1) { backgroundTab.destroy() }
        verify(exactly = 0) { EBToast.show(any(), any<Int>()) }
    }

    @Test
    fun `updateAlbum on deferred current tab materializes without reloading old url`() {
        foreground = false
        val crashed = mockWebView(url = "https://example.com/old", title = "Old")
        browserContainer.add(crashed)
        state.currentAlbumController = crashed
        state.ebWebView = crashed

        val tabManager = newTabManager()
        tabManager.recoverCrashedTab(crashed)

        foreground = true
        tabManager.updateAlbum("https://example.com/new")

        val replacement = createdWebViews.single()
        assertEquals("", replacement.initAlbumUrl)
        verify(exactly = 1) { replacement.resumeTimers() }
        verify(exactly = 1) { replacement.loadUrl("https://example.com/new") }
        verify(exactly = 0) { replacement.loadUrl("https://example.com/old") }
    }
}
