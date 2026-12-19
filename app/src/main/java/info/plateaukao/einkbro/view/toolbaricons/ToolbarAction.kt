package info.plateaukao.einkbro.view.toolbaricons

import androidx.compose.material.icons.Icons
import info.plateaukao.einkbro.view.compose.icons.automirrored.outlined.Article
import info.plateaukao.einkbro.view.compose.icons.automirrored.outlined.Chat
import info.plateaukao.einkbro.view.compose.icons.automirrored.outlined.ChromeReaderMode
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import info.plateaukao.einkbro.view.compose.icons.automirrored.outlined.RotateRight
import info.plateaukao.einkbro.view.compose.icons.automirrored.outlined.Segment
import info.plateaukao.einkbro.view.compose.icons.automirrored.outlined.Toc
import info.plateaukao.einkbro.view.compose.icons.outlined.AccessTime
import info.plateaukao.einkbro.view.compose.icons.outlined.Bookmarks
import info.plateaukao.einkbro.view.compose.icons.outlined.CancelPresentation
import info.plateaukao.einkbro.view.compose.icons.outlined.DesktopWindows
import info.plateaukao.einkbro.view.compose.icons.outlined.Download
import info.plateaukao.einkbro.view.compose.icons.outlined.Extension
import info.plateaukao.einkbro.view.compose.icons.outlined.FolderCopy
import info.plateaukao.einkbro.view.compose.icons.outlined.FormatSize
import info.plateaukao.einkbro.view.compose.icons.outlined.Fullscreen
import info.plateaukao.einkbro.view.compose.icons.outlined.GTranslate
import androidx.compose.material.icons.outlined.Info
import info.plateaukao.einkbro.view.compose.icons.outlined.InvertColors
import info.plateaukao.einkbro.view.compose.icons.outlined.LibraryAdd
import info.plateaukao.einkbro.view.compose.icons.outlined.LooksOne
import androidx.compose.material.icons.outlined.Menu
import info.plateaukao.einkbro.view.compose.icons.outlined.Minimize
import info.plateaukao.einkbro.view.compose.icons.outlined.ModeEdit
import info.plateaukao.einkbro.view.compose.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import info.plateaukao.einkbro.view.compose.icons.outlined.SpaceBar
import info.plateaukao.einkbro.view.compose.icons.outlined.Straighten
import info.plateaukao.einkbro.view.compose.icons.outlined.Swipe
import info.plateaukao.einkbro.view.compose.icons.outlined.SwipeVertical
import info.plateaukao.einkbro.view.compose.icons.outlined.TextDecrease
import info.plateaukao.einkbro.view.compose.icons.outlined.TextIncrease
import info.plateaukao.einkbro.view.compose.icons.outlined.TouchApp
import info.plateaukao.einkbro.view.compose.icons.outlined.Translate
import info.plateaukao.einkbro.view.compose.icons.outlined.Upload
import info.plateaukao.einkbro.view.compose.icons.outlined.ViewColumn
import androidx.compose.ui.graphics.vector.ImageVector
import info.plateaukao.einkbro.R

enum class ToolbarAction(
    val iconResId: Int = 0,
    val imageVector: ImageVector? = null,
    val titleResId: Int,
    val iconActiveInfo: IconActiveInfo = IconActiveInfo(isActivable = false),
    val isAddable: Boolean = true,
) {
    Title(imageVector = Icons.Outlined.Info, titleResId = R.string.toolbar_title), // 0
    Back(imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft, titleResId = R.string.back),
    Refresh(
        imageVector = Icons.Outlined.Refresh,
        titleResId = R.string.refresh,
        iconActiveInfo = IconActiveInfo(true, R.drawable.ic_stop, R.drawable.icon_refresh)
    ),
    Touch(
        imageVector = Icons.Outlined.TouchApp,
        titleResId = R.string.touch_turn_page,
        iconActiveInfo = IconActiveInfo(
            true,
            R.drawable.ic_touch_enabled,
            R.drawable.ic_touch_disabled
        )
    ),
    PageUp(imageVector = Icons.Outlined.Upload, titleResId = R.string.page_up),
    PageDown(imageVector = Icons.Outlined.Download, titleResId = R.string.page_down),
    TabCount(imageVector = Icons.Outlined.LooksOne, titleResId = R.string.tab_preview),
    Font(imageVector = Icons.Outlined.FormatSize, titleResId = R.string.font_size),
    Settings(imageVector = Icons.Outlined.Menu, titleResId = R.string.settings),
    Bookmark(imageVector = Icons.Outlined.Bookmarks, titleResId = R.string.bookmarks),
    IconSetting(imageVector = Icons.Outlined.Straighten, titleResId = R.string.toolbars),
    VerticalLayout(imageVector = Icons.Outlined.ViewColumn, titleResId = R.string.vertical_read),
    ReaderMode(imageVector = Icons.AutoMirrored.Outlined.ChromeReaderMode, titleResId = R.string.reader_mode),
    BoldFont(
        iconResId = R.drawable.ic_bold_font,
        titleResId = R.string.bold_font,
        iconActiveInfo = IconActiveInfo(
            true,
            R.drawable.ic_bold_font_active,
            R.drawable.ic_bold_font
        )
    ),
    IncreaseFont(imageVector = Icons.Outlined.TextIncrease, titleResId = R.string.font_size_increase),
    DecreaseFont(imageVector = Icons.Outlined.TextDecrease, titleResId = R.string.font_size_decrease),
    FullScreen(imageVector = Icons.Outlined.Fullscreen, titleResId = R.string.fullscreen),
    Forward(imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight, titleResId = R.string.forward),
    RotateScreen(imageVector = Icons.AutoMirrored.Outlined.RotateRight, titleResId = R.string.rotate),
    Translation(imageVector = Icons.Outlined.Translate, titleResId = R.string.translate),
    CloseTab(imageVector = Icons.Outlined.CancelPresentation, titleResId = R.string.close_tab),
    InputUrl(imageVector = Icons.Outlined.ModeEdit, titleResId = R.string.input_url),
    NewTab(imageVector = Icons.Outlined.LibraryAdd, titleResId = R.string.open_new_tab),
    Desktop(
        imageVector = Icons.Outlined.DesktopWindows,
        titleResId = R.string.desktop_mode,
        iconActiveInfo = IconActiveInfo(
            true,
            R.drawable.icon_desktop_activate,
            R.drawable.icon_desktop
        )
    ),
    TOC(imageVector = Icons.AutoMirrored.Outlined.Toc, titleResId = R.string.title_in_toc, isAddable = false),
    Search(imageVector = Icons.Outlined.Search, titleResId = R.string.setting_title_search),
    DuplicateTab(imageVector = Icons.Outlined.FolderCopy, titleResId = R.string.duplicate_tab),
    Tts(
        imageVector = Icons.Outlined.RecordVoiceOver,
        titleResId = R.string.menu_tts,
        iconActiveInfo = IconActiveInfo(
            true,
            R.drawable.ic_tts,
            R.drawable.ic_voice_off
        )
    ),
    PageInfo(iconResId = R.drawable.ic_page_count, titleResId = R.string.page_count),
    GoogleInPlace(
        imageVector = Icons.Outlined.GTranslate,
        titleResId = R.string.google_in_place
    ),
    TranslateByParagraph(
        imageVector = Icons.AutoMirrored.Outlined.Segment,
        titleResId = R.string.inter_translate
    ),
    MoveToBackground(
        imageVector = Icons.Outlined.Minimize,
        titleResId = R.string.move_to_background
    ),
    TouchDirectionUpDown(
        imageVector = Icons.Outlined.SwipeVertical,
        titleResId = R.string.switch_touch_area_action_short,
        iconActiveInfo = IconActiveInfo(
            true,
            R.drawable.ic_touch_direction_up,
            R.drawable.ic_touch_direction_down
        )
    ),
    TouchDirectionLeftRight(
        imageVector = Icons.Outlined.Swipe,
        titleResId = R.string.switch_touch_area_action_short,
        iconActiveInfo = IconActiveInfo(
            true,
            R.drawable.ic_touch_direction_left,
            R.drawable.ic_touch_direction_right
        )
    ),
    Time(
        imageVector = Icons.Outlined.AccessTime,
        titleResId = R.string.toolbar_time,
    ),
    Spacer1(
        imageVector = Icons.Outlined.SpaceBar,
        titleResId = R.string.expand_space,
    ),
    Spacer2(
        imageVector = Icons.Outlined.SpaceBar,
        titleResId = R.string.expand_space,
    ),
    ShareLink(
        imageVector = Icons.Outlined.Share,
        titleResId = R.string.menu_share_link,
    ),
    SaveEpub(
        imageVector = Icons.AutoMirrored.Outlined.Article,
        titleResId = R.string.menu_save_epub,
    ),
    InvertColor(
        imageVector = Icons.Outlined.InvertColors,
        titleResId = R.string.menu_invert_color,
    ),
    ChatWithWeb(
        imageVector = Icons.AutoMirrored.Outlined.Chat,
        titleResId = R.string.chat_with_web,
    ),
    PageAi(
        iconResId = R.drawable.ic_robot,
        titleResId = R.string.page_ai,
    ),
    AudioOnly(
        iconResId = R.drawable.ic_audio_only_off,
        titleResId = R.string.audio_only_mode,
        iconActiveInfo = IconActiveInfo(
            true,
            R.drawable.ic_audio_only_on,
            R.drawable.ic_audio_only_off
        )
    ),
    // New entries must be appended: ordinals are persisted in toolbar configs.
    Userscript(
        imageVector = Icons.Outlined.Extension,
        titleResId = R.string.setting_title_userscripts,
    );


    companion object {
        fun fromOrdinal(value: Int) = entries[value]
        val defaultActionsForPhone: List<ToolbarAction> = listOf(
            NewTab,
            Touch,
            ReaderMode,
            Refresh,
            Back,
            Bookmark,
            TabCount,
            InputUrl,
            Settings,
        )
        val defaultActions: List<ToolbarAction> = listOf(
            Title,
            NewTab,
            Touch,
            ReaderMode,
            Refresh,
            Back,
            Bookmark,
            TabCount,
            Settings,
        )
        val defaultReaderActions: List<ToolbarAction> = listOf(
            RotateScreen,
            FullScreen,
            BoldFont,
            Font,
            Touch,
            TOC,
            PageInfo,
            Settings,
            CloseTab,
        )
    }

    fun getCurrentResId(state: Boolean): Int =
        if (iconActiveInfo.isActivable) {
            if (state) iconActiveInfo.activeResId else iconActiveInfo.inactiveResId
        } else {
            iconResId
        }
}

data class IconActiveInfo(
    val isActivable: Boolean = false,
    val activeResId: Int = 0,
    val inactiveResId: Int = 0,
)

// Immutable so lists of it compare structurally: mutableStateOf can dedup
// no-op rebuilds and Compose strong skipping can skip unchanged icons.
data class ToolbarActionInfo(
    val toolbarAction: ToolbarAction,
    val state: Boolean = false,
) {
    fun getCurrentResId(): Int = toolbarAction.getCurrentResId(state)
}
