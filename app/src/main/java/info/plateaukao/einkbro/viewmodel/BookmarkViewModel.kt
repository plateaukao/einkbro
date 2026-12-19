package info.plateaukao.einkbro.viewmodel

import android.graphics.Bitmap
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import info.plateaukao.einkbro.database.Bookmark
import info.plateaukao.einkbro.database.BookmarkManager
import info.plateaukao.einkbro.unit.FaviconFetcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.Stack

class BookmarkViewModel(private val bookmarkManager: BookmarkManager) : ViewModel(), KoinComponent {

    private val faviconFetcher: FaviconFetcher by inject()

    /** Bumped when a stored icon changes so remembered bitmaps re-read the store. */
    var faviconVersion: MutableState<Int> = mutableStateOf(0)

    private val _uiState = MutableStateFlow<List<Bookmark>>(emptyList())
    val uiState: StateFlow<List<Bookmark>> = _uiState

    private val folderStack: Stack<Bookmark> = Stack<Bookmark>().apply { push(Bookmark("", "")) }

    var currentFolder: MutableState<Bookmark> = mutableStateOf(folderStack.peek())

    init {
        updateUiState()
    }

    private var sortMode = BookmarkManager.SortMode.BY_ORDER

    private var loadJob: Job? = null

    /** Suspends until the most recent folder load has been applied to [uiState]. */
    suspend fun awaitLoaded() {
        loadJob?.join()
    }

    private fun updateUiState() {
        loadJob = viewModelScope.launch {
            val bookmarks = bookmarkManager.getBookmarksByParent(folderStack.peek().id)
            currentFolder.value = folderStack.peek()
            if (sortMode == BookmarkManager.SortMode.BY_ORDER) {
                _uiState.value = bookmarks.sortedBy { bookmark -> bookmark.order }
            } else {
                _uiState.value = bookmarks.sortedBy { bookmark -> bookmark.title }
            }
        }
    }

    fun deleteBookmark(bookmark: Bookmark) {
        viewModelScope.launch {
            bookmarkManager.delete(bookmark)
            updateUiState()
        }
    }

    fun getCachedFavicon(bookmark: Bookmark): Bitmap? =
        bookmarkManager.getCachedFaviconBitmapBy(bookmark.url)

    suspend fun getFaviconAsync(bookmark: Bookmark): Bitmap? =
        bookmarkManager.findFaviconBitmapByAsync(bookmark.url)

    /** Re-fetches the site's icon and replaces the stored one; [onDone] gets whether one was found. */
    fun refreshFavicon(bookmark: Bookmark, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val found = faviconFetcher.refresh(bookmark.url) != null
            if (found) faviconVersion.value++
            onDone(found)
        }
    }

    fun toRootFolder() {
        while (folderStack.size > 1) {
            folderStack.pop()
        }
        updateUiState()
    }

    fun outOfFolder() {
        if (folderStack.size > 1) {
            folderStack.pop()
            updateUiState()
        }
    }

    fun intoFolder(bookmark: Bookmark) {
        folderStack.push(bookmark)
        updateUiState()
    }

    fun insertBookmark(bookmark: Bookmark, doneAction: (() -> Unit)? = null) {
        viewModelScope.launch {
            bookmarkManager.insert(bookmark)
            updateUiState()
            doneAction?.invoke()
        }
    }

    fun updateBookmarksOrder(bookmarks: List<Bookmark>) {
        viewModelScope.launch {
            bookmarkManager.updateBookmarksOrder(bookmarks)
            sortMode = BookmarkManager.SortMode.BY_ORDER
            updateUiState()
        }
    }

    suspend fun insertDirectory(title: String, parentId: Int = 0) {
        bookmarkManager.insert(
            Bookmark(
                title = title,
                url = "",
                isDirectory = true,
                parent = parentId,
            )
        )
        updateUiState()
    }

    suspend fun getBookmarkFolders(): List<Bookmark> {
        return bookmarkManager.getBookmarkFolders()
    }
}

class BookmarkViewModelFactory(private val bookmarkManager: BookmarkManager) :
    ViewModelProvider.NewInstanceFactory() {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        BookmarkViewModel(bookmarkManager) as T
}