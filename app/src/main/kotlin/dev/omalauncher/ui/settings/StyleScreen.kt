package dev.omalauncher.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.annotation.StringRes
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.omalauncher.R
import dev.omalauncher.Runtime
import dev.omalauncher.SmartCategories
import dev.omalauncher.system.WEB_SEARCHES
import dev.omalauncher.linux.LauncherFont
import dev.omalauncher.linux.LinuxState
import dev.omalauncher.linux.TerminalFont
import dev.omalauncher.linux.TerminalText
import dev.omalauncher.terminal.TerminalLibrary
import dev.omalauncher.theme.OmarchyTheme
import dev.omalauncher.theme.Setting
import dev.omalauncher.theme.Style
import dev.omalauncher.theme.StyleStore
import dev.omalauncher.theme.ThemeDirs
import dev.omalauncher.theme.ThemeDownload
import dev.omalauncher.theme.ThemeStore
import dev.omalauncher.theme.Toml
import dev.omalauncher.widgets.WidgetEngine
import dev.omalauncher.widgets.editWidgetCommand
import java.io.File
import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.omalauncher.ui.ActionsRow
import dev.omalauncher.ui.BelowAnchorStart
import dev.omalauncher.ui.BracketAction
import dev.omalauncher.ui.ChoicePopup
import dev.omalauncher.ui.ConfirmDialog
import dev.omalauncher.ui.Corners
import dev.omalauncher.ui.EdgeGap
import dev.omalauncher.ui.Glyph
import dev.omalauncher.ui.HomeGap
import dev.omalauncher.ui.LauncherStyle
import dev.omalauncher.ui.LeftToRight
import dev.omalauncher.ui.TextAlignEnd
import dev.omalauncher.ui.Mono
import dev.omalauncher.ui.OverlayPanel
import dev.omalauncher.ui.Palette
import dev.omalauncher.ui.PanelPadding
import dev.omalauncher.ui.Symbol
import dev.omalauncher.ui.TextDialog
import dev.omalauncher.ui.TextSize
import dev.omalauncher.ui.bleed
import dev.omalauncher.ui.decodeSampled
import dev.omalauncher.ui.frame
import dev.omalauncher.ui.hexColor
import dev.omalauncher.ui.home.IconBadge
import dev.omalauncher.ui.home.TileLabel
import dev.omalauncher.ui.home.familiarApps
import dev.omalauncher.ui.home.icons
import dev.omalauncher.ui.home.initials
import dev.omalauncher.ui.home.showsLabel
import dev.omalauncher.ui.home.tileFrame
import dev.omalauncher.ui.home.tileIconSize
import dev.omalauncher.ui.keyStepped
import dev.omalauncher.ui.menuLongPresses
import dev.omalauncher.ui.passesKeys
import dev.omalauncher.ui.tile
import dev.omalauncher.ui.home.barOnHome
import dev.omalauncher.ui.extraKeysRows
import dev.omalauncher.ui.home.name
import dev.omalauncher.ui.unlock

/**
 * Omarchy's Style menu: the theme, its background, how the home screen
 * draws itself and, with Linux, the terminal's text size. Phone build: in
 * tabs along the top ([StyleTab]), or down the side on a wide screen.
 */
@Composable
fun StyleScreen(
    runtime: Runtime,
    onDismiss: () -> Unit,
    /** Opens the community themes over this screen. */
    onBrowse: () -> Unit,
    /** Opens the icon packs over this screen. */
    onIconPacks: () -> Unit,
    /** Opens the agent on keybar.owl or strip.owl. */
    onAgent: (title: String, command: (bin: String) -> String) -> Unit,
) {
    val store = runtime.themes
    val scope = rememberCoroutineScope()
    RescanThemes(store)
    var installOpen by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<OmarchyTheme?>(null) }
    val linux by runtime.bootstrap.state.collectAsState()
    var tab by remember { mutableStateOf(lastStyleTab) }
    // The terminal's only with Linux, whose fonts it lists.
    val tabs = StyleTab.entries.filter { it != StyleTab.Terminal || linux == LinuxState.Installed }
    val shown = tab.takeIf { it in tabs } ?: StyleTab.Theme
    val pick = { t: StyleTab ->
        tab = t
        lastStyleTab = t
    }
    OverlayPanel(stringResource(R.string.style_title), onDismiss) {
        val pane = @Composable { modifier: Modifier ->
            // Each tab opens at its top.
            key(shown) {
                Column(modifier.verticalScroll(rememberScrollState())) {
                    StylePane(
                        shown,
                        runtime,
                        linux,
                        onBrowse = onBrowse,
                        onIconPacks = onIconPacks,
                        onAgent = onAgent,
                        onInstall = {
                            store.clearInstallError()
                            installOpen = true
                        },
                        onRemove = { removing = it },
                    )
                }
            }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            if (maxWidth >= STYLE_PANES_WIDTH) {
                // Side by side, as the store is on a wide screen: the tabs down the side, the one picked beside them.
                Row {
                    Column(Modifier.width(150.dp).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (t in tabs) SideTab(stringResource(t.label), t == shown) { pick(t) }
                    }
                    Box(Modifier.padding(horizontal = 12.dp).width(1.dp).fillMaxHeight().background(Palette.border))
                    pane(Modifier.weight(1f))
                }
            } else {
                Column {
                    // Scrolls under the panel's padding to its frame, as the store's tabs do.
                    Row(Modifier.bleed(PanelPadding).horizontalScroll(rememberScrollState()).padding(horizontal = PanelPadding), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (t in tabs) TabChip(stringResource(t.label), t == shown) { pick(t) }
                    }
                    Spacer(Modifier.height(4.dp))
                    pane(Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
        if (installOpen) {
            TextDialog(
                stringResource(R.string.style_install_theme),
                "",
                stringResource(R.string.style_install),
                hint = stringResource(R.string.style_install_hint),
                onDismiss = { installOpen = false },
            ) { url ->
                installOpen = false
                scope.launch { store.install(url) }
            }
        }
        removing?.let { theme ->
            val builtIn = theme.dirs.size > 1
            ConfirmDialog(
                stringResource(R.string.style_remove_theme_title, theme.title.lowercase()),
                stringResource(if (builtIn) R.string.style_remove_theme_builtin else R.string.style_remove_deleted),
                stringResource(R.string.style_remove),
                onDismiss = { removing = null },
            ) {
                removing = null
                scope.launch { store.remove(theme) }
            }
        }
    }
}

/** The Style screen's tabs, each a pane of its settings. */
private enum class StyleTab(
    @StringRes val label: Int,
) {
    Theme(R.string.phone_style_tab_theme),
    Home(R.string.phone_style_tab_home),
    Drawer(R.string.phone_style_tab_drawer),
    Widgets(R.string.phone_style_tab_widgets),
    Bars(R.string.phone_style_tab_bars),
    Terminal(R.string.phone_style_tab_terminal),
}

/** The tab shown last: Style opens on it again while the launcher runs. */
private var lastStyleTab = StyleTab.Theme

/** How wide the panel's content is when Style's tabs go down the side, the one picked beside them, as the store's grid and page do. */
private val STYLE_PANES_WIDTH = 720.dp

/** One of Style's tabs: the theme and background, home, the drawer, widgets and screens, the system bars, the terminal. */
@Composable
private fun StylePane(
    tab: StyleTab,
    runtime: Runtime,
    linux: LinuxState,
    onBrowse: () -> Unit,
    onIconPacks: () -> Unit,
    onAgent: (title: String, command: (bin: String) -> String) -> Unit,
    onInstall: () -> Unit,
    onRemove: (OmarchyTheme) -> Unit,
) {
    val store = runtime.themes
    val style = runtime.style
    when (tab) {
        StyleTab.Theme -> {
            ThemeSection(store, onBrowse = onBrowse, onInstall = onInstall, onRemove = onRemove)
            store.current?.let { BackgroundSection(store, style, it) }
            if (linux == LinuxState.Installed) {
                // Linux's fonts, which the terminal tab lists too.
                Heading(R.string.phone_style_launcher_widgets_font)
                val fonts = listOf(Style.SYSTEM_FONT) + runtime.terminalFont.families
                val systemFont = stringResource(R.string.style_system_font)
                FontOption(fonts, style.style[Style.FONT], label = { if (it == Style.SYSTEM_FONT) systemFont else it }) { family ->
                    style.update { it.with(Style.FONT, family) }
                }
            }
        }
        // Style choices don't depend on a theme, so they're offered before themes are downloaded too.
        StyleTab.Home -> {
            Flag(R.string.style_icons, R.string.style_monochrome, R.string.style_colored, style, Style.MONOCHROME_ICONS)
            IconPackOption(runtime, onIconPacks)
            Flag(R.string.style_home_apps, R.string.style_boxed, R.string.style_icon_only, style, Style.APP_TILES)
            Flag(R.string.phone_style_app_names, R.string.style_shown, R.string.style_hidden, style, Style.APP_LABELS)
            // The strip above the bar: the dock you fill, the apps used lately, or neither.
            StyleOption(
                R.string.phone_style_strip,
                listOf(stringResource(R.string.phone_style_dock), stringResource(R.string.editor_recent), stringResource(R.string.style_hidden)),
                when {
                    !style.style[Style.RECENT_APPS] -> 2
                    style.style[Style.DOCK] -> 0
                    else -> 1
                },
            ) { i -> style.update { if (i == 2) it.with(Style.RECENT_APPS, false) else it.with(Style.RECENT_APPS, true).with(Style.DOCK, i == 0) } }
            // The apps used lately are strip.owl, a file of the user's like the key bar.
            if (style.style[Style.RECENT_APPS] && !style.style[Style.DOCK]) BarFileOption(runtime, onAgent, STRIP_TEXTS)
            Flag(R.string.phone_style_dock, R.string.style_boxed, R.string.phone_style_bare, style, Style.DOCK_BOX)
            NumberOption(R.string.phone_style_dock_size, listOf(stringResource(R.string.phone_style_small) to 56.0, stringResource(R.string.phone_style_large) to 100.0), Style.DOCK_HEIGHT, style, unit = "dp")
            NumberOption(R.string.phone_style_settings_strip, listOf(stringResource(R.string.style_off) to 0.0, stringResource(R.string.style_on) to 24.0), Style.SETTINGS_STRIP, style, unit = "dp")
            OptionHint(stringResource(R.string.phone_style_long_press_the_space_between_home))
            // Does what swiping down does, as gestures set it.
            Flag(R.string.phone_style_pill, R.string.style_shown, R.string.style_hidden, style, Style.HOME_PILL)
            Flag(R.string.phone_style_prompt_bar, R.string.phone_style_always, R.string.phone_style_with_apps, style, Style.PROMPT_BAR)
            // What the bar's web row searches with; another address in style.toml shows as custom.
            val web = style.style[Style.WEB_SEARCH] ?: WEB_SEARCHES.first().second
            StyleOption(R.string.phone_style_web_search, WEB_SEARCHES.map { it.first }, WEB_SEARCHES.indexOfFirst { it.second == web }, web) { i ->
                style.update { it.with(Style.WEB_SEARCH, if (i == 0) null else WEB_SEARCHES[i].second) }
            }
            NumberOption(R.string.phone_style_rows, listOf(stringResource(R.string.style_pages_auto) to 0.0) + (7..12).map { "$it" to it.toDouble() }, Style.HOME_ROWS, style)
            OptionHint(stringResource(R.string.phone_style_tiles_below_the_last_row_move))
            CountOption(R.string.style_columns, Style.COLUMNS, style)
            Flag(R.string.style_pages, R.string.style_pages_one, R.string.style_pages_auto, style, Style.FORCE_SINGLE_PAGE)
            Flag(R.string.style_empty_page_left, R.string.style_shown, R.string.style_hidden, style, Style.EMPTY_PAGE_LEFT)
            Flag(R.string.style_empty_page_right, R.string.style_shown, R.string.style_hidden, style, Style.EMPTY_PAGE_RIGHT)
            Flag(R.string.style_cover_screen, R.string.style_cover_upright, R.string.style_cover_turned, style, Style.COVER_SCREEN)
            Flag(R.string.style_unfolded, R.string.style_unfolded_own, R.string.style_unfolded_pages, style, Style.UNFOLDED_LAYOUT)
            if (style.style[Style.UNFOLDED_LAYOUT]) CountOption(R.string.style_unfolded_columns, Style.UNFOLDED_COLUMNS, style)
            NumberOption(R.string.style_corners, Corners.entries.map { stringResource(it.label) to it.scale.toDouble() }, Style.CORNER_SCALE, style)
            HomePreview(runtime)
        }
        StyleTab.Drawer -> {
            StyleOption(R.string.phone_style_sort, listOf(stringResource(R.string.phone_style_a_z), stringResource(R.string.phone_style_most_used), stringResource(R.string.phone_style_newest)), Style.DRAWER_SORT.options.indexOf(style.style[Style.DRAWER_SORT])) { i ->
                style.update { it.with(Style.DRAWER_SORT, Style.DRAWER_SORT.options[i]) }
            }
            Flag(R.string.phone_style_letter_rail, R.string.style_shown, R.string.style_hidden, style, Style.DRAWER_LETTERS)
            Flag(R.string.phone_style_most_used_row, R.string.style_shown, R.string.style_hidden, style, Style.DRAWER_SUGGESTIONS)
            Flag(R.string.phone_style_new_apps, R.string.phone_style_dot, R.string.phone_style_no_dot, style, Style.DRAWER_NEW)
            // Phone build: one list, or a page per category as Smart Launcher's app page.
            StyleOption(R.string.phone_style_layout, listOf(stringResource(R.string.phone_style_list), stringResource(R.string.style_pages)), Style.DRAWER_LAYOUT.options.indexOf(style.style[Style.DRAWER_LAYOUT])) { i ->
                style.update { it.with(Style.DRAWER_LAYOUT, Style.DRAWER_LAYOUT.options[i]) }
            }
            StyleOption(R.string.phone_style_categories, listOf(stringResource(R.string.phone_style_smart_launcher), stringResource(R.string.phone_style_android)), Style.DRAWER_CATEGORIES.options.indexOf(style.style[Style.DRAWER_CATEGORIES])) { i ->
                style.update { it.with(Style.DRAWER_CATEGORIES, Style.DRAWER_CATEGORIES.options[i]) }
            }
            if (style.style[Style.DRAWER_CATEGORIES] == "smart") ExtraCategoriesOption(style)
            OptionHint(stringResource(R.string.phone_style_pages_swipe_sideways_between_categories_or))
            Flag(R.string.phone_style_list, R.string.phone_style_sections, R.string.phone_style_one_list, style, Style.DRAWER_SECTIONS)
            NumberOption(R.string.style_columns, listOf(stringResource(R.string.style_pages_auto) to 0.0) + (4..7).map { "$it" to it.toDouble() }, Style.DRAWER_COLUMNS, style)
            NumberOption(R.string.style_icons, listOf(stringResource(R.string.phone_style_small) to 44.0, stringResource(R.string.phone_style_normal) to 52.0, stringResource(R.string.phone_style_large) to 64.0), Style.DRAWER_ICON, style, unit = "dp")
            Flag(R.string.phone_style_app_names, R.string.style_shown, R.string.style_hidden, style, Style.DRAWER_LABELS)
            NumberOption(R.string.style_background, listOf(stringResource(R.string.phone_style_solid) to 1.0, stringResource(R.string.phone_style_dim) to 0.97, stringResource(R.string.phone_style_see_through) to 0.8), Style.DRAWER_OPACITY, style)
            NumberOption(R.string.phone_style_blur, listOf(stringResource(R.string.store_packages_none) to 0.0, stringResource(R.string.style_corners_soft) to 12.0, stringResource(R.string.phone_style_strong) to 28.0), Style.DRAWER_BLUR, style, unit = "dp")
            // Turning the lock off asks for it, or anyone holding the phone could.
            val context = LocalContext.current
            val unlockReason = stringResource(R.string.phone_style_turn_off_the_lock_on_hidden)
            StyleOption(R.string.phone_style_hidden_apps, listOf(stringResource(R.string.phone_style_locked), stringResource(R.string.phone_style_open)), if (style.style[Style.DRAWER_LOCK]) 0 else 1) { i ->
                val lock = i == 0
                if (lock || !style.style[Style.DRAWER_LOCK]) {
                    style.update { it.with(Style.DRAWER_LOCK, lock) }
                } else {
                    unlock(context, unlockReason) { style.update { it.with(Style.DRAWER_LOCK, false) } }
                }
            }
        }
        StyleTab.Widgets -> {
            // Like Hyprland's gaps_in, gaps_out and border_size; the colors are in style.toml.
            Heading(R.string.style_widgets)
            OpacityStepper(R.string.style_opacity, style, Style.TILE_OPACITY)
            Stepper(R.string.phone_style_blur, style, Style.WIDGET_BLUR, step = 4.0)
            Stepper(R.string.style_gaps_in, style, Style.GAPS_IN)
            Stepper(R.string.style_gaps_out, style, Style.GAPS_OUT)
            Stepper(R.string.style_border_width, style, Style.TILE_BORDER_WIDTH)
            WidgetPreview()
            Heading(R.string.style_screens)
            Stepper(R.string.style_gaps_out, style, Style.SCREEN_GAPS_OUT)
            Stepper(R.string.style_border_width, style, Style.SCREEN_BORDER_WIDTH)
        }
        StyleTab.Bars -> {
            // Both bars at once; style.toml can set them apart. Background is the band behind their icons.
            Flag(R.string.style_status_bar, R.string.style_shown, R.string.style_hidden, style, Style.STATUS_BAR_SHOWN)
            Flag(R.string.style_background, R.string.style_shown, R.string.style_hidden, style, Style.STATUS_BAR.framed, Style.NAVIGATION_BAR.framed)
            Stepper(R.string.style_border_width, style, Style.STATUS_BAR.borderWidth, Style.NAVIGATION_BAR.borderWidth)
            OpacityStepper(R.string.style_opacity, style, Style.STATUS_BAR.opacity, Style.NAVIGATION_BAR.opacity)
        }
        StyleTab.Terminal -> {
            TerminalSection(runtime.terminalFont, runtime.launcherFont, style)
            // keybar.owl reads these as gapsOut and borderWidth; terminal.extra-keys' rows take them too.
            Heading(R.string.style_keybar)
            // Phone build: not while style.toml's terminal.extra-keys stands in for keybar.owl.
            if (extraKeysRows == null) BarFileOption(runtime, onAgent, KEYBAR_TEXTS) else OptionHint(stringResource(R.string.phone_style_style_toml_s_terminal_extra_keys))
            Stepper(R.string.style_gaps_out, style, Style.KEYBAR_GAPS_OUT)
            Stepper(R.string.style_border_width, style, Style.KEYBAR_BORDER_WIDTH)
        }
    }
    if (linux == LinuxState.Installed) {
        BasicText(
            stringResource(R.string.style_more_settings, "~/${StyleStore.GUEST_DIR}/defaults.toml"),
            Modifier.padding(top = 20.dp),
            style = Mono.copy(color = Palette.muted, fontSize = TextSize.Small),
        )
    }
}

/**
 * Phone build: Smart Launcher's further categories, a page each once picked, as it adds them on request; its apps of
 * that kind move there from the first six.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtraCategoriesOption(style: StyleStore) {
    val added = style.style[Style.DRAWER_EXTRAS].orEmpty().split(',').map { it.trim() }.toSet()
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        OptionLabel(stringResource(R.string.store_add), Modifier.padding(top = 8.dp))
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (name in SmartCategories.EXTRAS) {
                TabChip(name, name in added) {
                    val now = SmartCategories.EXTRAS.filter { if (it == name) it !in added else it in added }
                    style.update { it.with(Style.DRAWER_EXTRAS, now.joinToString(", ").ifEmpty { null }) }
                }
            }
        }
    }
}

/** What a [BarFileOption] says, for one of the bars that are files of the user's. */
private class BarTexts(
    val file: String,
    val stockFile: String,
    @StringRes val label: Int,
    @StringRes val removed: Int,
    @StringRes val stock: Int,
    @StringRes val edited: Int,
    @StringRes val backToStock: Int,
    @StringRes val gone: Int,
    @StringRes val restoreTitle: Int,
    @StringRes val restoreMessage: Int,
)

private val KEYBAR_TEXTS =
    BarTexts(
        WidgetEngine.KEYBAR,
        WidgetEngine.STOCK_KEYBAR,
        R.string.style_keys,
        R.string.style_keybar_removed,
        R.string.style_keybar_stock,
        R.string.style_keybar_edited,
        R.string.style_keybar_back_to_stock,
        R.string.style_keybar_gone,
        R.string.style_keybar_restore_title,
        R.string.style_keybar_restore_message,
    )

private val STRIP_TEXTS =
    BarTexts(
        WidgetEngine.STRIP,
        WidgetEngine.STOCK_STRIP,
        R.string.style_strip,
        R.string.style_strip_removed,
        R.string.style_strip_stock,
        R.string.style_strip_edited,
        R.string.style_strip_back_to_stock,
        R.string.style_strip_gone,
        R.string.style_strip_restore_title,
        R.string.style_strip_restore_message,
    )

/**
 * A bar that's a file of the user's: the terminal key bar over the keyboard (keybar.owl) or the strip above home's bar
 * (strip.owl), as stock, edited, broken or removed, with a dropdown to start the agent on it or put the stock one back.
 * Here because nothing else says the bar is a file of the user's; removed, the stock one shows, and back to stock is the
 * way to have the file again.
 */
@Composable
private fun BarFileOption(
    runtime: Runtime,
    onAgent: (title: String, command: (bin: String) -> String) -> Unit,
    texts: BarTexts,
) {
    val spec = runtime.widgets.specs.firstOrNull { it.file.name == texts.file }
    val file = File(runtime.widgets.dir, texts.file)
    val stockFile = File(runtime.widgets.dir, texts.stockFile)
    // Whether it's still the bar as shipped; read again when the file reloads, which makes a new spec.
    val stock = remember(spec) { spec != null && runCatching { spec.file.readBytes().contentEquals(stockFile.readBytes()) }.getOrDefault(false) }
    val scope = rememberCoroutineScope()
    var restoring by remember { mutableStateOf(false) }
    val actions = listOfNotNull(BarAction.Edit.takeIf { spec != null }, BarAction.Stock.takeIf { !stock })

    fun restore() {
        // The widgets folder is watched: the new file reloads the bar.
        scope.launch(Dispatchers.IO) { runCatching { stockFile.copyTo(file, overwrite = true) } }
    }
    DropdownOption(
        stringResource(texts.label),
        value = {
            BasicText(
                stringResource(
                    when {
                        spec == null -> texts.removed
                        spec.program == null -> R.string.style_keybar_errors
                        stock -> texts.stock
                        else -> texts.edited
                    },
                ),
                style = Mono.copy(color = if (spec != null && spec.program == null) Palette.red else Palette.foreground),
            )
        },
    ) { close ->
        val labels = mapOf(BarAction.Edit to stringResource(R.string.style_keybar_edit), BarAction.Stock to stringResource(texts.backToStock))
        ChoicePopup(actions, null, BelowAnchorStart, onDismiss = close, onPick = { action ->
            when (action) {
                BarAction.Edit -> spec?.let { onAgent("Edit ${it.name}") { bin -> editWidgetCommand(bin, it) } }
                // Nothing of the user's to replace.
                BarAction.Stock -> if (spec == null) restore() else restoring = true
            }
        }, label = { labels.getValue(it) })
    }
    OptionHint(if (spec == null) stringResource(texts.gone, file.name) else file.name)
    if (restoring) {
        ConfirmDialog(
            stringResource(texts.restoreTitle),
            stringResource(texts.restoreMessage),
            stringResource(R.string.style_replace),
            onDismiss = { restoring = false },
        ) {
            restoring = false
            restore()
        }
    }
}

/** A tab of Style along the top, framed in the accent while it's the one showing, as the store's are. */
@Composable
private fun TabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    BasicText(
        label,
        Modifier
            .frame(1.dp, if (selected) Palette.accent else Palette.border, if (selected) Palette.accent.copy(alpha = 0.15f) else Color.Transparent, radius = 14.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        style = Mono.copy(color = if (selected) Palette.accent else Palette.foreground),
    )
}

/** A tab of Style down the side on a wide screen: the one showing on the surface in the accent. */
@Composable
private fun SideTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    BasicText(
        label,
        Modifier
            .fillMaxWidth()
            .clip(LauncherStyle.shape(12.dp))
            .background(if (selected) Palette.surface else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        style = Mono.copy(color = if (selected) Palette.accent else Palette.foreground),
    )
}

private enum class BarAction {
    Edit,
    Stock,
}

/** The installed themes in a row, starting at the current one; browse has Omarchy's whole catalog. */
@Composable
private fun ThemeSection(
    store: ThemeStore,
    onBrowse: () -> Unit,
    onInstall: () -> Unit,
    onRemove: (OmarchyTheme) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val current = store.current
    Heading(R.string.style_theme) {
        BracketAction(stringResource(R.string.style_browse), Palette.accent, onClick = onBrowse)
        BracketAction(stringResource(R.string.style_install), Palette.accent, onClick = onInstall)
    }
    InstallStatus(store)
    if (!store.complete) {
        DownloadPrompt(store.download, partial = store.themes.isNotEmpty()) { scope.launch { store.ensureRelease() } }
        Spacer(Modifier.height(8.dp))
    }
    if (store.themes.isNotEmpty()) {
        val start = store.themes.indexOfFirst { it.name == current?.name }.coerceAtLeast(0)
        LazyRow(
            // Scrolls under the panel's padding to its frame, starting aligned with the heading.
            Modifier.bleed(PanelPadding),
            state = rememberLazyListState(start),
            contentPadding = PaddingValues(horizontal = PanelPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(store.themes, key = { it.name }) { theme ->
                ThemeCard(theme, selected = theme.name == current?.name, Modifier.width(160.dp)) { scope.launch { store.apply(theme) } }
            }
        }
    }
    if (current?.own != null) {
        val source = remember(current) { ThemeDirs.sourceOf(current) }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                source?.label ?: stringResource(R.string.style_own_theme),
                Modifier.weight(1f),
                style = Mono.copy(color = Palette.muted),
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            if (source != null) BracketAction(stringResource(R.string.style_update), Palette.accent) { scope.launch { store.update(current) } }
            BracketAction(stringResource(R.string.style_remove), Palette.red) { onRemove(current) }
        }
    }
}

/**
 * The theme's backgrounds and the user's own images, Android's own wallpaper (live ones
 * included) instead of them, and handing the theme's to Android.
 */
@Composable
private fun BackgroundSection(
    store: ThemeStore,
    style: StyleStore,
    theme: OmarchyTheme,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // Keyed on the background too, so an image just added shows up; removals bump [removed].
    var removed by remember { mutableStateOf(0) }
    val backgrounds = remember(theme, store.background, removed) { theme.backgrounds() }
    var removing by remember { mutableStateOf<File?>(null) }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { store.addBackground(uri) }
    }
    Heading(R.string.style_background)
    StyleOption(
        R.string.phone_style_wallpaper,
        listOf(stringResource(R.string.phone_style_wallpaper_android), stringResource(R.string.phone_style_wallpaper_theme)),
        if (store.androidWallpaper) 0 else 1,
    ) { i ->
        style.update { it.with(Style.ANDROID_WALLPAPER, i == 0) }
        scope.launch { store.refreshLiveWallpaper() }
    }
    if (store.androidWallpaper) {
        // The window stays clear; pages slide Android's wallpaper through its offsets.
        OptionHint(stringResource(R.string.phone_style_wallpaper_hint))
    } else {
        LazyRow(Modifier.bleed(PanelPadding), contentPadding = PaddingValues(horizontal = PanelPadding), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Omarchy's Install > Style > Background, with Android's image picker instead of a folder. First, so your
            // own image is a tap away rather than past every preset.
            item(key = "add") {
                Box(
                    Modifier
                        .width(120.dp)
                        .aspectRatio(16f / 10f)
                        .frame(2.dp, Palette.border, Palette.surface, radius = 12.dp)
                        .clickable { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("[ ${stringResource(R.string.style_add_image)} ]", style = Mono.copy(color = Palette.accent))
                }
            }
            items(backgrounds, key = { it.path }) { file ->
                Thumbnail(
                    file,
                    selected = file == store.background,
                    modifier = Modifier.width(120.dp).aspectRatio(16f / 10f),
                    onClick = { scope.launch { store.setBackground(file) } },
                    // Only the user's own images; the theme's come back with it anyway.
                    onLongClick = if (theme.isExtraBackground(file)) ({ removing = file }) else null,
                )
            }
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            // Some phones (Android Go) have no live wallpaper picker.
            .clickable(enabled = !store.liveWallpaperActive) { runCatching { context.startActivity(store.liveWallpaperIntent()) } }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (store.liveWallpaperActive) {
            // SystemUI defers live-wallpaper color changes until the screen turns off.
            BasicText(
                stringResource(R.string.style_wallpaper_active),
                style = Mono.copy(color = Palette.green),
            )
        } else {
            BasicText("[ ${stringResource(R.string.style_wallpaper_use)} ]", style = Mono.copy(color = Palette.accent))
        }
    }
    removing?.let { file ->
        ConfirmDialog(
            stringResource(R.string.style_remove_background_title),
            stringResource(R.string.style_remove_deleted),
            stringResource(R.string.style_remove),
            onDismiss = { removing = null },
        ) {
            removing = null
            scope.launch {
                store.removeBackground(file)
                removed++
            }
        }
    }
}

/** The terminals' font and the size they open at, on top of Android's font size; see [TerminalFont]. */
@Composable
private fun TerminalSection(
    font: TerminalFont,
    launcherFont: LauncherFont,
    style: StyleStore,
) {
    LaunchedEffect(Unit) { font.refreshFamilies() }
    Heading(R.string.style_terminal)
    // Only where this build has it (TerminalLibrary): a style.toml asking for it elsewhere gets foot.
    if (TerminalLibrary.available) {
        val foot = stringResource(R.string.style_terminal_foot)
        val own = stringResource(R.string.style_terminal_omaterminal)
        val selected = if (style.style[Style.TERMINAL_BUILT_IN]) own else foot
        DropdownOption(
            stringResource(R.string.style_terminal_opens_in),
            value = { BasicText(selected, Modifier.weight(1f, fill = false), style = Mono.copy(color = Palette.foreground), maxLines = 1) },
        ) { close ->
            ChoicePopup(listOf(foot, own), selected, BelowAnchorStart, onDismiss = close, onPick = { pick ->
                style.update { it.with(Style.TERMINAL_BUILT_IN, pick == own) }
            }, label = { it })
        }
        OptionHint(stringResource(R.string.style_terminal_built_in_hint), Modifier.padding(bottom = 4.dp))
    }
    FontOption(font.families, font.family) { family -> style.update { it.with(Style.TERMINAL_FONT, family) } }
    OptionHint(stringResource(R.string.style_terminal_hint), Modifier.padding(bottom = 4.dp))
    NumberOption(R.string.style_text, TerminalText.entries.map { stringResource(it.label) to it.em.toDouble() }, Style.TERMINAL_TEXT, style, unit = " dp")
    OpacityStepper(R.string.style_opacity, style, Style.TERMINAL_OPACITY)
    OptionHint(stringResource(R.string.phone_style_terminal_opacity_hint), Modifier.padding(bottom = 4.dp))
    // In portrait, where columns run short; landscape has plenty.
    val metrics = LocalContext.current.resources.displayMetrics
    val columns = font.columns(minOf(metrics.widthPixels, metrics.heightPixels))
    OptionHint(pluralStringResource(R.plurals.style_terminal_size, columns, TerminalFont.format(font.size).removeSuffix(".0"), columns), Modifier.padding(top = 2.dp))
    Flag(R.string.style_keyboard_suggestions, R.string.style_on, R.string.style_off, style, Style.TERMINAL_SUGGESTIONS)
    OptionHint(stringResource(R.string.style_keyboard_suggestions_hint), Modifier.padding(bottom = 4.dp))
    Flag(R.string.style_keyboard_button, R.string.style_shown, R.string.style_hidden, style, Style.KEYBOARD_BUTTON)
    OptionHint(stringResource(R.string.style_keyboard_button_hint), Modifier.padding(bottom = 4.dp))
    // A terminal's lines start at the left in every language.
    LeftToRight { TerminalPreview(font, launcherFont) }
}

/**
 * Terminal output in the chosen [TerminalFont] and the theme's terminal colors,
 * drawn here as foot will draw it: at its pixel size and pad, wrapped at its
 * columns, without ligatures. The built-in terminal has the same cells, so this
 * shows its wrapping too. The family loads from Linux's files; until it
 * has, the one before it (or Android's monospace) stands in.
 */
@Composable
private fun TerminalPreview(
    font: TerminalFont,
    launcherFont: LauncherFont,
) {
    val family by produceState<FontFamily?>(null, font.family) { value = launcherFont.family(font.family) }
    val density = LocalDensity.current
    val style =
        TextStyle(
            fontFamily = family ?: FontFamily.Monospace,
            fontSize = with(density) { font.emPx.toSp() },
            color = Palette.foreground,
            fontFeatureSettings = "liga 0, calt 0",
        )
    val measurer = rememberTextMeasurer()
    PreviewLabel()
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .frame(2.dp, Palette.border, Palette.background, radius = 12.dp)
            .padding(with(density) { font.padPx.toDp() }),
    ) {
        val cell = remember(style) { measurer.measure("0".repeat(100), style).size.width / 100f }
        val columns = (constraints.maxWidth / cell).toInt().coerceAtLeast(1)
        val palette = Palette.current
        BasicText(remember(columns, palette) { previewText(columns) }, style = style, softWrap = false)
    }
}

/**
 * A sketch of home's bottom: a row of pinned apps, the recent strip and the prompt bar,
 * drawn with home's own frames, so the options above show as they change.
 */
@Composable
private fun HomePreview(runtime: Runtime) {
    val columns = runtime.style.style[Style.COLUMNS]
    val apps = familiarApps(runtime, columns + 4)
    val mono = LauncherStyle.monochromeIcons
    val bare = LauncherStyle.bareAppIcons
    PreviewScreen {
        // A row of home's grid: square cells, as most pinned apps are.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(HomeGap)) {
            for (i in 0 until columns) {
                val app = apps.getOrNull(i)
                PreviewApp(app?.name(runtime) ?: stringResource(R.string.style_preview_app), app?.icons(runtime)?.let { if (mono) it.second else it.first }, Modifier.weight(1f).aspectRatio(1f))
            }
        }
        if (LauncherStyle.recentApps) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .then(if (bare) Modifier else Modifier.tile())
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (app in apps.drop(columns)) {
                    Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                        PreviewIcon(app.name(runtime), app.icons(runtime).let { if (mono) it.second else it.first }, 30.dp, strip = true)
                    }
                }
            }
        }
        if (barOnHome(runtime)) Box(Modifier.fillMaxWidth().height(32.dp).tile())
    }
}

/** A pinned app as ShortcutTile draws it, without what makes it one. */
@Composable
private fun PreviewApp(
    label: String,
    icon: ImageBitmap?,
    modifier: Modifier,
) {
    BoxWithConstraints(modifier.tileFrame(focused = false).padding(4.dp)) {
        val showLabel = LauncherStyle.appLabels && showsLabel()
        val iconSize = tileIconSize(showLabel)
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            PreviewIcon(label, icon, iconSize)
            if (showLabel) TileLabel(label)
        }
    }
}

/** An app's icon as home draws it: a silhouette in the accent color when monochrome, on a badge when bare; [strip] icons fill their cell. */
@Composable
private fun PreviewIcon(
    label: String,
    icon: ImageBitmap?,
    size: Dp,
    strip: Boolean = false,
) {
    val mono = LauncherStyle.monochromeIcons
    when {
        LauncherStyle.bareAppIcons && (mono || icon == null) ->
            IconBadge(size) {
                if (icon != null) {
                    Image(icon, null, Modifier.size(size * 0.75f), colorFilter = ColorFilter.tint(Palette.accent))
                } else {
                    BasicText(initials(label), style = Mono.copy(color = Palette.accent, fontSize = TextSize.Body))
                }
            }
        icon != null -> Image(icon, null, Modifier.size(size * if (mono && strip) 0.85f else 1f), colorFilter = if (mono) ColorFilter.tint(Palette.accent) else null)
        else -> BasicText(initials(label), style = Mono.copy(color = Palette.accent, fontSize = TextSize.Large))
    }
}

/**
 * Widgets on home as empty tiles: a wide one over two small ones, the last in use and so
 * outlined as focused, with the gaps between them and to the screen's edges.
 */
@Composable
private fun WidgetPreview() {
    PreviewScreen {
        Box(Modifier.fillMaxWidth().height(40.dp).tile())
        Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.spacedBy(HomeGap)) {
            Box(Modifier.weight(1f).fillMaxHeight().tile())
            Box(Modifier.weight(1f).fillMaxHeight().tile(focused = true))
        }
    }
}

/**
 * A patch of home for the previews, in the controls' column so it reads as a sketch rather than one of them:
 * home's gaps out to its edges, and [content] stacked home's gaps in apart.
 */
@Composable
private fun PreviewScreen(content: @Composable ColumnScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
        OptionLabel(stringResource(R.string.style_preview))
        Column(
            Modifier
                .weight(1f)
                .clip(LauncherStyle.shape(12.dp))
                .background(Palette.surface)
                .padding(EdgeGap),
            verticalArrangement = Arrangement.spacedBy(HomeGap),
            content = content,
        )
    }
}

/** Over a preview, so it isn't mistaken for controls. */
@Composable
private fun PreviewLabel() = BasicText(stringResource(R.string.style_preview), Modifier.padding(top = 12.dp, bottom = 4.dp), style = Mono.copy(color = Palette.muted, fontSize = TextSize.Small))

/** A stretch of [PREVIEW] in theme colors (foreground and none without them), maybe bold or italic. */
private class Run(
    val text: String,
    val color: String? = null,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val background: String? = null,
)

/** A prompt, as the preview's shell shows it. */
private val PROMPT = listOf(Run("~", "green"), Run(" "), Run("❯", "blue"), Run(" "))

/**
 * What the preview shows: ls, some code with the characters fonts tell apart and
 * an italic docstring, git's colors, and a prompt with the theme's block cursor.
 */
private val PREVIEW =
    listOf(
        PROMPT + Run("ls"),
        listOf(Run("Documents", "blue", bold = true), Run("  "), Run("Projects", "blue", bold = true), Run("  notes.md  "), Run("run.sh", "green")),
        PROMPT + Run("cat greet.py"),
        listOf(Run("def", "magenta"), Run(" "), Run("greet", "blue"), Run("(name):  "), Run("# 0O 1lI {} [] <=", "color8")),
        listOf(Run("    "), Run("\"\"\"Say hi, nicely.\"\"\"", "green", italic = true)),
        listOf(Run("    "), Run("return", "magenta"), Run(" "), Run("f\"hi {name}\"", "green")),
        PROMPT + Run("git status -s"),
        listOf(Run(" M", "red"), Run(" "), Run("greet.py", "cyan"), Run("  "), Run("??", "yellow"), Run(" "), Run("todo.txt", "cyan")),
        PROMPT + Run(" ", "background", background = "cursor"),
    )

/** [PREVIEW] wrapped as foot wraps, at [columns] characters rather than between words. */
private fun previewText(columns: Int) =
    buildAnnotatedString {
        PREVIEW.forEachIndexed { i, line ->
            if (i > 0) append('\n')
            var column = 0
            for (run in line) {
                val style =
                    SpanStyle(
                        color = run.color?.let(Palette::named) ?: Color.Unspecified,
                        fontWeight = if (run.bold) FontWeight.Bold else null,
                        fontStyle = if (run.italic) FontStyle.Italic else null,
                        background = run.background?.let(Palette::named) ?: Color.Unspecified,
                    )
                withStyle(style) {
                    for (c in run.text) {
                        if (column == columns) {
                            append('\n')
                            column = 0
                        }
                        append(c)
                        column++
                    }
                }
            }
        }
    }

/** A section's title, set apart from the muted labels of the options under it by the accent color, as the weather screen sets its sections apart; [actions] go at the far end. */
@Composable
private fun Heading(
    @StringRes text: Int,
    actions: @Composable RowScope.() -> Unit = {},
) {
    ActionsRow(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 6.dp), actions) {
        BasicText(stringResource(text), style = Mono.copy(color = Palette.accent), softWrap = false)
    }
}

/** Font names run long and pacman can add many: the picked one shows, and tapping it lists the others under it. */
@Composable
private fun FontOption(
    families: List<String>,
    selected: String,
    label: (String) -> String = { it },
    onSelect: (String) -> Unit,
) {
    DropdownOption(
        stringResource(R.string.style_font),
        value = { BasicText(label(selected), Modifier.weight(1f, fill = false), style = Mono.copy(color = Palette.foreground), maxLines = 1, overflow = TextOverflow.Ellipsis) },
    ) { close ->
        ChoicePopup(families, selected, BelowAnchorStart, onDismiss = close, onPick = onSelect, label = label)
    }
}

/** An option whose [value] shows in a box; tapping the box opens [popup] under it, which closes with the function it's given. */
@Composable
private fun DropdownOption(
    label: String,
    value: @Composable RowScope.() -> Unit,
    popup: @Composable (close: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OptionLabel(label)
        Box(Modifier.weight(1f, fill = false)) {
            Row(
                Modifier
                    .frame(1.dp, Palette.border, radius = 12.dp)
                    .clickable { open = !open }
                    .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                value()
                Symbol(if (open) Glyph.ChevronUp else Glyph.ChevronDown, Palette.muted, Modifier.padding(start = 6.dp))
            }
            if (open) popup { open = false }
        }
    }
}

/** The column option names take, so the controls beside them line up. */
private val LabelWidth = 104.dp

/** An option's name; a long one wraps rather than push its control out of line with the others. */
@Composable
private fun OptionLabel(
    text: String,
    modifier: Modifier = Modifier,
) = BasicText(text, modifier.width(LabelWidth).padding(end = 8.dp), style = Mono.copy(color = Palette.muted))

/** A note under an option, lined up with its control. */
@Composable
private fun OptionHint(
    text: String,
    modifier: Modifier = Modifier,
) = BasicText(text, modifier.padding(start = LabelWidth), style = Mono.copy(color = Palette.muted, fontSize = TextSize.Small))

/**
 * [Style] numbers stepped together by 1 within their range, from the first one's value; a value set
 * in style.toml between steps snaps to the next one. Reset shows once one is off its default.
 */
@Composable
private fun Stepper(
    @StringRes label: Int,
    style: StyleStore,
    vararg settings: Setting.Number,
    step: Double = 1.0,
    format: (Double) -> String = { Toml.format(it) + " dp" },
) {
    val all = settings.toList()
    val setting = all.first()
    val value = style.style[setting]
    // Snapped to the step, so a value set in style.toml between steps lands back on one.
    fun set(v: Double) = style.update { it.with(all) { s -> (Math.round(v / step) * step).coerceIn(s.range) } }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OptionLabel(stringResource(label))
        // Keys at the end of the range go on to the other step, and from reset as it goes, to a step.
        val minus = remember { FocusRequester() }
        val plus = remember { FocusRequester() }
        // Less at the left and more at the right in every language, as the sliders have it.
        LeftToRight {
            Row(Modifier.frame(1.dp, Palette.border, radius = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val down = value > setting.range.start
                val up = value < setting.range.endInclusive
                BasicText(
                    "−",
                    Modifier
                        .focusRequester(minus)
                        .passesKeys(plus)
                        .clickable(enabled = down) { set(ceil(value / step - 1) * step) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    style = Mono.copy(color = if (down) Palette.foreground else Palette.muted),
                )
                BasicText(format(value), Modifier.widthIn(min = 64.dp), style = Mono.copy(textAlign = TextAlign.Center), softWrap = false)
                BasicText(
                    "+",
                    Modifier
                        .focusRequester(plus)
                        .passesKeys(minus)
                        .clickable(enabled = up) { set(floor(value / step + 1) * step) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    style = Mono.copy(color = if (up) Palette.foreground else Palette.muted),
                )
            }
        }
        if (all.any { style.style[it] != it.default }) {
            BracketAction(stringResource(R.string.style_reset), Palette.muted, Modifier.passesKeys(minus, plus)) { style.update { it.with(all) { s -> s.default } } }
        }
    }
    if (style.style.common(all) == null) OptionHint(stringResource(R.string.style_differ_step), Modifier.padding(bottom = 4.dp))
}

/** A 0–1 [Style] number in 5% steps, shown as a percentage: how much a surface covers the wallpaper. */
@Composable
private fun OpacityStepper(
    @StringRes label: Int,
    style: StyleStore,
    vararg settings: Setting.Number,
) = Stepper(label, style, *settings, step = 0.05, format = { "${Math.round(it * 100)}%" })

/** Style's icon pack by its name, or the apps' own icons; a tap opens the packs to pick from. */
@Composable
private fun IconPackOption(
    runtime: Runtime,
    onOpen: () -> Unit,
) {
    val chosen = runtime.style.style[Style.ICON_PACK]
    val label by produceState<String?>(null, chosen) {
        // Not the last pack's name while this one's is looked up.
        value = null
        value = chosen?.let { pkg -> withContext(Dispatchers.IO) { runtime.iconPacks.installed().firstOrNull { it.packageName == pkg }?.label } ?: pkg }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OptionLabel(stringResource(R.string.phone_style_icon_pack))
        Row(
            Modifier
                .frame(1.dp, Palette.border, radius = 12.dp)
                .clickable(onClick = onOpen)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                if (chosen == null) stringResource(R.string.phone_style_icon_pack_none) else label ?: "",
                Modifier.weight(1f, fill = false),
                style = Mono.copy(color = Palette.foreground),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Symbol(Glyph.ChevronRight, Palette.accent, Modifier.padding(start = 8.dp))
        }
    }
}

/** [Style] flags as a choice of two, [on] first, set together. */
@Composable
private fun Flag(
    @StringRes label: Int,
    @StringRes on: Int,
    @StringRes off: Int,
    style: StyleStore,
    vararg settings: Setting.Flag,
) {
    val all = settings.toList()
    val selected =
        when (style.style.common(all)) {
            true -> 0
            false -> 1
            null -> -1
        }
    StyleOption(label, listOf(stringResource(on), stringResource(off)), selected, stringResource(R.string.style_differ)) { i -> style.update { it.with(all) { i == 0 } } }
}

/** A [Style] number as named [presets]; a value set in style.toml between them shows as custom. */
@Composable
private fun NumberOption(
    @StringRes label: Int,
    // Phone build: labels already looked up, as some are numbers rather than words.
    presets: List<Pair<String, Double>>,
    setting: Setting.Number,
    style: StyleStore,
    unit: String = "",
) {
    val value = style.style[setting]
    StyleOption(label, presets.map { it.first }, presets.indexOfFirst { it.second == value }, Toml.format(value) + unit) { i ->
        style.update { it.with(setting, presets[i].second) }
    }
}

@Composable
private fun CountOption(
    @StringRes label: Int,
    setting: Setting.Count,
    style: StyleStore,
) {
    val counts = setting.range.toList()
    StyleOption(label, counts.map(Int::toString), counts.indexOf(style.style[setting])) { i -> style.update { it.with(setting, counts[i]) } }
}

/**
 * A labeled segmented choice: the picked option fills with the accent color.
 * None is picked for a value set in style.toml outside the options; [custom] says what it is.
 */
@Composable
private fun StyleOption(
    @StringRes label: Int,
    options: List<String>,
    selected: Int,
    custom: String? = null,
    onSelect: (Int) -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OptionLabel(stringResource(label))
        // At a large Android font size the options may not fit: they scroll rather than wrap.
        Box(Modifier.horizontalScroll(rememberScrollState())) {
            Row(Modifier.frame(1.dp, Palette.border, radius = 12.dp)) {
                options.forEachIndexed { i, option ->
                    val active = i == selected
                    BasicText(
                        option,
                        Modifier
                            .background(if (active) Palette.accent else Color.Transparent)
                            .clickable { onSelect(i) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        style = Mono.copy(color = if (active) Palette.background else Palette.foreground),
                        softWrap = false,
                    )
                }
            }
        }
    }
    if (selected < 0 && custom != null) OptionHint(stringResource(R.string.style_custom, custom), Modifier.padding(bottom = 4.dp))
}

@Composable
private fun DownloadPrompt(
    state: ThemeDownload,
    /** Some themes are here already (first run fetches only the picked one). */
    partial: Boolean,
    onDownload: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText(
            stringResource(if (partial) R.string.style_themes_downloading else R.string.style_themes_not_installed),
            style = Mono,
        )
        when (state) {
            is ThemeDownload.Running -> BasicText(stringResource(R.string.style_downloading, state.megabytes), style = Mono.copy(color = Palette.accent))
            is ThemeDownload.Failed -> {
                BasicText(stringResource(R.string.style_failed, state.message), style = Mono.copy(color = Palette.red))
                BracketAction(stringResource(R.string.style_retry), Palette.accent, onClick = onDownload)
            }
            ThemeDownload.Idle -> BracketAction(stringResource(R.string.style_download_themes), Palette.accent, onClick = onDownload)
        }
    }
}

@Composable
private fun ThemeCard(
    theme: OmarchyTheme,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val bg = theme.colors["background"].toColor()
    Column(
        modifier
            .frame(2.dp, if (selected) Palette.accent else Palette.border, bg, radius = 12.dp)
            .clickable(onClick = onClick),
    ) {
        // The card takes the tap, so keys stop on it once rather than on it and its picture.
        Thumbnail(theme.preview, selected = false, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f), onClick = null)
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(theme.title, Modifier.weight(1f), style = Mono.copy(color = theme.colors["foreground"].toColor(), fontSize = TextSize.Small), maxLines = 1)
            for (key in listOf("accent", "red", "green", "yellow")) {
                Box(Modifier.padding(start = 2.dp).size(8.dp).background(theme.colors[key].toColor()))
            }
        }
    }
}

@Composable
private fun Thumbnail(
    file: File,
    selected: Boolean,
    modifier: Modifier,
    /** Null when what holds it takes the tap. */
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val image by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { decodeSampled(file, 480, 0)?.asImageBitmap() }
    }
    Box(
        modifier
            .frame(2.dp, if (selected) Palette.accent else Color.Transparent, Palette.surface, radius = 12.dp)
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier.then(onLongClick?.let { Modifier.menuLongPresses(it) } ?: Modifier).combinedClickable(
                        onClick = onClick,
                        onLongClick =
                            onLongClick?.let {
                                {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    it()
                                }
                            },
                    )
                },
            ),
    ) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

private fun String?.toColor(): Color = hexColor(this) ?: Color.Gray
