package dev.omalauncher.ui.home

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.Stable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.core.content.edit
import dev.omalauncher.storage.LauncherData
import dev.omalauncher.system.ScreenLock
import dev.omalauncher.ui.RestrictedSettings
import dev.omalauncher.R
import dev.omalauncher.Runtime
import dev.omalauncher.theme.Style
import dev.omalauncher.theme.StyleStore
import dev.omalauncher.widgets.WidgetEngine
import dev.omalauncher.widgets.WidgetSpec
import dev.omalauncher.widgets.editWidgetCommand
import dev.omalauncher.ui.BelowAnchorEnd
import dev.omalauncher.ui.BracketAction
import dev.omalauncher.ui.ChoicePopup
import dev.omalauncher.ui.Glyph
import dev.omalauncher.ui.LauncherStyle
import dev.omalauncher.ui.Mono
import dev.omalauncher.ui.OverlayPanel
import dev.omalauncher.ui.Palette
import dev.omalauncher.ui.ReadingWidth
import dev.omalauncher.ui.Symbol
import dev.omalauncher.ui.TextSize
import dev.omalauncher.ui.card
import dev.omalauncher.ui.Icons
import dev.omalauncher.ui.frame

enum class GestureAction(
    /** Saved in preferences: never rename. */
    val id: String,
    @StringRes val label: Int,
) {
    Drawer("drawer", R.string.phone_gesture_drawer),
    Search("search", R.string.phone_gesture_search),
    Notifications("notifications", R.string.phone_gesture_notifications),
    Panel("panel", R.string.phone_gesture_panel),
    None("none", R.string.gestures_nothing),
    ;

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id }
    }
}

internal val SwipeUpChoices = listOf(GestureAction.Drawer, GestureAction.Search, GestureAction.Panel, GestureAction.None)

internal val SwipeDownChoices = listOf(GestureAction.Search, GestureAction.Notifications, GestureAction.Drawer, GestureAction.Panel, GestureAction.None)

internal fun reachesPanel(
    up: GestureAction,
    down: GestureAction,
) = up == GestureAction.Panel || listOf(up, down).any { it == GestureAction.Drawer || it == GestureAction.Search }

internal fun pick(
    id: String?,
    choices: List<GestureAction>,
) = GestureAction.of(id)?.takeIf { it in choices } ?: choices.first()

internal fun choiceOf(
    action: GestureAction,
    panel: String,
) = if (action == GestureAction.Panel) panel else action.id

internal fun actionOf(
    choice: String,
    choices: List<GestureAction>,
) = GestureAction.of(choice)?.takeIf { it != GestureAction.Panel && it in choices } ?: GestureAction.Panel

class Gestures(
    internal val context: Context,
    private val style: StyleStore,
) {
    private val prefs = LauncherData.prefs(context)

    private var up by mutableStateOf(saved(SWIPE_UP, SwipeUpChoices))
    private var down by mutableStateOf(saved(SWIPE_DOWN, SwipeDownChoices))

    var swipeUp: GestureAction
        get() = up
        set(action) {
            up = action
            prefs.edit { putString(SWIPE_UP, action.id) }
        }

    var swipeDown: GestureAction
        get() = down
        set(action) {
            down = action
            prefs.edit { putString(SWIPE_DOWN, action.id) }
        }

    var upPanel: String
        get() = LauncherStyle.style[Style.SWIPE_UP]
        set(name) = style.update { it.with(Style.SWIPE_UP, name) }

    var downPanel: String
        get() = LauncherStyle.style[Style.SWIPE_DOWN]
        set(name) = style.update { it.with(Style.SWIPE_DOWN, name) }

    var doubleTap: String
        get() = LauncherStyle.style[Style.DOUBLE_TAP]
        set(choice) = style.update { it.with(Style.DOUBLE_TAP, choice) }

    var swipeUpChoice: String
        get() = choiceOf(swipeUp, upPanel)
        set(choice) {
            val action = actionOf(choice, SwipeUpChoices)
            if (action == GestureAction.Panel) upPanel = choice
            swipeUp = action
        }

    var swipeDownChoice: String
        get() = choiceOf(swipeDown, downPanel)
        set(choice) {
            val action = actionOf(choice, SwipeDownChoices)
            if (action == GestureAction.Panel) downPanel = choice
            swipeDown = action
        }

    val reachPanel get() = reachesPanel(swipeUp, swipeDown)

    val canLock: Boolean get() = ScreenLock.declared(context)

    fun forget(panel: String) {
        if (upPanel == panel) {
            upPanel = Style.SWIPE_UP.default
            if (swipeUp == GestureAction.Panel) swipeUp = SwipeUpChoices.first()
        }
        if (downPanel == panel) {
            downPanel = Style.SWIPE_DOWN.default
            if (swipeDown == GestureAction.Panel) swipeDown = SwipeDownChoices.first()
        }
        if (doubleTap == panel) doubleTap = Style.DOUBLE_TAP.default
    }

    private fun saved(
        key: String,
        choices: List<GestureAction>,
    ) = pick(prefs.getString(key, null), choices)

    companion object {
        const val NONE = "none"
        const val LOCK = "lock"
        private const val SWIPE_UP = "gesture_swipe_up"
        private const val SWIPE_DOWN = "gesture_swipe_down"
    }
}

internal fun Runtime.panelOf(choice: String) = choice.takeIf { it != Gestures.NONE }?.takeIf { widgets.panelInstance(it) != null }

internal fun Runtime.panelLabel(choice: String) =
    when {
        choice == Gestures.NONE -> gestures.context.getString(R.string.gestures_nothing)
        choice == Gestures.LOCK && gestures.canLock -> gestures.context.getString(R.string.gestures_lock)
        else -> widgets.panels().firstOrNull { it.file.name == choice }?.name ?: choice.removeSuffix(".owl")
    }

internal fun Runtime.gestureLabel(
    action: GestureAction,
    up: Boolean,
) =
    if (action == GestureAction.Panel) {
        gestures.context.getString(R.string.phone_gesture_panel_named, panelLabel(if (up) gestures.upPanel else gestures.downPanel))
    } else {
        gestures.context.getString(action.label)
    }

internal fun Runtime.doubleTapAction(
    state: LauncherState,
    onLockOff: () -> Unit,
): (() -> Unit)? {
    val choice = gestures.doubleTap
    return when {
        choice == Gestures.NONE -> null
        choice == Gestures.LOCK -> if (gestures.canLock) ({ if (!ScreenLock.lock()) onLockOff() }) else null
        else -> ({ panelOf(choice)?.let(state::openPull) })
    }
}

internal fun Runtime.gestureProblems(): List<Pair<String, List<String>>> {
    val meanwhile = LinkedHashMap<String, String>()
    val context = gestures.context
    val drawer =
        upPanel()?.let { if (it == WidgetEngine.STOCK_DRAWER) context.getString(R.string.gestures_stock_drawer) else panelLabel(it) }
            ?: context.getString(R.string.gestures_nothing)
    if (gestures.swipeUp == GestureAction.Panel) meanwhile[gestures.upPanel] = context.getString(R.string.phone_gestures_swipe_up_shows, drawer)
    meanwhile[WidgetEngine.DRAWER] = context.getString(R.string.gestures_drawer_shows, drawer)
    if (gestures.swipeDown == GestureAction.Panel) meanwhile[gestures.downPanel] = context.getString(R.string.gestures_swipe_down_nothing)
    meanwhile[gestures.doubleTap] = context.getString(R.string.gestures_double_tap_nothing)
    val panels =
        meanwhile.mapNotNull { (choice, what) ->
            val spec = widgets.panels().firstOrNull { it.file.name == choice && it.error != null } ?: return@mapNotNull null
            spec.file.name to listOf(context.getString(R.string.gestures_until_fixed, what, spec.error!!.lineSequence().first()))
        }
    val keys = widgets.specs.firstOrNull { it.file.name == WidgetEngine.KEYBAR && it.error != null }?.let { it.file.name to listOf(context.getString(R.string.gestures_keybar_until_fixed, it.error!!.lineSequence().first())) }
    val strip =
        widgets.specs.firstOrNull { it.file.name == WidgetEngine.STRIP && it.error != null && LauncherStyle.recentApps }
            ?.let { it.file.name to listOf(context.getString(R.string.gestures_strip_until_fixed, it.error!!.lineSequence().first())) }
    return panels + listOfNotNull(keys, strip)
}

internal fun Runtime.upPanel() = if (gestures.swipeUp == GestureAction.Panel) widgets.drawerPanel() else widgets.appDrawer()

@Composable
internal fun Modifier.drawerSwipe(
    state: LauncherState,
    enabled: Boolean = true,
): Modifier {
    val screenHeight = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    return draggable(
        orientation = Orientation.Vertical,
        enabled = enabled,
        state = rememberDraggableState { dy -> state.dragBy(-dy / screenHeight) },
        onDragStopped = { velocity -> state.settle(velocity) },
    )
}

internal data class HomeSwipe(
    val action: GestureAction,
    val way: Float,
) {
    val dragsDrawer get() = (action == GestureAction.Drawer || action == GestureAction.Panel) && way < 0f

    val pullsPanel get() = action == GestureAction.Panel && way > 0f

    fun along(dy: Float) = dy * way

    fun opensOnRelease(
        distance: Float,
        velocity: Float,
        threshold: Float,
    ) = !dragsDrawer &&
        (action == GestureAction.Search || action == GestureAction.Drawer) &&
        (distance >= threshold || (distance > 0f && along(velocity) > 800f))

    fun browses(drawer: Float) = (action == GestureAction.Drawer || action == GestureAction.Panel) && drawer == 0f

    fun cutOffVelocity(distance: Float) = if (distance > 0f) way * CUT_OFF_FLING else 0f

    private companion object {
        const val CUT_OFF_FLING = 1000f
    }
}

internal fun homeSwipeFor(
    drawer: Float,
    dy: Float,
    up: GestureAction,
    down: GestureAction,
): HomeSwipe {
    val way = if (dy > 0f) 1f else -1f
    val picked = if (dy > 0f) down else up
    return when {
        drawer > 0f -> HomeSwipe(GestureAction.Drawer, -1f)
        // The panel from the top is open: swipes are its own (see pullSwipe).
        picked != GestureAction.None -> HomeSwipe(picked, way)
        // With nothing set for swiping down, the drawer still follows a swipe that starts down and turns up.
        dy > 0f && (up == GestureAction.Drawer || up == GestureAction.Panel) -> HomeSwipe(up, -1f)
        else -> HomeSwipe(GestureAction.None, way)
    }
}

@Stable
internal class HomeSwiper(
    private val runtime: Runtime,
    private val state: LauncherState,
    private val context: Context,
    private val screenHeight: Float,
    private val openDistance: Float,
) {
    private var swipe: HomeSwipe? = null

    private var distance = 0f

    fun wants(dy: Float) = homeSwipeFor(state.drawer.value, dy, runtime.gestures.swipeUp, runtime.gestures.swipeDown).action != GestureAction.None

    fun start() {
        swipe = null
        distance = 0f
    }

    fun drag(dy: Float) {
        if (swipe == null && dy != 0f) {
            val picked = homeSwipeFor(state.drawer.value, dy, runtime.gestures.swipeUp, runtime.gestures.swipeDown)
            // An owl panel from the top is picked as the swipe starts: it comes down from out of sight with the finger.
            swipe =
                if (picked.pullsPanel) {
                    runtime.panelOf(runtime.gestures.downPanel)?.let { name ->
                        state.pulled = name
                        state.startPull()
                        picked
                    } ?: HomeSwipe(GestureAction.None, picked.way)
                } else {
                    picked
                }
            if (picked.action == GestureAction.Notifications) expandNotifications(context)
            if (picked.browses(state.drawer.value)) state.focusSearch = false
        }
        swipe?.let {
            distance += it.along(dy)
            if (it.dragsDrawer) state.dragBy(-dy / screenHeight)
            if (it.pullsPanel) state.pullBy(dy / screenHeight)
        }
    }

    fun stop(velocity: Float) {
        swipe?.let {
            when {
                it.dragsDrawer -> state.settle(velocity)
                it.pullsPanel -> state.settlePull(velocity)
                it.opensOnRelease(distance, velocity, openDistance) -> state.open(search = it.action == GestureAction.Search)
            }
        }
        swipe = null
    }

    fun cutOff() {
        val cut = swipe ?: return
        stop(cut.cutOffVelocity(distance))
    }
}

@Composable
internal fun rememberHomeSwiper(
    runtime: Runtime,
    state: LauncherState,
): HomeSwiper {
    val context = LocalContext.current
    val screenHeight = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    val openDistance = with(LocalDensity.current) { 56.dp.toPx() }
    return remember(runtime, state, context, screenHeight, openDistance) { HomeSwiper(runtime, state, context, screenHeight, openDistance) }
}

@Composable
internal fun Modifier.homeSwipe(
    runtime: Runtime,
    state: LauncherState,
    enabled: Boolean = true,
): Modifier {
    val gestures = runtime.gestures
    val drawerShown by remember(state) { derivedStateOf { state.drawer.value > 0f } }
    // Box is inline in Compose: reading whether the drawer shows here would recompose all of home each time it opens or closes.
    val drags = gestures.swipeUp != GestureAction.None || gestures.swipeDown != GestureAction.None || drawerShown
    val swiper = rememberHomeSwiper(runtime, state)
    // The strips under home leave as the drawer starts to show, under a finger still swiping; their drag never hears it
    // let go, so the swipe ends here.
    DisposableEffect(swiper) { onDispose { swiper.cutOff() } }
    // Compose drops a drag under way when its handler is replaced.
    return draggable(
        orientation = Orientation.Vertical,
        enabled = enabled && drags,
        state = rememberDraggableState { dy -> swiper.drag(dy) },
        onDragStarted = { swiper.start() },
        onDragStopped = { velocity -> swiper.stop(velocity) },
    )
}

@Composable
internal fun Modifier.homeSwipeAfterScroll(
    swiper: HomeSwiper,
    enabled: Boolean,
): Modifier {
    val on by rememberUpdatedState(enabled)
    val connection =
        remember(swiper) {
            object : NestedScrollConnection {
                var active = false

                // Once home has the swipe, all of it is home's: moving back shrinks the swipe, not the list's scroll.
                override fun onPreScroll(
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (!active || source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
                    swiper.drag(available.y)
                    return Offset(0f, available.y)
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
                    if (active) return Offset.Zero
                    if (!on || !swiper.wants(available.y)) return Offset.Zero
                    active = true
                    swiper.start()
                    swiper.drag(available.y)
                    return Offset(0f, available.y)
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (!active) return Velocity.Zero
                    active = false
                    swiper.stop(available.y)
                    return available
                }
            }
        }
    return nestedScroll(connection)
}

@Composable
internal fun Modifier.pullSwipe(state: LauncherState): Modifier {
    val screenHeight = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    val pushToClose =
        remember(state, screenHeight) {
            object : NestedScrollConnection {
                override fun onPreScroll(
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (source != NestedScrollSource.UserInput || available.y <= 0f || state.pull.value >= 1f) return Offset.Zero
                    state.pullBy(available.y / screenHeight)
                    return Offset(0f, available.y)
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (source != NestedScrollSource.UserInput || available.y >= 0f) return Offset.Zero
                    if (state.pull.value >= 1f) state.startPull()
                    state.pullBy(available.y / screenHeight)
                    return Offset(0f, available.y)
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (state.pull.value >= 1f) return Velocity.Zero
                    state.settlePull(available.y)
                    return available
                }
            }
        }
    return nestedScroll(pushToClose).draggable(
        orientation = Orientation.Vertical,
        state = rememberDraggableState { dy -> state.pullBy(dy / screenHeight) },
        onDragStarted = { state.startPull() },
        onDragStopped = { velocity -> state.settlePull(velocity) },
    )
}

val PillHeight = 40.dp

internal fun pillLabel(action: GestureAction) =
    when (action) {
        GestureAction.Search -> "search"
        GestureAction.Notifications -> "notifications"
        GestureAction.Drawer -> "apps"
        GestureAction.Panel -> "more"
        GestureAction.None -> null
    }

@Composable
internal fun HomePill(
    runtime: Runtime,
    state: LauncherState,
    modifier: Modifier = Modifier,
) {
    val action = runtime.gestures.swipeDown
    val label = (if (action == GestureAction.Panel) runtime.panelOf(runtime.gestures.downPanel)?.let { runtime.panelLabel(it) } else null) ?: pillLabel(action) ?: return
    val context = LocalContext.current
    // Only the pill takes touches: beside it, long-presses and swipes are home's as anywhere else.
    Box(Modifier.fillMaxWidth().height(PillHeight), contentAlignment = Alignment.Center) {
        Row(
            modifier
                .fillMaxHeight()
                // Home's glass, as round as the theme's corners allow: a pill with round corners, a box with Omarchy's.
                .frame(LauncherStyle.borderWidth, LauncherStyle.tileBorder, Palette.glass, radius = PillHeight / 2, frosted = true)
                .clickable {
                    when (action) {
                        GestureAction.Search -> state.open(search = true)
                        GestureAction.Drawer -> state.open(search = false)
                        GestureAction.Notifications -> expandNotifications(context)
                        GestureAction.Panel -> runtime.panelOf(runtime.gestures.downPanel)?.let(state::openPull)
                        GestureAction.None -> Unit
                    }
                }.semantics { contentDescription = label }
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (action == GestureAction.Search) {
                Image(Icons.Search, null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(Palette.muted))
                Spacer(Modifier.width(8.dp))
            }
            BasicText(label, style = Mono.copy(color = Palette.foreground, fontSize = TextSize.Item))
        }
    }
}

@Composable
internal fun SettingsStrip(
    runtime: Runtime,
    state: LauncherState,
) {
    val height = LauncherStyle.settingsStrip
    if (height <= 0.dp || state.editing != null) return
    val haptics = LocalHapticFeedback.current
    val description = stringResource(R.string.phone_settings_strip)
    val action = stringResource(R.string.phone_settings_strip_action)
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .homeSwipe(runtime, state)
            .pointerInput(state) {
                detectTapGestures(onLongPress = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    state.show()
                })
            }.semantics {
                contentDescription = description
                onLongClick(action) {
                    state.show()
                    true
                }
            },
    )
}

/**
 * Pulls down Android's notification shade. There's no public call for it: launchers that aren't part of the system,
 * like Lawnchair, call StatusBarManager's hidden expandNotificationsPanel, which needs EXPAND_STATUS_BAR.
 */
@SuppressLint("WrongConstant")
internal fun expandNotifications(context: Context) {
    runCatching {
        Class
            .forName("android.app.StatusBarManager")
            .getMethod("expandNotificationsPanel")
            .invoke(context.getSystemService("statusbar"))
    }.onFailure { Log.w(TAG, "cannot pull down the notification shade", it) }
}

private const val TAG = "gestures"

@Composable
fun GesturesScreen(
    runtime: Runtime,
    onDismiss: () -> Unit,
    onAgent: (title: String, command: (bin: String) -> String) -> Unit,
    onStore: () -> Unit,
    onShare: (WidgetSpec) -> Unit,
) {
    val gestures = runtime.gestures
    val panels = runtime.widgets.panels().map { it.file.name to if (it.program == null) stringResource(R.string.gestures_has_errors, it.name) else it.name }
    val nothing = Gestures.NONE to stringResource(R.string.gestures_nothing)
    OverlayPanel(stringResource(R.string.gestures_title), onDismiss, contentWidth = ReadingWidth) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GestureRow(stringResource(R.string.gestures_swipe_up), gestures.swipeUp, SwipeUpChoices) { gestures.swipeUp = it }
            if (gestures.swipeUp == GestureAction.Panel) {
                PanelRow(stringResource(R.string.phone_gestures_panel), panels, gestures.upPanel) { gestures.upPanel = it }
                EditPanel(runtime, gestures.upPanel, onAgent, onShare)
            }
            if (gestures.swipeUp == GestureAction.Drawer) EditPanel(runtime, WidgetEngine.DRAWER, onAgent, onShare)
            GestureRow(stringResource(R.string.gestures_swipe_down), gestures.swipeDown, SwipeDownChoices) { gestures.swipeDown = it }
            if (gestures.swipeDown == GestureAction.Panel) {
                PanelRow(stringResource(R.string.phone_gestures_panel), listOf(nothing) + panels, gestures.downPanel) { gestures.downPanel = it }
                EditPanel(runtime, gestures.downPanel, onAgent, onShare)
            }
            if (gestures.swipeDown == GestureAction.Drawer) EditPanel(runtime, WidgetEngine.DRAWER, onAgent, onShare)
            val lock = if (gestures.canLock) listOf(Gestures.LOCK to stringResource(R.string.gestures_lock)) else emptyList()
            PanelRow(stringResource(R.string.gestures_double_tap), listOf(nothing) + lock + panels, gestures.doubleTap, sub = false) { gestures.doubleTap = it }
            if (gestures.doubleTap == Gestures.LOCK && gestures.canLock) ScreenLockRow(gestures.context)
            EditPanel(runtime, gestures.doubleTap, onAgent, onShare)
        }
        BracketAction(stringResource(R.string.gestures_store), Palette.accent, Modifier.padding(start = 6.dp, top = 8.dp), onStore)
        BasicText(
            stringResource(R.string.phone_gestures_hint),
            Modifier.padding(top = 12.dp, start = 14.dp, end = 14.dp),
            style = Mono.copy(color = Palette.muted, fontSize = TextSize.Small),
        )
    }
}

@Composable
private fun ScreenLockRow(context: Context) {
    val on = ScreenLock.on
    val restricted = !on && RestrictedSettings.blocksAccessibility(Build.VERSION.SDK_INT, RestrictedSettings.source(context))
    Column(Modifier.padding(start = 6.dp, top = 2.dp).fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { runCatching { context.startActivity(ScreenLock.settings()) } }
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                "[ ${stringResource(if (on) R.string.gestures_lock_settings else R.string.gestures_lock_allow)} ]",
                Modifier.padding(end = 8.dp),
                style = Mono.copy(color = if (on) Palette.muted else Palette.accent),
            )
            BasicText(
                stringResource(if (on) R.string.gestures_lock_on else R.string.gestures_lock_off),
                style = Mono.copy(color = if (on) Palette.green else Palette.muted, fontSize = TextSize.Small),
            )
        }
        if (!on) {
            val notes = listOf(R.string.gestures_lock_why) + if (restricted) listOf(R.string.gestures_lock_restricted) else emptyList()
            for (note in notes) {
                BasicText(
                    stringResource(note),
                    Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = Mono.copy(color = Palette.muted, fontSize = TextSize.Small),
                )
            }
        }
    }
}

@Composable
private fun EditPanel(
    runtime: Runtime,
    choice: String,
    onAgent: (title: String, command: (bin: String) -> String) -> Unit,
    onShare: (WidgetSpec) -> Unit,
) {
    val spec = runtime.widgets.panels().firstOrNull { it.file.name == choice } ?: return
    Row(
        Modifier.padding(start = 6.dp, top = 2.dp).fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PanelAction(stringResource(R.string.gestures_edit)) { onAgent("Edit ${spec.name}") { editWidgetCommand(it, spec) } }
        PanelAction(stringResource(R.string.gestures_share)) { onShare(spec) }
        BasicText(spec.file.name, Modifier.padding(start = 8.dp), style = Mono.copy(color = Palette.muted, fontSize = TextSize.Small))
    }
}

@Composable
private fun PanelAction(
    label: String,
    onClick: () -> Unit,
) {
    BasicText(
        "[ $label ]",
        Modifier.clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
        style = Mono.copy(color = Palette.accent),
    )
}

@Composable
private fun PanelRow(
    label: String,
    choices: List<Pair<String, String>>,
    current: String,
    sub: Boolean = true,
    onPick: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val picked = choices.firstOrNull { it.first == current } ?: (current to stringResource(R.string.gestures_missing, current))
    Row(
        Modifier.card(onClick = { open = !open }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (sub) {
            BasicText(label, Modifier.weight(1f).padding(start = 12.dp), style = Mono.copy(color = Palette.muted, fontSize = TextSize.Item))
        } else {
            BasicText(label, Modifier.weight(1f), style = Mono.copy(fontSize = TextSize.Item))
        }
        Box {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(picked.second, style = Mono.copy(color = Palette.accent, fontSize = TextSize.Item))
                Symbol(if (open) Glyph.ChevronUp else Glyph.ChevronDown, Palette.muted, Modifier.padding(start = 4.dp))
            }
            if (open) {
                ChoicePopup(choices, picked, BelowAnchorEnd, onDismiss = { open = false }, onPick = { onPick(it.first) }, label = { it.second })
            }
        }
    }
}

@Composable
private fun GestureRow(
    label: String,
    action: GestureAction,
    choices: List<GestureAction>,
    onPick: (GestureAction) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    // The choice popup's labels aren't composable: looked up here.
    val labels = choices.associateWith { stringResource(it.label) }
    Row(
        Modifier.card(onClick = { open = !open }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(label, Modifier.weight(1f), style = Mono.copy(fontSize = TextSize.Item))
        Box {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(stringResource(action.label), style = Mono.copy(color = Palette.accent, fontSize = TextSize.Item))
                Symbol(if (open) Glyph.ChevronUp else Glyph.ChevronDown, Palette.muted, Modifier.padding(start = 4.dp))
            }
            if (open) {
                ChoicePopup(choices, action, BelowAnchorEnd, onDismiss = { open = false }, onPick = onPick, label = { labels.getValue(it) })
            }
        }
    }
}
