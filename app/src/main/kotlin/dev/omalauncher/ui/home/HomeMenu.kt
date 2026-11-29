package dev.omalauncher.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import dev.omalauncher.R
import dev.omalauncher.Runtime
import dev.omalauncher.widgets.lang.OwlKind
import dev.omalauncher.widgets.newOwlCommand
import kotlinx.coroutines.launch
import dev.omalauncher.ui.BracketAction
import dev.omalauncher.ui.Mono
import dev.omalauncher.ui.Palette
import dev.omalauncher.ui.TextSize
import dev.omalauncher.ui.frame
import dev.omalauncher.ui.holdsKeys
import dev.omalauncher.ui.settings.SettingsPage
import dev.omalauncher.ui.settings.ThemeStrip
import dev.omalauncher.ui.LauncherStyle

@Composable
internal fun EditBar(content: @Composable () -> Unit) {
    Row(
        Modifier
            .frame(2.dp, Palette.accent, Palette.background)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
internal fun EditAction(
    label: String,
    color: androidx.compose.ui.graphics.Color = Palette.foreground,
    onClick: () -> Unit,
) {
    Box(Modifier.clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp)) {
        BasicText(label, style = Mono.copy(color = color, fontSize = TextSize.Body))
    }
}

/** Edit by voice: the voice screen's sound bars, named for screen readers, beside a selected tile's edit. */
@Composable
internal fun VoiceEditAction(onClick: () -> Unit) {
    val label = stringResource(R.string.home_edit_by_voice)
    Box(
        Modifier
            .clickable(onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) { VoiceIcon(Palette.foreground) }
}

/**
 * The long-press menu for empty home space. Drawn by the launcher over the whole
 * screen (not inside the home page's system-bar padding) so its scrim covers the
 * status and navigation bars too.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeMenu(
    runtime: Runtime,
    state: LauncherState,
) {
    if (!state.homeMenuOpen) return
    val engine = runtime.widgets
    val agent = runtime.agents.default
    // These need Linux; without it they open its install sheet.
    val linux = linuxPhase(runtime) == LinuxPhase.Installed
    val scope = rememberCoroutineScope()

    /** Recolors right away, then applies the full theme: its first background, like omarchy-theme-set, and the guest's configs. */
    fun pickTheme(theme: dev.omalauncher.theme.BundledTheme) {
        runtime.themes.pick(theme)
        // Until all themes are downloaded, one that isn't there yet is fetched on its own.
        scope.launch { if (runtime.themes.complete) runtime.themes.applyPicked() else runtime.themes.fetchPicked() }
    }
    Menu(onDismiss = { state.homeMenuOpen = false }) {
        // What to create sits on the row itself: one tap starts the agent, each kind with its own prompt.
        // Settings at the top right, as in the drawer.
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp, top = 10.dp)) {
                BasicText(createWithLabel(agent?.name), style = Mono.copy(fontSize = TextSize.Item))
                // Pulled left by the buttons' own padding, so the first bracket lines up with the label.
                // Flows, since in some languages the three don't fit a line beside settings.
                FlowRow(Modifier.offset(x = (-8).dp)) {
                    // The English name also names the agent's session.
                    val kinds: List<Triple<Int, String, (String) -> String>> =
                        listOf(
                            Triple(R.string.home_create_widget, "widget") { newOwlCommand(it, OwlKind.Widget) },
                            // Faces are made from the empty page left of them, which says where the new one goes.
                            Triple(R.string.home_create_app, "app") { newOwlCommand(it, OwlKind.App) },
                            Triple(R.string.home_create_panel, "panel") { newOwlCommand(it, OwlKind.Panel) },
                        )
                    for ((title, label, command) in kinds) {
                        BracketAction(stringResource(title), Palette.accent) {
                            state.homeMenuOpen = false
                            if (linux) state.withAgent(runtime, "New $label", command) else state.show(SettingsPage.Linux)
                        }
                    }
                }
            }
            SettingsButton(runtime) {
                state.homeMenuOpen = false
                state.show()
            }
        }
        MenuItem(stringResource(R.string.home_browse_store)) {
            state.homeMenuOpen = false
            state.show(SettingsPage.Store)
        }
        // Phone build: packs the page showing up and to the left, its tiles in the order they're in.
        MenuItem(stringResource(R.string.phone_home_menu_auto_sort)) {
            state.homeMenuOpen = false
            state.autoSortAsked = true
        }
        MenuItem("android widget") {
            state.homeMenuOpen = false
            state.appWidgetsOpen = true
        }
        MenuItem("wallpaper") {
            state.homeMenuOpen = false
            state.show(SettingsPage.Style)
        }
        Box(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            ThemeStrip(
                runtime.themes,
                gutter = 20.dp,
                onPick = ::pickTheme,
                onBrowse = {
                    state.homeMenuOpen = false
                    state.show(SettingsPage.Themes)
                },
            )
        }
        if (runtime.wm.appWindows.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                BasicText(stringResource(R.string.phone_home_menu_windows), style = Mono.copy(fontSize = TextSize.Item))
                BasicText(
                    stringResource(R.string.phone_home_menu_windows_hint),
                    style = Mono.copy(color = Palette.muted, fontSize = TextSize.Small),
                )
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 240.dp)) {
                items(runtime.wm.appWindows) { window ->
                    val handle = runtime.wm.handleOf(window) ?: return@items
                    val name = runtime.displayName(window.appId, window.title)
                    val number = handle.substringAfterLast('-')
                    val title = window.title.takeIf { it.isNotEmpty() && it != name }
                    MenuItem(
                        label = "#$number · $name",
                        detail = title,
                        clickLabel =
                            if (title == null) {
                                stringResource(R.string.phone_home_menu_window_action, name, number)
                            } else {
                                stringResource(R.string.phone_home_menu_window_titled_action, name, title, number)
                            },
                    ) {
                        if (runtime.openWindow(window)) state.homeMenuOpen = false
                    }
                }
            }
        }
    }
}

@Composable
private fun Menu(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.overlay)
            // A tap on the scrim closes the menu; keys move between what's in it, not to the scrim.
            .focusProperties { canFocus = false }
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(min = 240.dp, max = 360.dp)
                .frame(2.dp, Palette.accent, Palette.background, radius = 20.dp)
                .clickable(enabled = false) {}
                .holdsKeys()
                .padding(8.dp),
        ) { content() }
    }
}

@Composable
private fun MenuItem(
    label: String,
    detail: String? = null,
    clickLabel: String? = null,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = clickLabel, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Column {
            BasicText(
                label,
                style = Mono.copy(fontSize = TextSize.Item),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail != null) {
                BasicText(
                    detail,
                    style = Mono.copy(color = Palette.muted, fontSize = TextSize.Small),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * A widget's own glass on its long-press bar: − and + in 5% steps from what it
 * has now; tapping the percentage hands it back to widgets.opacity.
 */
@Composable
internal fun GlassActions(
    layout: dev.omalauncher.widgets.WidgetLayout,
    name: String,
) {
    val own = layout.glass(name)
    val value = own ?: LauncherStyle.style[dev.omalauncher.theme.Style.TILE_OPACITY]
    fun step(by: Int) = layout.setGlass(name, (Math.round(value * 20) + by) / 20.0)
    EditAction("−", if (value > 0.0) Palette.foreground else Palette.muted) { if (value > 0.0) step(-1) }
    EditAction("${Math.round(value * 100)}%", if (own != null) Palette.accent else Palette.muted) { layout.setGlass(name, null) }
    EditAction("+", if (value < 1.0) Palette.foreground else Palette.muted) { if (value < 1.0) step(1) }
}
