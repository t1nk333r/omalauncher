package dev.omalauncher.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.key
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import android.app.WallpaperManager
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.snapshotFlow
import dev.omalauncher.dockKeyOf
import dev.omalauncher.AppWidgetSetupActivity
import dev.omalauncher.widgets.AppWidgetItem
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.omalauncher.widgets.FACE_PAGE
import dev.omalauncher.widgets.isFacePage
import dev.omalauncher.widgets.lang.OwlKind
import dev.omalauncher.widgets.Folder
import dev.omalauncher.widgets.HomeItem
import dev.omalauncher.widgets.Screen
import dev.omalauncher.widgets.Shortcut
import dev.omalauncher.widgets.WidgetItem
import dev.omalauncher.widgets.WidgetSpec
import dev.omalauncher.widgets.app
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.systemBars
import dev.omalauncher.theme.Style
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.res.stringResource
import dev.omalauncher.R
import dev.omalauncher.system.ScreenLock
import dev.omalauncher.Runtime
import dev.omalauncher.linux.LinuxState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import dev.omalauncher.widgets.render.LocalHomeTiles
import dev.omalauncher.widgets.editWidgetCommand
import dev.omalauncher.widgets.fixDependenciesCommand
import dev.omalauncher.landingSlot
import dev.omalauncher.widgets.newOwlCommand
import dev.omalauncher.ui.LauncherDirection
import dev.omalauncher.ui.LeftToRight
import dev.omalauncher.ui.BracketAction
import dev.omalauncher.ui.EdgeGap
import dev.omalauncher.ui.ExtraKeys
import dev.omalauncher.ui.ExtraKeysHeight
import dev.omalauncher.ui.HomeGap
import dev.omalauncher.ui.KeyboardSink
import dev.omalauncher.ui.LauncherStyle
import dev.omalauncher.ui.MenuItems
import dev.omalauncher.ui.Mono
import dev.omalauncher.ui.Palette
import dev.omalauncher.ui.TextSize
import dev.omalauncher.ui.extraKeysWanted
import dev.omalauncher.ui.frame
import dev.omalauncher.ui.passesKeys
import dev.omalauncher.ui.settings.SettingsPage
import dev.omalauncher.ui.keyActivated
import dev.omalauncher.ui.AppWidgetTile
import dev.omalauncher.ui.unlock

@Composable
fun HomeScreen(
    runtime: Runtime,
    state: LauncherState,
    modifier: Modifier = Modifier,
) {
    val engine = runtime.widgets
    val linuxState = linuxPhase(runtime)
    val arrange = remember { Arrange() }
    val swiper = rememberHomeSwiper(runtime, state)
    // The dock frames the slot a carried app would take: cleared with the carry, however it ends.
    LaunchedEffect(arrange) { snapshotFlow { arrange.dockSlot }.collect { state.dockHover = it } }
    val screen =
        when {
            coverScreen() -> Screen.COVER
            unfoldedScreen() -> Screen.UNFOLDED
            else -> Screen.MAIN
        }
    SideEffect { engine.show(screen) }
    val per = if (showsTwoPages(windowSize())) 2 else 1
    val arranging = state.editing != null || arrange.carry != null
    val pageNumbers =
        pagerPages(
            engine.pages,
            lastEmpty = engine.itemsOn(engine.pages.last()).isEmpty(),
            // Compose's pager: a page added before the one on screen would shift it under the finger.
            emptyPageLeft = LauncherStyle.emptyPageLeft,
            emptyPageRight = LauncherStyle.emptyPageRight || arranging,
        )
    fun faceOn(page: Int?) = page?.let { engine.layout.owner(engine.itemsOn(it)) as? WidgetItem }?.takeIf { it.isFace }
    fun full(page: Int?) = page != null && (isFacePage(page) || faceOn(page) != null)
    val slots = if (engine.loaded) slotsOf(pageNumbers, per, ::full) else emptyList()
    fun slotOf(page: Int) = slots.indexOfFirst { page in it }
    fun homePage() = homePageIn(engine.pages, LauncherStyle.homePage)
    val pager = key(engine.loaded) { rememberPagerState(initialPage = slotOf(homePage()).coerceAtLeast(0)) { slots.size } }
    var showPage by remember { mutableStateOf<Int?>(null) }
    val currentSlots by rememberUpdatedState(slots)
    LaunchedEffect(showPage) {
        val page = showPage ?: return@LaunchedEffect
        try {
            withTimeoutOrNull(2_000) { snapshotFlow { currentSlots.indexOfFirst { page in it } }.first { it >= 0 } }?.let { pager.scrollToPage(it) }
        } finally {
            if (showPage == page) showPage = null
        }
    }
    // Finishing arranging drops the empty page; leave it if the pager was showing it.
    LaunchedEffect(slots.size) { if (pager.currentPage >= pager.pageCount && pager.pageCount > 0) pager.scrollToPage(pager.pageCount - 1) }

    val terminals = runtime.terminals
    val swipesOn = !terminals.typing && state.editing == null && arrange.folder == null && !terminals.locked
    val editing = state.editing != null || arrange.folder != null
    SideEffect { terminals.editing = editing }
    // A BackHandler composed later takes Back first.
    BackHandler(enabled = terminals.locked) { terminals.unlock() }
    BackHandler(enabled = terminals.typing) { terminals.deactivate() }
    val page = terminals.browser
    BackHandler(enabled = page != null && page.canGoBack) { page?.back() }
    BackHandler(enabled = state.homeMenuOpen) { state.homeMenuOpen = false }
    BackHandler(enabled = arrange.folder != null && !state.homeMenuOpen) { arrange.folder = null }
    val context = LocalContext.current
    // After the folder's, so back puts down an app selected in it before closing it.
    BackHandler(enabled = state.editing != null && !state.homeMenuOpen) { state.editing = null }
    LaunchedEffect(arrange.folder) {
        if (arrange.folder == null && engine.shortcuts.items.any { it.key == state.editing && it.folder != null }) state.editing = null
    }
    LaunchedEffect(engine) {
        engine.launcherAction = { action ->
            when (action) {
                // "themes" from before the screen was style; widgets still send it.
                "style", "themes" -> state.show(SettingsPage.Style)
                "agents" -> state.show(SettingsPage.Agents)
                "store" -> state.show(SettingsPage.Store)
                "store:apps" -> state.show(SettingsPage.AppStore)
                "linux" -> state.show(SettingsPage.Linux)
                "drawer" -> state.open()
                "settings" -> state.show()
                // Phone build, for the drawer panel: closing it; the bar's text to the agent or the web, as the bar
                // sends it; and listing hidden apps, behind the fingerprint or screen lock with drawer.lock-hidden.
                "close" -> state.close()
                "cancel" -> state.selection = null
                "ask" -> state.promptRequest = PromptRequest.Send
                "web" -> state.promptRequest = PromptRequest.Web
                "hidden" ->
                    when {
                        !state.showHidden && LauncherStyle.drawerLock ->
                            unlock(context, "show hidden apps") { if (state.drawer.value > 0.01f) state.showHidden = true }
                        else -> {
                            state.showHidden = !state.showHidden
                            // Hidden apps picked while listed would otherwise stay picked out of sight.
                            if (!state.showHidden) state.selection = state.selection?.let { (it - runtime.hiddenApps.keys).ifEmpty { null } }
                        }
                    }
                "lock" -> if (runtime.gestures.canLock && !ScreenLock.lock()) state.show(SettingsPage.Permissions)
                else ->
                    action.removePrefix("page:").takeIf { it != action }?.toIntOrNull()?.let {
                        state.close()
                        state.closePull()
                        state.closeScreens()
                        engine.openScreen = null
                        state.requestedPage = it
                    }
            }
        }
    }
    var shownPer by remember { mutableIntStateOf(per) }
    LaunchedEffect(per) {
        if (per == shownPer) return@LaunchedEffect
        val i = slotOf(engine.activePage)
        shownPer = per
        if (i >= 0) pager.scrollToPage(i)
    }
    val lastPage = remember { HashMap<Screen, Int>() }
    var shownScreen by remember { mutableStateOf(screen) }
    LaunchedEffect(screen) {
        if (screen == shownScreen) return@LaunchedEffect
        shownScreen = screen
        state.editing = null
        arrange.folder = null
        arrange.drop()
        showPage = lastPage[screen] ?: homePage()
    }
    val listed = remember { arrayOf(slots) }
    LaunchedEffect(pager.currentPage, slots, engine.loaded) {
        if (!engine.loaded) return@LaunchedEffect
        if (slots != listed[0]) {
            if (listed[0].isEmpty()) engine.activePage = slots.getOrNull(pager.currentPage)?.first() ?: 1
            listed[0] = slots
            val i = slotOf(engine.activePage)
            if (showPage == null && i >= 0 && i != pager.currentPage) {
                pager.scrollToPage(i)
                return@LaunchedEffect
            }
        }
        engine.activePage = slots.getOrNull(pager.currentPage)?.first() ?: 1
        if (engine.layout.screen == shownScreen && showPage == null) lastPage[shownScreen] = engine.activePage
        state.currentPage = engine.activePage.takeIf { it >= 1 && !full(it) } ?: 1
    }
    val shown = slots.getOrElse(pager.currentPage) { listOf(1) }
    val faceTyping = shown.mapNotNull(::faceOn).any { f -> engine.instance(f.spec)?.let(terminals::typingIn) == true }
    val faceShowing = shown.all(::full)
    val statusBarAway = shown.all { faceOn(it)?.let { f -> engine.instance(f.spec) }?.showsStatusBar() == false }
    LaunchedEffect(engine, shown) {
        snapshotFlow {
            val showing = shown.flatMap(engine::itemsOn).filterIsInstance<WidgetItem>().mapNotNullTo(HashSet()) { engine.instance(it.spec) }
            showing to showing.filterTo(HashSet()) { it.holdsHome() }
        }.collect { (showing, holding) -> terminals.holdWidgets(showing, holding) }
    }
    val fullSlots = slots.map { it.all(::full) }
    SideEffect {
        state.faceShowing = faceShowing
        state.statusBarAway = statusBarAway
        state.barShift = { barShift(fullSlots, pager.currentPage + pager.currentPageOffsetFraction) }
    }
    // Android passes the wallpaper offsets on to our live wallpaper.
    val view = LocalView.current
    DisposableEffect(engine, view) {
        engine.view = view
        onDispose { if (engine.view === view) engine.view = null }
    }
    LaunchedEffect(pager, view) {
        val wallpapers = WallpaperManager.getInstance(view.context)
        snapshotFlow {
            val last = pager.pageCount - 1
            val offset = if (last <= 0 || !LauncherStyle.parallax) 0.5f else ((pager.currentPage + pager.currentPageOffsetFraction) / last).coerceIn(0f, 1f)
            // A live wallpaper just picked starts out centered.
            offset to runtime.themes.wallpaperBehind
        }.collect { (offset, behind) ->
            state.wallpaperOffset = offset
            if (behind) {
                view.windowToken?.let {
                    wallpapers.setWallpaperOffsetSteps(if (pager.pageCount > 1) 1f / (pager.pageCount - 1) else 1f, 1f)
                    wallpapers.setWallpaperOffsets(it, offset, 0.5f)
                }
            }
        }
    }
    LaunchedEffect(pager.currentPage) { terminals.deactivate() }
    val typing = terminals.active != null
    LaunchedEffect(typing) { if (!typing) terminals.keyboard?.hide() }
    DisposableEffect(state) {
        state.onHomeAgain = { if (arrange.folder != null) arrange.folder = null else state.requestedPage = homePage() }
        onDispose { state.onHomeAgain = {} }
    }
    LaunchedEffect(state.requestedPage) {
        state.requestedPage?.let { slotOf(it).takeIf { i -> i >= 0 }?.let { i -> pager.animateScrollToPage(i) } }
        state.requestedPage = null
    }

    fun remove(item: HomeItem) {
        state.editing = null
        when (item) {
            is WidgetItem -> engine.removeWidget(item.spec)
            is Shortcut, is Folder -> engine.shortcuts.remove(item.key)
            is AppWidgetItem -> engine.appWidgets.remove(item.key)
        }
        engine.layout.remove(item.key)
    }

    fun edit(spec: WidgetSpec) {
        state.editing = null
        state.withAgent(runtime, "Edit ${spec.name}") { editWidgetCommand(it, spec) }
    }

    fun editByVoice(spec: WidgetSpec) {
        state.editing = null
        runtime.editByVoice(spec)
    }

    val density = LocalDensity.current
    val ime = WindowInsets.ime
    @OptIn(ExperimentalLayoutApi::class)
    val imeTarget = WindowInsets.imeAnimationTarget
    val statusBar = WindowInsets.statusBars.union(WindowInsets.displayCutout)
    // Android: Back with the soft keyboard up only reaches the keyboard app, which closes itself. Hiding it again while a
    // back swipe still drives its animation leaves home taking no touches.
    LaunchedEffect(terminals) {
        snapshotFlow { ime.getBottom(density) > 0 }.collect { shown ->
            if (!shown && (terminals.keyboard?.wanted == true || terminals.field != null)) terminals.deactivate()
        }
    }
    LaunchedEffect(terminals) {
        snapshotFlow { imeTarget.getBottom(density) == 0 && (terminals.keyboard?.wanted == true || terminals.field != null) }
            .collect { terminals.keyboardLeaving = it }
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val extraKeys = terminals.active != null && extraKeysWanted()
    val side = homeSide()
    val focusManager = LocalFocusManager.current
    val turned = homeTurned()
    val sideRoom = sideWidth(runtime)
    // Without the bar on home (home.prompt-bar), only the gap to the edge stays below the strip.
    val barRoom =
        if (!barOnHome(runtime)) {
            EdgeGap
        } else {
            with(density) { state.barHeight.takeIf { it > 0 }?.toDp() ?: (PromptBarHeight + HomeGap + EdgeGap) }
        }
    LaunchedEffect(extraKeys) { if (!extraKeys) terminals.extraKeys = null }
    Box(
        modifier
            .onGloballyPositioned { origin = it.positionInWindow() }
            .pointerInput(terminals, swiper) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val start = down.position
                    val windowStart = origin + start
                    if (terminals.keyboardButton?.contains(windowStart) == true) return@awaitEachGesture
                    terminals.pressAt(windowStart)
                    val term = terminals.terminalAt(windowStart)
                    val wasActive = term != null && terminals.active === term
                    // The active tile owns this press. Take it before the overlay, which would
                    // otherwise scroll the same drag again on the places it can hear.
                    if (wasActive) down.consume()
                    var scrolling = false
                    var turnedPage = false
                    // Handed to home's swipe (search, the drawer, the shade), as a swipe on any other tile would be.
                    var homing = false
                    val tracker = VelocityTracker().apply { addPosition(down.uptimeMillis, start) }
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            if (scrolling) terminals.endDrag()
                            if (homing) swiper.stop(0f)
                            break
                        }
                        val delta = change.position - start
                        tracker.addPosition(change.uptimeMillis, change.position)
                        if (!scrolling && !turnedPage && !homing && term != null && delta.getDistance() > slop) {
                            // Read now, not when the press began: home's swipes stay off while a tile is in use.
                            val homeTakes = !terminals.typing && state.editing == null && arrange.folder == null && swiper.wants(delta.y)
                            when (terminalGesture(wasActive, delta.x, delta.y, homeTakes)) {
                                TerminalGesture.TurnPage -> turnedPage = true
                                TerminalGesture.ScrollTile -> scrolling = true
                                TerminalGesture.Home -> {
                                    homing = true
                                    change.consume()
                                    swiper.start()
                                    swiper.drag(delta.y)
                                    // A flick can cross the slop as it lifts: finish it here, or the drawer stays ajar.
                                    if (!change.pressed) {
                                        swiper.stop(tracker.calculateVelocity().y)
                                        break
                                    }
                                    continue
                                }
                            }
                        }
                        when {
                            homing -> {
                                change.consume()
                                if (change.pressed) {
                                    swiper.drag(change.position.y - change.previousPosition.y)
                                } else {
                                    swiper.stop(tracker.calculateVelocity().y)
                                    break
                                }
                            }
                            scrolling && term != null -> {
                                change.consume()
                                if (change.pressed) {
                                    terminals.drag(term, down.id.value.toInt(), windowStart, origin + change.position, wasActive)
                                } else {
                                    terminals.endDrag()
                                    break
                                }
                            }
                            !change.pressed -> {
                                if (!turnedPage && delta.getDistance() <= slop) {
                                    if (wasActive) {
                                        change.consume()
                                        terminals.clickAt(windowStart)
                                    } else {
                                        terminals.activateAt(windowStart)
                                    }
                                }
                                break
                            }
                            turnedPage -> break
                        }
                    }
                }
            },
    ) {
        AndroidView(
            factory = { KeyboardSink(it, runtime.keyboard).also { sink -> terminals.keyboard = sink } },
            onRelease = { if (terminals.keyboard === it) terminals.keyboard = null },
            modifier = Modifier.size(1.dp),
        )
    CompositionLocalProvider(LocalHomeTiles provides terminals) {
    Column(
        Modifier
            .fillMaxSize()
            .homeSwipe(runtime, state, enabled = swipesOn)
            // A widget's list at its end hands on the swipe, so pulling one down at its top still opens search.
            .homeSwipeAfterScroll(swiper, enabled = swipesOn)
            .graphicsLayer {
                val keys = if (extraKeys) terminals.extraKeysHeight.takeIf { it > 0f } ?: ExtraKeysHeight.toPx() else 0f
                translationY =
                    -terminals.liftFor(
                        imeHeight = ime.getBottom(density),
                        imeTarget = imeTarget.getBottom(density),
                        windowHeight = view.height,
                        margin = 8.dp.toPx() + keys,
                        top = statusBar.getTop(density) + EdgeGap.toPx(),
                        minHeight = 64.dp.toPx(),
                    )
            }
            .drawWithContent {
                // Reading the keyboard's inset would draw this again on each frame it slides.
                val keyboard = if (!terminals.typing || faceTyping) 0 else ime.getBottom(density)
                if (keyboard == 0) {
                    drawContent()
                } else {
                    val keys = if (extraKeys) terminals.extraKeysHeight.takeIf { it > 0f } ?: ExtraKeysHeight.toPx() else 0f
                    val lift = terminals.lift - origin.y
                    clipRect(
                        top = statusBar.getTop(density) + lift,
                        bottom = view.height - keyboard - keys - 8.dp.toPx() + lift,
                    ) { this@drawWithContent.drawContent() }
                }
            }
    ) {
        @OptIn(ExperimentalLayoutApi::class)
        val bars = (if (LauncherStyle.style[Style.STATUS_BAR_SHOWN]) WindowInsets.systemBarsIgnoringVisibility else WindowInsets.systemBars).union(WindowInsets.displayCutout)
        val direction = LocalLayoutDirection.current
        val keepClear =
            with(density) {
                GridPad(
                    left = bars.getLeft(density, direction) + if (side == HomeSide.Left) sideRoom.roundToPx() else 0,
                    top = bars.getTop(density),
                    right = bars.getRight(density, direction) + if (side == HomeSide.Right) sideRoom.roundToPx() else 0,
                    bottom = bars.getBottom(density) + if (side != null) 0 else barRoom.roundToPx(),
                )
            }
        LeftToRight {
        HomeGrid(
            pager = pager,
            keepClear = keepClear,
            slots = slots,
            full = ::full,
            itemsOn = engine::itemsOn,
            layout = engine.layout,
            arrange = arrange,
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    // Compose's focus search passes over the recent apps going Down out of the tiles.
                    .focusProperties { onExit = { if (requestedFocusDirection == FocusDirection.Down) state.stripEntry.requestFocus() } }
                    .then(
                        if (side == null) {
                            Modifier
                        } else {
                            Modifier.onKeyEvent { e ->
                                val direction =
                                    when (e.key) {
                                        Key.DirectionDown -> FocusDirection.Down
                                        Key.DirectionLeft -> FocusDirection.Left.takeIf { side == HomeSide.Left }
                                        Key.DirectionRight -> FocusDirection.Right.takeIf { side == HomeSide.Right }
                                        else -> null
                                    } ?: return@onKeyEvent false
                                e.type == KeyEventType.KeyDown && (focusManager.moveFocus(direction) || state.stripEntry.requestFocus())
                            }
                        },
                    )
                    .focusRequester(state.homeEntry)
                    .focusGroup(),
            selected = state.editing,
            locked = terminals.locked,
            onSelect = { state.editing = it },
            actions = { item ->
                val app = (item as? Shortcut)?.component?.let { runtime.androidApps.pinned(it, item.profile) }
                val (menu, offered) =
                    offeredShortcuts(item.key) {
                        app?.let { shortcutMenu(runtime, it, page = { item.page }, onOpen = { arrange.folder = null }) }
                    }
                val spec = if (item is WidgetItem) item.spec else (item as? Shortcut)?.owl?.let(engine.specs::app)
                // Phone build: one the user wrote or changed goes to their gallery; deciding reads its file.
                val uploadable by produceState(false, spec) { value = spec != null && withContext(Dispatchers.IO) { engine.canUpload(spec) } }
                if (offered != null) LauncherDirection { Column {
                    if (menu != null && offered.isNotEmpty()) {
                        MenuItems(emptyList(), { state.editing = null }, minWidth = 160.dp, itemPadding = 12.dp) {
                            ShortcutRows(offered, menu, { state.editing = null }, TextSize.Item, rule = false)
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    EditBar {
                        if (spec != null) EditAction(stringResource(R.string.home_edit)) { edit(spec) }
                        if (spec != null && runtime.voice.canTalk) VoiceEditAction { editByVoice(spec) }
                        if (spec != null && !engine.isAgentWidget(spec)) {
                            EditAction(stringResource(R.string.home_share)) {
                                state.editing = null
                                state.sharing = spec
                            }
                        }
                        if (spec != null && uploadable) {
                            EditAction(stringResource(R.string.phone_gallery_upload)) {
                                state.editing = null
                                if (engine.gallery.hasToken) engine.gallery.upload(spec) else state.galleryUpload = spec
                            }
                        }
                        if (item is WidgetItem) GlassActions(engine.layout, item.spec.file.name)
                        // An Android widget that lets its settings change later, in its own screen.
                        if (item is AppWidgetItem && engine.appWidgets.reconfigurable(item.id)) {
                            EditAction(stringResource(R.string.phone_home_widget_settings)) {
                                state.editing = null
                                view.context.startActivity(AppWidgetSetupActivity.reconfigure(view.context, item.id))
                            }
                        }
                        EditAction(stringResource(R.string.home_remove), Palette.red) { remove(item) }
                    }
                } }
            },
            // Compose skips a function of its own when its tile didn't change; a lambda's body here would run for every tile.
            render = { item, placed, selected -> HomeTile(item, placed, selected, runtime, state, arrange, turned, linuxState, swiper.takeIf { swipesOn }) },
            // The strip's room (the dock or recent apps) and the pill's above it: kept while they're empty, so tiles don't
            // reflow when they fill, and still home's to swipe and long-press there until they do.
            room = if (side == null) homeStripRoom(runtime) else 0.dp,
            turned = turned,
            side = side,
            per = per,
            onLongPressEmpty = { state.homeMenuOpen = true },
            onDoubleTap = runtime.doubleTapAction(state) { state.show(SettingsPage.Gestures) },
            feed = { page ->
                val agent = runtime.agents.default?.name
                LauncherDirection {
                PageInvite(
                    stringResource(R.string.home_face_invite_title),
                    agent?.let { stringResource(R.string.home_face_invite_text, it) } ?: stringResource(R.string.home_face_invite_text_no_agent),
                    agent,
                    onBrowse = { state.show(SettingsPage.FaceStore) },
                ) {
                    if (linuxState == LinuxPhase.Installed) {
                        state.withAgent(runtime, "New face") { newOwlCommand(it, OwlKind.Face, page) }
                    } else {
                        state.show(SettingsPage.Linux)
                    }
                }
                }
            },
            invite = {
                val agent = runtime.agents.default?.name
                LauncherDirection {
                PageInvite(
                    stringResource(R.string.home_widget_invite_title),
                    agent?.let { stringResource(R.string.home_widget_invite_text, it) } ?: stringResource(R.string.home_widget_invite_text_no_agent),
                    agent,
                    onBrowse = { state.show(SettingsPage.Store) },
                ) {
                    if (linuxState == LinuxPhase.Installed) {
                        state.withAgent(runtime, "New widget") { newOwlCommand(it, OwlKind.Widget) }
                    } else {
                        state.show(SettingsPage.Linux)
                    }
                }
                }
            },
            onNoRoom = { item ->
                val turn = engine.placedOnPhone(item)
                val page = engine.moveToFreePage(item)
                if (turn) showPage = page
            },
            onMove = { item, page ->
                engine.moveToPage(item, page)
                showPage = page
            },
            onRelocate = engine::moveToPage,
            autoSortAsked = state.autoSortAsked,
            onAutoSorted = { state.autoSortAsked = false },
            // An app carried down onto the dock moves into it: off home, into the slot it's dropped on.
            dockHeight = if (side == null && LauncherStyle.dockShown) stripHeight else 0.dp,
            dockSlotFor = { app, slot -> dockKeyOf(app.key)?.let { landingSlot(runtime.dock.keys, it, slot) }?.takeIf { LauncherStyle.dockShown } },
            onDock = { app, slot ->
                val key = dockKeyOf(app.key)
                if (key == null || (key !in runtime.dock && runtime.dock.full)) {
                    false
                } else {
                    runtime.dock.insert(key, slot)
                    remove(app)
                    true
                }
            },
            onCellAt = { state.homeCellAt = it },
            onGroup = { app, target -> engine.shortcuts.group(app, target) },
            onReorder = { app, before -> engine.shortcuts.moveBefore(app.key, before) },
            onRenameFolder = { folder, name -> engine.shortcuts.rename(folder.key, name) },
        )
        }
    }
    }

    // Over the pages, so a widget that covers the tile area can't cover the way out.
    if (terminals.locked) {
        LockCue(
            face = faceShowing,
            onUnlock = terminals::unlock,
        )
    }

    if (extraKeys) {
        ExtraKeys(
            runtime,
            Modifier
                .align(Alignment.BottomCenter)
                .imePadding()
                .onGloballyPositioned {
                    terminals.extraKeys = it.boundsInWindow()
                    terminals.extraKeysHeight = it.size.height.toFloat()
                },
        )
    }

    }
}


/**
 * The room below the grid for the strip (the dock or recent apps), the pill above it and the settings strip above
 * both, each only while it shows.
 * Added up in whole pixels, as the column drawing them rounds each part, so the pill can't reach into the grid's gap.
 */
@Composable
internal fun homeStripRoom(runtime: Runtime): Dp {
    // The dock's own height; strip.owl's as it measured.
    val recent = stripRoom(runtime, vertical = false)
    return with(LocalDensity.current) {
        val strip = if (!LauncherStyle.recentApps) 0 else if (LauncherStyle.dockShown) stripHeight.roundToPx() else recent.roundToPx()
        val pill = if (LauncherStyle.homePill && pillLabel(runtime.gestures.swipeDown) != null) PillHeight.roundToPx() + HomeGap.roundToPx() else 0
        (strip + pill + LauncherStyle.settingsStrip.roundToPx()).toDp()
    }
}

/** Whether the prompt bar stays on home: style says so, or nothing else opens the app panel (no swipe, no pill). */
internal fun barOnHome(runtime: Runtime) = LauncherStyle.promptBarOnHome || !runtime.gestures.reachPanel

@Composable
private fun PageInvite(
    title: String,
    text: String,
    agent: String?,
    onBrowse: () -> Unit,
    onCreate: () -> Unit,
) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 360.dp)
                .frame(1.dp, Palette.border, Palette.background.copy(alpha = 0.85f))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(title, style = Mono.copy(color = Palette.accent))
            BasicText(text, style = Mono)
            Column(Modifier.offset(x = (-8).dp)) {
                BracketAction(createWithLabel(agent), Palette.accent, onClick = onCreate)
                BracketAction(stringResource(R.string.home_browse_store), Palette.accent, onClick = onBrowse)
            }
        }
    }
}

@Composable
internal fun createWithLabel(agent: String?): String =
    agent?.let { stringResource(R.string.home_create_with, it.lowercase()) } ?: stringResource(R.string.home_create_with_an_agent)

internal fun pagerPages(
    pages: List<Int>,
    lastEmpty: Boolean,
    emptyPageLeft: Boolean,
    emptyPageRight: Boolean,
): List<Int> {
    val withFace = if (emptyPageLeft) listOf(minOf(pages.first(), FACE_PAGE + 1) - 1) + pages else pages
    return if (!emptyPageRight || lastEmpty) withFace else withFace + (withFace.last() + 1)
}

internal fun homePageIn(
    pages: List<Int>,
    wanted: Int,
): Int = pages.firstOrNull { it >= wanted } ?: pages.last()

internal fun slotsOf(
    pages: List<Int>,
    per: Int,
    full: (Int) -> Boolean,
): List<List<Int>> {
    if (per == 1) return pages.map { listOf(it) }
    val slots = ArrayList<List<Int>>()
    var i = 0
    while (i < pages.size) {
        val page = pages[i]
        val next = pages.getOrNull(i + 1)
        slots +=
            when {
                full(page) -> listOf(page)
                next == null -> listOf(page, page + 1)
                full(next) -> listOf(page)
                else -> listOf(page, next).also { i++ }
            }
        i++
    }
    return slots
}

internal fun barShift(
    full: List<Boolean>,
    position: Float,
): Float {
    val left = kotlin.math.floor(position).toInt()
    val f = position - left
    val leftFull = full.getOrElse(left) { false }
    val rightFull = full.getOrElse(left + 1) { leftFull }
    return when {
        !leftFull && !rightFull -> 0f
        !leftFull -> -f
        !rightFull -> 1f - f
        else -> 1f
    }
}

@Composable
private fun HomeTile(
    item: HomeItem,
    placed: Modifier,
    selected: Boolean,
    runtime: Runtime,
    state: LauncherState,
    arrange: Arrange,
    turned: Boolean,
    linuxState: LinuxPhase,
    /** Phone build: home's swipe for an Android widget's tile, null while home's swipes are off. */
    swiper: HomeSwiper?,
) {
    val engine = runtime.widgets
    val terminals = runtime.terminals
    val density = LocalDensity.current
    val open: () -> Unit =
        when (item) {
            is WidgetItem -> { -> engine.tap(item.spec) }
            is Shortcut -> { ->
                arrange.folder = null
                runtime.open(item)
            }
            is Folder -> { -> arrange.folder = item.key }
            // Phone build: an Android widget takes its own taps.
            is AppWidgetItem -> { -> }
        }
    var keyed by remember(item.key) { mutableStateOf(false) }
    val inside = remember(item.key) { FocusRequester() }
    val keyOpen: () -> Unit = if (item is WidgetItem && item.spec.program?.onTap == null) { { inside.requestFocus() } } else open
    val tile = placed.passesKeys(state.homeEntry).keyActivated(keyOpen, { state.editing = item.key }, inside) { keyed = it.hasFocus }
    val highlighted = selected || keyed
    when (item) {
        is WidgetItem -> {
            val instance = engine.instance(item.spec)
            val typing = instance != null && terminals.typingIn(instance)
            WidgetTile(
                spec = item.spec,
                instance = engine.instance(item.spec),
                cells = (if (item.isFace) engine.layout.grid else engine.layout.cell(item.key)?.let { it.w to it.h })?.let { (w, h) -> if (turned) h to w else w to h },
                focused = highlighted || (typing && !item.isFace),
                keyboard = if (typing && item.isFace) terminals.cut else 0f,
                modifier =
                    if (typing && item.isFace) {
                        tile.onGloballyPositioned { terminals.tile = it.boundsInWindow().translate(0f, terminals.lift) }
                    } else if (typing) {
                        tile
                            .onGloballyPositioned { terminals.tile = it.boundsInWindow().translate(0f, terminals.lift) }
                            .padding(bottom = with(density) { terminals.cut.toDp() })
                    } else {
                        tile
                    },
                onTap = open,
                needs = engine.missing[item.spec.file.name].orEmpty(),
                install = engine.installs[item.spec.file.name],
                onInstall = { engine.installDependencies(item.spec) },
                waitsForLinux = if (engine.waitsForLinux(item.spec)) linuxState else null,
                onInstallLinux = { state.show(SettingsPage.Linux) },
                glass = engine.layout.glass(item.spec.file.name),
                onFix = { log -> state.withAgent(runtime, "Fix ${item.spec.name}") { fixDependenciesCommand(it, item.spec, log) } },
            )
        }
        is Shortcut ->
            ShortcutTile(
                shortcut = item,
                label = runtime.shortcutLabel(item),
                icon = runtime.shortcutIcon(item, LauncherStyle.monochromeIcons),
                focused = highlighted,
                modifier = tile,
                onTap = open,
                paused = runtime.androidApps.paused(item.profile),
                clone = runtime.androidApps.cloned(item.profile),
                dot = runtime.hasDot(item),
            )
        is Folder ->
            FolderTile(
                folder = item,
                icons = item.apps.take(4).map { runtime.shortcutIcon(it, LauncherStyle.monochromeIcons) },
                labels = item.apps.take(4).map { runtime.shortcutLabel(it) },
                focused = highlighted,
                modifier = tile,
                onTap = open,
                dot = item.apps.any(runtime::hasDot),
            )
        is AppWidgetItem -> AppWidgetTile(item, engine.appWidgets, highlighted, tile, swiper)
    }
}

enum class LinuxPhase {
    Checking,
    Installing,
    Installed,

    Stopped,

    Absent,
}

@Composable
fun linuxPhase(runtime: Runtime): LinuxPhase {
    val bootstrap = runtime.bootstrap
    val phases = remember(bootstrap) { bootstrap.state.phases() }
    val initial = remember(bootstrap) { linuxPhase(bootstrap.state.value) }
    return phases.collectAsState(initial).value.stopped(runtime.linuxStopped)
}

internal fun LinuxPhase.stopped(stopped: Boolean) = if (stopped && this == LinuxPhase.Installed) LinuxPhase.Stopped else this

internal fun Flow<LinuxState>.phases(): Flow<LinuxPhase> = map(::linuxPhase).distinctUntilChanged()

private fun linuxPhase(state: LinuxState) =
    when (state) {
        LinuxState.Checking -> LinuxPhase.Checking
        is LinuxState.Installing -> LinuxPhase.Installing
        LinuxState.Installed -> LinuxPhase.Installed
        LinuxState.NotInstalled, is LinuxState.Failed, LinuxState.Removing -> LinuxPhase.Absent
    }
