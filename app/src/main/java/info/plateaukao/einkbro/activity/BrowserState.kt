package info.plateaukao.einkbro.activity

import android.graphics.Point
import android.widget.FrameLayout
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import info.plateaukao.einkbro.browser.AlbumController
import info.plateaukao.einkbro.view.CenterExpandProgressBar
import info.plateaukao.einkbro.view.EBWebView
import info.plateaukao.einkbro.view.MainActivityLayout
import info.plateaukao.einkbro.view.TranslationPanelView
import info.plateaukao.einkbro.view.viewControllers.ComposeToolbarViewController
import info.plateaukao.einkbro.view.viewControllers.FabImageViewController
import info.plateaukao.einkbro.view.viewControllers.StatusbarViewController

/**
 * Shared mutable state for BrowserActivity and its delegates.
 * Replaces the provider/setter lambdas that were passed to each delegate individually.
 */
class BrowserState {
    var isWebApp: Boolean = false
    lateinit var ebWebView: EBWebView
    val isWebViewInitialized: Boolean get() = ::ebWebView.isInitialized && !ebWebView.isWebViewDestroyed
    lateinit var binding: MainActivityLayout

    var currentAlbumController: AlbumController? = null
    var searchOnSite: Boolean = false
    var longPressPoint: Point = Point(0, 0)

    lateinit var mainContentLayout: FrameLayout
    lateinit var swipeRefreshLayout: SwipeRefreshLayout
    lateinit var translationPanelView: TranslationPanelView
    lateinit var progressBar: CenterExpandProgressBar
    lateinit var progressBarVertical: CenterExpandProgressBar
    lateinit var composeToolbarViewController: ComposeToolbarViewController
    lateinit var fabImageViewController: FabImageViewController
    lateinit var statusbarViewController: StatusbarViewController
}
