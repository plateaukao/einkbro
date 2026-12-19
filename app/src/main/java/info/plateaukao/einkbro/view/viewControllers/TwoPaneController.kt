package info.plateaukao.einkbro.view.viewControllers

import android.app.Activity
import android.net.Uri
import android.view.View.GONE
import android.view.View.INVISIBLE
import android.view.View.VISIBLE
import android.view.ViewGroup
import android.widget.RelativeLayout
import android.app.AlertDialog
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.LifecycleCoroutineScope
import info.plateaukao.einkbro.R
import info.plateaukao.einkbro.view.TranslationPanelView
import info.plateaukao.einkbro.preference.ChatGPTActionInfo
import info.plateaukao.einkbro.preference.ConfigManager
import info.plateaukao.einkbro.preference.TranslationMode
import info.plateaukao.einkbro.preference.toggle
import info.plateaukao.einkbro.unit.BrowserUnit
import info.plateaukao.einkbro.unit.ViewUnit
import info.plateaukao.einkbro.unit.ViewUnit.dp
import info.plateaukao.einkbro.util.TranslationLanguage
import info.plateaukao.einkbro.view.EBToast
import info.plateaukao.einkbro.view.EBWebView
import info.plateaukao.einkbro.view.EBWebView.OnScrollChangeListener
import info.plateaukao.einkbro.view.Orientation
import info.plateaukao.einkbro.view.TwoPaneLayout
import info.plateaukao.einkbro.view.dialog.TranslationLanguageDialog
import info.plateaukao.einkbro.viewmodel.TRANSLATE_API
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import info.plateaukao.einkbro.view.ThemedBorders
import info.plateaukao.einkbro.view.withThemedFrame

class TwoPaneController(
    private val activity: Activity,
    private val lifecycleScope: LifecycleCoroutineScope,
    private val translationPanel: TranslationPanelView,
    private val twoPaneLayout: TwoPaneLayout,
    private val showTranslationAction: () -> Unit,
    private val onTranslationClosed: () -> Unit,
    private val loadTranslationUrl: (String) -> Unit,
    private val translateByParagraph: (TRANSLATE_API, EBWebView) -> Unit,
    private val translateByScreen: () -> Unit,
) : KoinComponent {
    private val config: ConfigManager by inject()
    private var isWebViewCreated = false
    private val webView: EBWebView by lazy {
        isWebViewCreated = true
        EBWebView(activity, null).apply {
            shouldHideTranslateContext = true
            setScrollChangeListener(object : OnScrollChangeListener {
                override fun onScrollChange(scrollY: Int, oldScrollY: Int) {
                    if (kotlin.math.abs(scrollY - oldScrollY) > 10) {
                        hideControlButtons()
                    }
                }
            })
        }
    }

    private var isWebViewAdded: Boolean = false

    init {
        twoPaneLayout.setOrientation(config.translation.translationOrientation)
        if (config.translation.translationPanelSwitched) twoPaneLayout.post {
            twoPaneLayout.switchPanels()
        }


        translationPanel.translationFontPlus.setOnClickListener { increaseFontSize() }
        translationPanel.translationFontMinus.setOnClickListener { decreaseFontSize() }

        translationPanel.translationClose.setOnClickListener {
            toggleTranslationWindow(
                false, onTranslationClosed
            )
        }
        translationPanel.translationClose.setOnLongClickListener {
            hideControlButtons()
            true
        }

        translationPanel.translationOrientation.setImageResource(
            if (twoPaneLayout.getOrientation() == Orientation.Vertical) R.drawable.ic_split_screen
            else R.drawable.ic_split_screen_vertical
        )

        translationPanel.translationOrientation.setOnClickListener {
            val orientation =
                if (twoPaneLayout.getOrientation() == Orientation.Vertical) Orientation.Horizontal else Orientation.Vertical
            setOrientation(orientation)
        }

        translationPanel.translationOrientation.setOnLongClickListener {
            config.translation::translationPanelSwitched.toggle()
            twoPaneLayout.switchPanels()
            true
        }

        translationPanel.linkHere.setOnClickListener {
            config.translation::twoPanelLinkHere.toggle()
            updateLinkHereView(config.translation.twoPanelLinkHere)
        }
        updateLinkHereView(config.translation.twoPanelLinkHere)

        translationPanel.syncScroll.setOnClickListener {
            config.translation::translationScrollSync.toggle()
            updateSyncScrollView(config.translation.translationScrollSync)
        }
        updateSyncScrollView(config.translation.translationScrollSync)

        translationPanel.expandedButton.setOnClickListener { showControlButtons() }

        val languageView = translationPanel.translationLanguage
        ViewUnit.updateLanguageLabel(languageView, config.translation.translationLanguage)
        translationPanel.translationLanguage.setOnClickListener {
            lifecycleScope.launch {
                val translationLanguage =
                    TranslationLanguageDialog(activity).show() ?: return@launch
                ViewUnit.updateLanguageLabel(languageView, translationLanguage)
                translateWithNewLanguage(translationLanguage)
            }
        }
    }

    fun getSecondWebView(): EBWebView = webView

    private fun hideControlButtons() {
        translationPanel.controlsContainer.visibility = INVISIBLE
        translationPanel.expandedButton.visibility = VISIBLE
    }

    private fun showControlButtons() {
        translationPanel.controlsContainer.visibility = VISIBLE
        translationPanel.expandedButton.visibility = INVISIBLE
    }

    private fun translateWithNewLanguage(translationLanguage: TranslationLanguage) {
        val uri = Uri.parse(webView.url)
        val newUri = uri.removeQueryParam("_x_tr_tl").buildUpon()
            .appendQueryParameter("_x_tr_tl", translationLanguage.value) // source language
            .build()
        webView.loadUrl(newUri.toString())
    }

    private fun Uri.removeQueryParam(key: String): Uri {
        val builder = buildUpon().clearQuery()

        queryParameterNames.filter { it != key }
            .onEach { builder.appendQueryParameter(it, getQueryParameter(it)) }

        return builder.build()
    }

    private fun showSecondPane() {
        if (!isWebViewAdded) {
            addWebView()
            isWebViewAdded = true
        }

        translationPanel.translationLanguage.visibility = GONE
        translationPanel.linkHere.visibility = VISIBLE
        twoPaneLayout.shouldShowSecondPane = true
    }

    fun showSecondPaneWithData(data: String) {
        showSecondPane()
        webView.detachAiPage()
        webView.loadData(data, "text/html", "utf-8")
    }

    fun showSecondPaneWithUrl(url: String) {
        showSecondPane()
        webView.detachAiPage()
        webView.loadUrl(url)
    }

    fun showSecondPaneAsAi(webContent: String, webTitle: String, webUrl: String) {
        showSecondPane()
        webView.setupAiPage(lifecycleScope, webContent, webTitle, webUrl)
        translationPanel.controlsContainer.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin = 55.dp(activity)
        }
        translationPanel.expandedButton.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin = 55.dp(activity)
        }
    }

    suspend fun runGptAction(action: ChatGPTActionInfo) = webView.runGptAction(action)

    fun hideSecondPane() {
        toggleTranslationWindow(false)
        webView.detachAiPage()
    }

    fun isSecondPaneDisplayed(): Boolean = twoPaneLayout.shouldShowSecondPane

    fun showTranslation(webView: EBWebView) {
        val mode = config.getTranslationMode(webView.url.orEmpty())
        when (mode) {
            TranslationMode.GOOGLE_URL -> launchTranslateWindow(webView.url.toString())
            TranslationMode.GOOGLE_IN_PLACE -> webView.addGoogleTranslation()

            TranslationMode.TRANSLATE_BY_PARAGRAPH -> translateByParagraph(TRANSLATE_API.GOOGLE, webView)
            TranslationMode.DEEPL_BY_PARAGRAPH -> translateByParagraph(TRANSLATE_API.DEEPL, webView)
            TranslationMode.OPENAI_BY_PARAGRAPH -> translateByParagraph(TRANSLATE_API.OPENAI, webView)
            TranslationMode.GEMINI_BY_PARAGRAPH -> translateByParagraph(TRANSLATE_API.GEMINI, webView)

            TranslationMode.PAPAGO_TRANSLATE_BY_SCREEN -> translateByScreen()

            TranslationMode.OPENAI_IN_PLACE -> translateInPlaceReplace(TRANSLATE_API.OPENAI, webView)
            TranslationMode.GEMINI_IN_PLACE -> translateInPlaceReplace(TRANSLATE_API.GEMINI, webView)
        }
    }

    private fun translateInPlaceReplace(translateApi: TRANSLATE_API, webView: EBWebView) {
        webView.translateApi = translateApi
        webView.translateByParagraphInPlaceReplace()
    }

    fun scrollChange(offset: Int) {
        if (config.translation.translationScrollSync) {
            webView.scrollBy(0, offset)
            webView.scrollY = kotlin.math.max(0, webView.scrollY)
        }
    }

    private fun setOrientation(orientation: Orientation) {
        config.translation.translationOrientation = orientation
        twoPaneLayout.setOrientation(orientation)
        translationPanel.translationOrientation.setImageResource(
            if (twoPaneLayout.getOrientation() == Orientation.Vertical) R.drawable.ic_split_screen
            else R.drawable.ic_split_screen_vertical
        )
    }

    private fun updateSyncScrollView(shouldSyncScroll: Boolean = false) {
        val view = translationPanel.syncScroll
        view.background =
            if (shouldSyncScroll) ThemedBorders.selectedPanel(view.context)
            else ThemedBorders.panel(view.context)
    }

    private fun updateLinkHereView(shouldLinkHere: Boolean = false) {
        val view = translationPanel.linkHere
        view.background =
            if (shouldLinkHere) ThemedBorders.selectedPanel(view.context)
            else ThemedBorders.panel(view.context)
    }

    private fun launchTranslateWindow(text: String) {
        if (text == "null") {
            EBToast.showShort(activity, "Translation does not work for this page.")
            return
        }

        // webview cases: google, papago
        if (!isWebViewAdded) {
            addWebView()
            isWebViewAdded = true
        }

        translationPanel.linkHere.visibility = GONE
        translationPanel.translationLanguage.visibility =
            if (config.translation.translationMode == TranslationMode.GOOGLE_URL) VISIBLE else GONE

        twoPaneLayout.shouldShowSecondPane = true

        // handle translate url
        if (config.translation.translationMode == TranslationMode.GOOGLE_URL) {
            translateUrl(buildGUrlTranslateUrl(text))
            return
        }

    }

    fun showTranslationConfigDialog(translateDirectly: Boolean) {
        val enumValues: List<TranslationMode> = TranslationMode.entries.toMutableList().apply {
            if (config.ai.imageApiKey.isBlank()) {
                remove(TranslationMode.PAPAGO_TRANSLATE_BY_SCREEN)
            }
        }

        val translationModeArray =
            enumValues.map { activity.getString(it.labelResId) }.toTypedArray()
        val valueArray = enumValues.map { it.ordinal }
        val selected = valueArray.indexOf(config.translation.translationMode.ordinal)
        AlertDialog.Builder(activity, R.style.TouchAreaDialog).apply {
            setTitle(context.getString(R.string.translation_mode))
            setSingleChoiceItems(translationModeArray, selected) { dialog, which ->
                dialog.dismiss()
                config.translation.translationMode = enumValues[which]
                if (translateDirectly) showTranslationAction.invoke()
            }
        }.create().also {
            it.withThemedFrame()
            it.show()
            it.window?.setLayout(300.dp(activity), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun String.purify(): String =
        this.replace("\\u003C", "<").replace("\\n", "\n").replace("\\t", "  ").replace("\\\"", "\"")

    private fun translateUrl(url: String) {
        webView.loadUrl(url)
    }

    private fun addWebView(): EBWebView {
        val params: RelativeLayout.LayoutParams = RelativeLayout.LayoutParams(
            RelativeLayout.LayoutParams.MATCH_PARENT, RelativeLayout.LayoutParams.MATCH_PARENT
        )
        translationPanel.addView(webView, 0, params)

        return webView
    }

    // The second-pane WebView holds the activity; without this it leaks the
    // whole activity across recreate() (e.g. dark-mode toggle).
    fun destroy() {
        if (!isWebViewCreated) return
        translationPanel.removeView(webView)
        webView.destroy()
    }

    private fun buildGUrlTranslateUrl(url: String): String {
        val uri = Uri.parse(url)
        val newUri = uri.buildUpon().scheme("https")
            .authority(uri.authority?.replace(".", "-") + ".translate.goog")
            .appendQueryParameter("_x_tr_sl", "auto")
            .appendQueryParameter("_x_tr_tl", config.translation.translationLanguage.value) // source language
            .appendQueryParameter("_x_tr_pto", "ajax,elem") // target language
            .build()
        return newUri.toString()
    }

    private fun buildGTranslateUrl(text: String): String {
        val shortenedText: String = if (text.length > TRANSLATION_TEXT_THRESHOLD) text.substring(
            0, TRANSLATION_TEXT_THRESHOLD
        ) else text
        val uri = Uri.Builder().scheme("https").authority("translate.google.com")
            .appendQueryParameter("text", shortenedText)
            .appendQueryParameter("sl", "auto") // source language
            .appendQueryParameter("tl", "jp") // target language
            .build()
        return uri.toString()
    }


    private fun toggleTranslationWindow(
        isEnabled: Boolean, onTranslationClosed: () -> Unit = {},
    ) {
        if (!isEnabled) {
            webView.loadUrl(BrowserUnit.URL_ABOUT_BLANK)
            twoPaneLayout.shouldShowSecondPane = false
            onTranslationClosed()
            translationPanel.controlsContainer.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = 0.dp(activity)
            }
            translationPanel.expandedButton.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = 0.dp(activity)
            }
        }
    }

    private fun increaseFontSize() {
        webView.settings.textZoom += 20
    }

    private fun decreaseFontSize() {
        if (webView.settings.textZoom > 20) webView.settings.textZoom -= 20
    }

    companion object {
        private const val TRANSLATION_TEXT_THRESHOLD = 800
    }
}