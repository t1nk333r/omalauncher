package dev.omalauncher.ui.home

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import dev.omalauncher.linux.ComputerLink
import dev.omalauncher.ui.settings.LinkComputerScreen
import dev.omalauncher.Runtime
import dev.omalauncher.theme.Style
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import dev.omalauncher.theme.StyleStore
import dev.omalauncher.widgets.HomeStore
import dev.omalauncher.widgets.checkSecretsCommand
import dev.omalauncher.widgets.editWidgetCommand
import dev.omalauncher.widgets.publishWidgetCommand
import dev.omalauncher.widgets.reviewSharedWidgetCommand
import dev.omalauncher.widgets.render.Backdrop as FaceBackdrop
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.omalauncher.R
import dev.omalauncher.widgets.render.LocalBackdrop
import dev.omalauncher.widgets.render.LocalHomeCovered
import dev.omalauncher.widgets.render.LocalInputFocus
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import dev.omalauncher.widgets.render.LocalMenuOpened
import dev.omalauncher.ui.EdgeGap
import dev.omalauncher.ui.LauncherStyle
import dev.omalauncher.ui.LeftToRight
import dev.omalauncher.ui.Mono
import dev.omalauncher.ui.Palette
import dev.omalauncher.ui.PanelGap
import dev.omalauncher.ui.ReadingWidth
import dev.omalauncher.ui.TextSize
import dev.omalauncher.ui.frame
import dev.omalauncher.ui.holdsKeys
import dev.omalauncher.ui.keysRoot
import dev.omalauncher.ui.settings.SetupScreen
import dev.omalauncher.ui.store.ShareWidgetScreen
import dev.omalauncher.ui.store.SharedWidgetScreen
import dev.omalauncher.ui.wallpaperCrop
import dev.omalauncher.ui.AppCustomizeDialog
import dev.omalauncher.ui.AppWidgetPicker
import dev.omalauncher.ui.GalleryTokenDialog
import dev.omalauncher.ui.GroupPickDialog
import dev.omalauncher.ui.HomeGap
import dev.omalauncher.ui.TextDialog
import dev.omalauncher.ui.blurredCopy
import dev.omalauncher.ui.settings.needsLocalNetworkPermission
import dev.omalauncher.ui.Backdrop as TileBackdrop

@Composable
fun LauncherRoot(
    runtime: Runtime,
    state: LauncherState,
) {
    state.bindScope()
    val ready = runtime.launcherReady
    // With Android drawing the wallpaper behind it (ours active, or the user's own) the window is transparent.
    val showOwnBackground = !ready || !runtime.themes.wallpaperBehind && runtime.themes.wallpaper == null
    Box(
        Modifier
            .fillMaxSize()
            .then(if (showOwnBackground) Modifier.background(Palette.background) else Modifier)
            .keysRoot(),
    ) {
        if (ready) DesktopScreen(runtime, state) else SetupScreen(runtime)
    }
}

@Composable
private fun DesktopScreen(
    runtime: Runtime,
    state: LauncherState,
) {
    val context = LocalContext.current
    // Target SDK 37 blocks LAN until ACCESS_LOCAL_NETWORK is granted (Linux + local http widgets).
    val askLocalNet = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (needsLocalNetworkPermission(
                sdkInt = Build.VERSION.SDK_INT,
                granted = context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED,
            )
        ) {
            askLocalNet.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }
    BackHandler {
        when {
            state.shared != null -> state.shared = null
            state.sharing != null -> state.sharing = null
            state.appWidgetsOpen -> state.appWidgetsOpen = false
            runtime.widgets.openScreen != null -> runtime.widgets.openScreen = null
            state.pulled != null -> state.closePull()
            // Picking apps in the drawer: Back stops picking before it closes the drawer.
            state.selection != null -> state.selection = null
            else -> state.close()
        }
    }

    // Frosted glass: a blurred copy of the wallpaper the tiles draw their part of; see TileBackdrop.
    // widgets.blur, or upstream's widgets.frost switch at its blur while that's 0: one blur, never both.
    val blurDp = LauncherStyle.style[Style.WIDGET_BLUR].takeIf { it > 0 } ?: if (LauncherStyle.style[Style.TILE_FROST]) Style.TILE_FROST_DP else 0.0
    // None while Android's own wallpaper shows behind home: there's no image of it to blur.
    val wallpaper = runtime.themes.wallpaper.takeUnless { runtime.themes.wallpaperBehind }
    val density = LocalDensity.current.density
    LaunchedEffect(wallpaper, blurDp, density) {
        TileBackdrop.offset = { state.wallpaperOffset }
        TileBackdrop.image =
            if (wallpaper == null || blurDp <= 0.0) {
                null
            } else {
                withContext(Dispatchers.Default) {
                    runCatching { blurredCopy(wallpaper.asAndroidBitmap(), (blurDp * density / TileBackdrop.SCALE).roundToInt()).asImageBitmap() }.getOrNull()
                }
            }
    }
    if (!runtime.themes.wallpaperBehind) {
        runtime.themes.wallpaper?.let { bmp ->
            Canvas(Modifier.fillMaxSize().blurUnderDrawer(state).graphicsLayer()) {
                TileBackdrop.screen = IntSize(size.width.toInt(), size.height.toInt())
                val src = wallpaperCrop(bmp.width, bmp.height, size.width.toInt(), size.height.toInt(), state.wallpaperOffset)
                drawImage(
                    bmp,
                    srcOffset = IntOffset(src.left, src.top),
                    srcSize = IntSize(src.width(), src.height()),
                    dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                    filterQuality = FilterQuality.Medium,
                )
            }
        }
    }
    if (!state.faceShowing) SystemBarFrames()
    val covered = remember(state) { { state.homeCovered || runtime.widgets.openScreen != null } }
    // What owl's frosted nodes blur (not the tiles' glass, which is Backdrop): the background drawn above, or by our live
    // wallpaper, slid as far as the pages.
    val backdrop = remember(runtime, state) { FaceBackdrop({ runtime.themes.background }, { state.wallpaperOffset }) }
    CompositionLocalProvider(LocalHomeCovered provides covered, LocalBackdrop provides backdrop) {
        HomeScreen(runtime, state, Modifier.fillMaxSize().blurUnderDrawer(state))
    }

    val panelShown by remember(state) { derivedStateOf { state.drawer.value > 0.01f } }
    val drawerOpen by remember(state) { derivedStateOf { state.drawer.value >= 1f } }
    // Closing it forgets the search, like stock drawers: the next swipe up shows every app, not the old results. It also
    // stops picking apps and hides the hidden ones again.
    LaunchedEffect(panelShown) {
        if (!panelShown) {
            state.query = ""
            state.selection = null
            state.showHidden = false
        }
    }
    // Hidden apps still installed: one hidden and then removed from the phone isn't counted. Showing the last hidden app
    // again turns showing hidden off, so the next one hidden goes out of sight.
    val hiddenCount by remember(runtime) { derivedStateOf { allApps(runtime).count { it.key in runtime.hiddenApps } } }
    LaunchedEffect(hiddenCount) { if (hiddenCount == 0) state.showHidden = false }
    val search by remember(runtime, state) { derivedStateOf { searchApps(runtime, state.query, state.showHidden) } }
    // Agents run in Linux; without one to ask, or with web picked in the bar's menu, Enter searches the web.
    val linuxPhase = linuxPhase(runtime)
    val highlighted = search.highlighted(state.picked, canAsk = barAsksAgent(runtime, linuxPhase == LinuxPhase.Installed))

    fun launch(hit: AppHit) {
        if (!hit.opensAnimated) {
            state.query = ""
            state.closeNow()
        }
        hit.open(runtime)
    }

    val handlers =
        remember(runtime, state, context) {
            AppHandlers(
                launch = ::launch,
                // Pins to the page that's showing, the ones that don't fit there to the next pages with room; the panel
                // closes so the new tiles are visible.
                pin = { hits ->
                    for (hit in hits) {
                        when (hit) {
                            is AppHit.Linux -> runtime.widgets.shortcuts.addLinux(hit.app, state.currentPage)
                            is AppHit.Android -> runtime.widgets.shortcuts.addAndroid(hit.app, state.currentPage)
                            is AppHit.Shortcut -> runtime.widgets.shortcuts.addAndroidShortcut(hit.shortcut, state.currentPage)
                            is AppHit.Owl -> runtime.widgets.shortcuts.addOwl(hit.spec, state.currentPage)
                        }
                    }
                    state.close()
                },
                info = { app ->
                    state.closeNow()
                    runtime.androidApps.openInfo(app)
                },
                uninstall = { app -> runtime.androidApps.uninstall(app) },
                remove = { shortcut ->
                    runtime.androidApps.remove(shortcut)
                    runtime.widgets.shortcuts.removeAndroidShortcut(shortcut)
                    runtime.dock.remove(AppHit.Shortcut(shortcut).key)
                },
                shortcuts = { app -> shortcutMenu(runtime, app, page = { state.currentPage }, onOpen = state::closeNow, onPinned = state::close) },
                isHidden = { hit -> hit.key in runtime.hiddenApps },
                // A result picked with Tab or the arrows is by index: hiding one would move the highlight to another app.
                hide = { keys, hidden ->
                    runtime.hiddenApps.set(keys, hidden)
                    state.picked = null
                },
                select = { hit -> state.selection = setOf(hit.key) },
                pick = { key -> state.selection = state.selection?.let { toggled(it, key) } ?: setOf(key) },
                dock = runtime.dock,
                customize = { hit -> state.customizing = hit },
                group = { keys -> state.grouping = keys },
                renameGroup = { name -> state.renamingGroup = name },
                edit = { spec ->
                    state.closeNow()
                    state.withAgent(runtime, "Edit ${spec.name}") { editWidgetCommand(it, spec) }
                },
                voice = { spec ->
                    state.closeNow()
                    runtime.editByVoice(spec)
                },
                share = { spec ->
                    state.closeNow()
                    state.sharing = spec
                },
                removeOwl = { spec ->
                    runtime.widgets.removeWidget(spec)
                    runtime.dock.remove(AppHit.Owl(spec).key)
                },
            )
        }

    LaunchedEffect(handlers) { runtime.widgets.appHandlers = handlers }

    // The drawer, drawer.owl (else the stock one), or while gestures pick an owl panel for swiping up, that panel.
    val drawer = runtime.upPanel()
    val shownPanels by remember(state, drawer) {
        derivedStateOf { setOfNotNull(drawer?.takeIf { state.drawer.value > 0f }, state.pulled?.takeIf { state.pull.value > 0f }) }
    }
    LaunchedEffect(shownPanels) { runtime.widgets.shownPanels = shownPanels }
    LaunchedEffect(state) {
        runtime.widgets.panelCloses.collect { name ->
            if (name == state.pulled) state.closePull() else if (name == drawer) state.close()
        }
    }

    if (panelShown) {
        // Near-opaque by default like stock drawers (style's drawer.opacity): home widgets bleeding through made icons
        // hard to read.
        Box(
            Modifier
                .fillMaxSize()
                // Gone while an app is carried out of the drawer, so home shows to drop it on.
                .graphicsLayer {
                    alpha = if (state.drawerDrag) 0f else state.drawer.value.coerceAtMost(1f)
                    // A full-screen offscreen buffer each frame of the slide was most of a slow tablet's GPU time.
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .background(Palette.panel)
                .focusProperties { canFocus = false }
                .clickable { state.close() }
                .drawerSwipe(state),
        )
    }
    val locked = runtime.terminals.locked
    val side = homeSide()
    if (side != null && !panelShown) {
        if (!runtime.terminals.typing) {
            CompositionLocalProvider(LocalBackdrop provides backdrop) {
                LeftToRight {
                    SideRail(runtime, state, handlers, side, Modifier.fillMaxSize().graphicsLayer { translationX = state.barShift() * size.width }.safePadding().lockedTaps(locked))
                }
            }
        }
    } else {
        Column(
            Modifier
                .fillMaxSize()
                .safePadding()
                .imePadding()
                .then(if (side != null) Modifier.wrapContentWidth().widthIn(max = ReadingWidth) else Modifier),
        ) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val slide =
                    Modifier.graphicsLayer {
                        val progress = state.drawer.value
                        alpha = if (state.drawerDrag) 0f else progress.coerceAtMost(1f)
                        // ModulateAlpha took a Galaxy Tab A8's slide from 40 ms a frame to 21.
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        translationY = (1f - progress) * size.height * 0.6f
                    }
                val release = remember(state) { { state.promptRequest = PromptRequest.Release } }
                // Composing and measuring the drawer's list on each opening held a Galaxy Tab A8's first frame for 120-220 ms.
                var drawerKept by remember(drawer) { mutableStateOf(false) }
                LaunchedEffect(drawer, panelShown) { if (panelShown) drawerKept = true }
                if ((panelShown || drawerKept) && drawer != null) {
                    val keys = if (panelShown) Modifier.holdsKeys(enters = false, traps = false) else Modifier
                    val hidden = remember(state) { { state.drawer.value <= 0.01f } }
                    CompositionLocalProvider(LocalMenuOpened provides release) {
                        UpPanel(runtime, state, drawer, hidden, Modifier.placedWhile { panelShown }.then(slide).then(keys))
                    }
                }
            }
            if (!runtime.terminals.typing || runtime.terminals.keyboardLeaving) {
                Column(Modifier.graphicsLayer { if (!panelShown) translationX = state.barShift() * size.width }) {
                    CompositionLocalProvider(LocalBackdrop provides backdrop) {
                        if (!panelShown) Box(Modifier.lockedTaps(locked)) { SettingsStrip(runtime, state) }
                        if (LauncherStyle.homePill && !panelShown) {
                            HomePill(runtime, state, Modifier.homeSwipe(runtime, state, enabled = !locked).lockedTaps(locked))
                            Spacer(Modifier.height(HomeGap))
                        }
                        // Compose's focus search doesn't go between the strip and home's tiles.
                        if (LauncherStyle.recentApps && !drawerOpen) {
                            AppStrip(
                                runtime,
                                state,
                                handlers,
                                Modifier
                                    .leavesWith(state)
                                    .homeSwipe(runtime, state, enabled = !locked)
                                    .lockedTaps(locked)
                                    .focusRequester(state.stripEntry)
                                    .focusGroup(),
                                home = state.homeEntry,
                            )
                        }
                        // Off home (home.prompt-bar), the bar shows only with the panel. It stays composed, taking no room and
                        // drawn nowhere, so Super+A or a widget can still focus it, which opens the panel and shows it.
                        // Dictation stops as it goes: there'd be no mic to show it listening.
                        val barShown = barOnHome(runtime) || panelShown
                        if (!barShown) Spacer(Modifier.height(EdgeGap))
                        PromptBar(
                            runtime,
                            state,
                            search = search,
                            highlighted = highlighted,
                            onLaunch = handlers.launch,
                            shown = barShown,
                            modifier =
                                Modifier
                                    .homeSwipe(runtime, state, enabled = !locked)
                                    .lockedTaps(locked)
                                    .then(if (barShown) Modifier else Modifier.collapsed())
                                    // Unseen while an app is carried out of the drawer, keeping its room so the drawer stays put.
                                    .graphicsLayer { alpha = if (state.drawerDrag) 0f else 1f },
                        )
                    }
                }
            }
        }
    }

    // The customize dialog, the group picker and renaming a group, from the drawer, home's strip or the dock.
    state.customizing?.let { AppCustomizeDialog(runtime, it) { state.customizing = null } }
    state.grouping?.let { keys ->
        GroupPickDialog(runtime, keys) {
            state.grouping = null
            state.selection = null
        }
    }
    state.renamingGroup?.let { name ->
        TextDialog(stringResource(R.string.phone_drawer_rename_group), name, stringResource(R.string.phone_drawer_rename), onDismiss = { state.renamingGroup = null }) { new ->
            runtime.drawerGroups.rename(name, new)
            state.renamingGroup = null
        }
    }

    // An app carried out of the drawer: home's bottom as home has it, over the drawer that stepped aside, so the dock is
    // where it'll be to drop on. An overlay, so the drawer under it keeps its size and the carried app's row its place.
    // Only while the drawer is open: closed mid-drag (Back), home's own dock is back and the overlay mustn't linger.
    if (state.drawerDrag && panelShown) {
        // The dock frosts here as it does on home.
        CompositionLocalProvider(LocalBackdrop provides backdrop) {
            if (side != null) {
                SideRail(runtime, state, handlers, side, Modifier.fillMaxSize().safePadding())
            } else {
                Column(Modifier.fillMaxSize().safePadding().imePadding(), verticalArrangement = Arrangement.Bottom) {
                    if (LauncherStyle.homePill) {
                        HomePill(runtime, state)
                        Spacer(Modifier.height(HomeGap))
                    }
                    if (LauncherStyle.dockShown) AppStrip(runtime, state, handlers)
                    // Where the bar is on home, or the gap to the edge when it isn't there.
                    val density = LocalDensity.current
                    val barRoom = state.barHeight.takeIf { it > 0 }?.let { with(density) { it.toDp() } } ?: (PromptBarHeight + HomeGap + EdgeGap)
                    Spacer(Modifier.height(if (barOnHome(runtime)) barRoom else EdgeGap))
                }
            }
        }
    }

    // A dock app being dragged out, over everything on home.
    state.dockDrag?.let { DockDragIcon(runtime, state, it) }

    HomeMenu(runtime, state)
    // An owl panel swiping down brings over home and the bar, as it comes down from the top.
    PulledPanel(runtime, state)
    ThemesOverlay(runtime, state)
    FileErrors(listOf(StyleStore.FILE to runtime.style.errors, HomeStore.FILE to runtime.widgets.home.errors) + runtime.gestureProblems())
}

/**
 * Blurs home as the drawer opens over it, as much as style's drawer.blur says once it's open (Android 12 and later).
 * Read while drawing, so the drawer's every step redraws home's layer rather than recomposing it.
 */
private fun Modifier.blurUnderDrawer(state: LauncherState): Modifier {
    val radius = LauncherStyle.drawerBlur
    if (radius <= 0.dp || Build.VERSION.SDK_INT < 31) return this
    return graphicsLayer {
        // Sharp while an app is carried out of the drawer, to see where it goes.
        val r = if (state.drawerDrag) 0f else radius.toPx() * state.drawer.value.coerceIn(0f, 1f)
        renderEffect = if (r > 0.5f) BlurEffect(r, r, TileMode.Clamp) else null
    }
}

/** Measured as usual but laid out at no size and never placed, so nothing shows and nothing takes touches. */
private fun Modifier.collapsed() =
    layout { measurable, constraints ->
        measurable.measure(constraints)
        layout(0, 0) {}
    }

@Composable
private fun FileErrors(files: List<Pair<String, List<String>>>) {
    var hidden by remember { mutableStateOf(emptySet<String>()) }
    val shown = files.map { (name, errors) -> name to errors.filterNot { "$name: $it" in hidden } }.filter { it.second.isNotEmpty() }
    if (shown.isEmpty()) return
    Box(Modifier.fillMaxSize().safePadding().padding(PanelGap), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = ReadingWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PanelGap)) {
            for ((name, errors) in shown) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .frame(2.dp, Palette.red, Palette.background)
                        .clickable { hidden = hidden + errors.map { "$name: $it" } }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    BasicText(pluralStringResource(R.plurals.home_file_problems, errors.size, name, errors.size), style = Mono.copy(color = Palette.red))
                    for (line in errors.take(MAX_ERRORS)) BasicText(line, style = Mono.copy(fontSize = TextSize.Small))
                    val more = errors.size - MAX_ERRORS
                    BasicText(
                        if (more > 0) pluralStringResource(R.plurals.home_file_problems_more, more, more) else stringResource(R.string.home_file_problems_hide),
                        style = Mono.copy(color = Palette.muted, fontSize = TextSize.Small),
                    )
                }
            }
        }
    }
}

private const val MAX_ERRORS = 3

@Composable
private fun ThemesOverlay(
    runtime: Runtime,
    state: LauncherState,
) {
    runtime.widgets.screenInstance()?.let { (spec, inst) ->
        CompositionLocalProvider(LocalInputFocus provides true) {
            WidgetScreenPanel(spec, inst, onDismiss = { runtime.widgets.openScreen = null })
        }
    }
    if (state.appWidgetsOpen) AppWidgetPicker(runtime.widgets.appWidgets, state.currentPage, onDismiss = { state.appWidgetsOpen = false })
    state.shared?.let { link ->
        if (ComputerLink.Invite.isInvite(link)) {
            LinkComputerScreen(runtime, link, onDismiss = { state.shared = null })
            return@let
        }
        SharedWidgetScreen(
            runtime.widgets,
            link,
            state.currentPage,
            onReview = { path -> state.withAgent(runtime, "Review widget") { reviewSharedWidgetCommand(it, path) } },
            onDismiss = { state.shared = null },
        )
    }
    state.sharing?.let { spec ->
        ShareWidgetScreen(
            spec,
            // Only your own: a widget from the store or from someone else isn't yours to submit.
            onPublish =
                if (!runtime.widgets.isOwnWidget(spec)) {
                    null
                } else {
                    {
                        state.sharing = null
                        state.withAgent(runtime, "Publish ${spec.name}") { publishWidgetCommand(it, spec) }
                    }
                },
            onCheck = {
                state.sharing = null
                state.withAgent(runtime, "Check ${spec.name}") { checkSecretsCommand(it, spec) }
            },
            onDismiss = { state.sharing = null },
        )
    }
    // Phone build: the first upload asks for the gallery's token, then goes on.
    state.galleryUpload?.let { spec ->
        GalleryTokenDialog(runtime.widgets.gallery, onDismiss = { state.galleryUpload = null }) {
            state.galleryUpload = null
            runtime.widgets.gallery.upload(spec)
        }
    }
}

@Composable
private fun Modifier.safePadding() = windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))

@Composable
private fun SystemBarFrames() {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val status = WindowInsets.statusBars
    val nav = WindowInsets.navigationBars
    with(density) {
        val top = status.getTop(density).toDp()
        val bottom = nav.getBottom(density).toDp()
        // Three-button navigation stands at a side in a phone's landscape.
        val left = nav.getLeft(density, direction).toDp()
        val right = nav.getRight(density, direction).toDp()
        val status = Style.STATUS_BAR
        val navigation = Style.NAVIGATION_BAR
        Box(Modifier.fillMaxSize()) {
            fun Dp.band() = takeIf { it >= 8.dp }
            val across = Modifier.fillMaxWidth()
            top.band()?.let { Band(across.align(Alignment.TopCenter).height(it), status) { w -> Rect(0f, size.height - w, size.width, size.height) } }
            bottom.band()?.let { Band(across.align(Alignment.BottomCenter).height(it), navigation) { w -> Rect(0f, 0f, size.width, w) } }
            val between = Modifier.fillMaxSize().padding(top = top + EdgeGap, bottom = bottom + EdgeGap)
            left.band()?.let { Band(between.wrapContentWidth(AbsoluteAlignment.Left).width(it), navigation) { w -> Rect(size.width - w, 0f, size.width, size.height) } }
            right.band()?.let { Band(between.wrapContentWidth(AbsoluteAlignment.Right).width(it), navigation) { w -> Rect(0f, 0f, w, size.height) } }
        }
    }
}

@Composable
private fun Band(
    modifier: Modifier,
    bar: Style.Bar,
    line: DrawScope.(width: Float) -> Rect,
) {
    val fill = LauncherStyle.barFill(bar) ?: return
    val border = LauncherStyle.barLine(bar)
    val width = LauncherStyle.barLineWidth(bar)
    Box(
        modifier.background(fill).drawBehind {
            if (border == null || width == 0.dp) return@drawBehind
            val r = line(width.toPx())
            drawRect(border, r.topLeft, r.size)
        },
    )
}

@Composable
private fun Modifier.placedWhile(shown: () -> Boolean): Modifier {
    val kept = remember { arrayOfNulls<Constraints>(1) }
    return layout { measurable, constraints ->
        val show = shown()
        if (show || kept[0] == null) kept[0] = constraints
        val placeable = measurable.measure(kept[0]!!)
        layout(constraints.constrainWidth(placeable.width), constraints.constrainHeight(placeable.height)) {
            if (show) placeable.place(0, 0)
        }
    }
}

private fun Modifier.leavesWith(state: LauncherState): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val height = if (state.drawer.value > 0.01f) 0 else placeable.height
        layout(placeable.width, height) { placeable.place(0, height - placeable.height) }
    }.graphicsLayer {
        val out = (state.drawer.value * 2f).coerceIn(0f, 1f)
        alpha = 1f - out
        translationY = out * size.height
    }
