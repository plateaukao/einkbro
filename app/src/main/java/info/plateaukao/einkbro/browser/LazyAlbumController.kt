package info.plateaukao.einkbro.browser

import info.plateaukao.einkbro.view.Album

/**
 * A tab without a live WebView — either restored from the previous session or
 * parked after its renderer died while backgrounded. It keeps its [Album]
 * (slot, title, favicon) in the tab list; TabManager creates the real EBWebView
 * on activation/resume and hands this controller's [Album] over to it.
 */
class LazyAlbumController(
    title: String,
    url: String,
    albumCallback: AlbumCallback?,
    existingAlbum: Album? = null,
    val incognito: Boolean = false,
) : AlbumController {
    override val album: Album = existingAlbum?.also {
        it.attachController(this)
        it.isLoaded = false
    } ?: Album(this, albumCallback)

    override var albumTitle: String = title
        set(value) {
            field = value
            album.albumTitle = value
        }

    // No page is loaded yet; consumers fall back to initAlbumUrl.
    override val albumUrl: String = ""
    override var initAlbumUrl: String = url

    override var isTranslatePage: Boolean = false
    override var isAIPage: Boolean = false

    init {
        album.albumTitle = title
    }

    override fun activate() = album.activate()
    override fun deactivate() = album.deactivate()
    override fun pauseWebView() {}
    override fun resumeWebView() {}
}
