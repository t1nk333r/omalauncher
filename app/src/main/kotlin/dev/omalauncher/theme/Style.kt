package dev.omalauncher.theme

import androidx.compose.runtime.Immutable
import dev.omalauncher.SmartCategories
import dev.omalauncher.system.isWebSearch
import dev.omalauncher.ui.ExtraKeysLayout

/**
 * One setting in style.toml. [key] is its place in the file ("widgets.gaps-in");
 * it's what agents and users write, so renaming one takes a migration (see
 * [StyleFile.MIGRATIONS]). Adding one takes nothing: a file without it gets [default].
 */
@Immutable
sealed class Setting<T>(
    val key: String,
    val default: T,
    /** What defaults.toml says about it. */
    val doc: String,
) {
    /** The file's value as this setting's, or [IllegalArgumentException] saying what it takes. */
    abstract fun decode(value: Any): T

    class Flag(
        key: String,
        default: Boolean,
        doc: String,
    ) : Setting<Boolean>(key, default, doc) {
        override fun decode(value: Any) = value as? Boolean ?: throw IllegalArgumentException("takes true or false")
    }

    class Number(
        key: String,
        default: Double,
        val range: ClosedFloatingPointRange<Double>,
        doc: String,
    ) : Setting<Double>(key, default, doc) {
        override fun decode(value: Any): Double {
            val v = value as? Double
            require(v != null && v in range) { "takes a number from ${Toml.format(range.start)} to ${Toml.format(range.endInclusive)}" }
            return v
        }
    }

    /** Free text, unset by default: which theme, which background. */
    class Name(
        key: String,
        doc: String,
    ) : Setting<String?>(key, null, doc) {
        override fun decode(value: Any): String? = nonBlank(value, "takes a name in quotes")
    }

    class Count(
        key: String,
        default: Int,
        val range: IntRange,
        doc: String,
    ) : Setting<Int>(key, default, doc) {
        override fun decode(value: Any): Int {
            val v = value as? Double
            require(v != null && v == Math.rint(v) && v.toInt() in range) { "takes a whole number from ${range.first} to ${range.last}" }
            return v.toInt()
        }
    }

    class Text(
        key: String,
        default: String,
        doc: String,
    ) : Setting<String>(key, default, doc) {
        override fun decode(value: Any): String = nonBlank(value, "takes text in quotes")
    }

    /** One of a few words, [options], the first the default. */
    class Choice(
        key: String,
        val options: List<String>,
        doc: String,
    ) : Setting<String>(key, options.first(), doc) {
        override fun decode(value: Any): String {
            val v = (value as? String)?.trim()?.lowercase()
            require(v != null && v in options) { "takes ${options.joinToString(", ") { "\"$it\"" }}" }
            return v
        }
    }

    /**
     * Text in a format of its own, unset by default: [check] reads it, and throws
     * [IllegalArgumentException] saying what's wrong, so a bad value keeps the last good one.
     */
    class Spec(
        key: String,
        doc: String,
        private val check: (String) -> Unit,
    ) : Setting<String?>(key, null, doc) {
        override fun decode(value: Any): String? = nonBlank(value, "takes text in quotes").also(check)
    }

    protected fun nonBlank(
        value: Any,
        takes: String,
    ): String = (value as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: throw IllegalArgumentException(takes)

    /** A color: [ColorSpec.THEME], a theme color's name or #rrggbb, and with [noneAllowed] [ColorSpec.NONE]. */
    class Color(
        key: String,
        doc: String,
        val noneAllowed: Boolean = false,
    ) : Setting<String>(key, ColorSpec.THEME, doc) {
        override fun decode(value: Any): String {
            val v = (value as? String)?.trim()?.lowercase()
            require(v != null && ColorSpec.isValid(v, noneAllowed)) {
                "takes \"theme\"${if (noneAllowed) ", \"none\"" else ""}, a theme color (accent, red, color4, …) or \"#rrggbb\""
            }
            return v
        }
    }
}

/** How a color setting's value reads; resolved against the theme when drawing. */
object ColorSpec {
    /** What the launcher draws without the setting. */
    const val THEME = "theme"
    const val NONE = "none"

    private val HEX = Regex("#[0-9a-f]{6}")

    /** The names every theme has once [ThemeColors.resolve] ran, plus the optional ones Omarchy's themes use. */
    val NAMES: Set<String> =
        buildSet {
            addAll(listOf("background", "foreground", "accent", "cursor", "muted", "selection", "selection_background", "selection_foreground"))
            addAll(listOf("light_foreground", "bright_foreground", "dark_foreground", "lighter_background", "dark_background", "darker_background"))
            for (c in listOf("red", "green", "yellow", "blue", "magenta", "purple", "cyan")) {
                add(c)
                add("bright_$c")
            }
            addAll(listOf("orange", "brown"))
            for (i in 0..15) add("color$i")
        }

    fun isValid(
        v: String,
        noneAllowed: Boolean,
    ) = v == THEME || (noneAllowed && v == NONE) || v in NAMES || HEX.matches(v)
}

/** The launcher's style: every [Setting]'s value, read from style.toml. [with] copies, so nothing changes one once made. */
@Immutable
class Style(
    private val values: Map<String, Any?> = emptyMap(),
) {
    @Suppress("UNCHECKED_CAST")
    operator fun <T> get(setting: Setting<T>): T = if (setting.key in values) values[setting.key] as T else setting.default

    fun <T> with(
        setting: Setting<T>,
        value: T,
    ) = Style(values + (setting.key to value))

    /** Each of [settings] set to its [value]: settings the Style menu changes together, like both bars'. */
    fun <T, S : Setting<T>> with(
        settings: List<S>,
        value: (S) -> T,
    ) = settings.fold(this) { acc, s -> acc.with(s, value(s)) }

    /** The value [settings] share, or null where style.toml sets them apart. */
    fun <T : Any> common(settings: List<Setting<T>>): T? = settings.map { this[it] }.distinct().singleOrNull()

    override fun equals(other: Any?) = other is Style && StyleFile.ALL.all { this[it] == other[it] }

    override fun hashCode() = StyleFile.ALL.map { this[it] }.hashCode()

    /** The settings that differ between this and [other]. */
    fun changed(other: Style) = StyleFile.ALL.filter { this[it] != other[it] }.map { it.key }.toSet()

    companion object {
        /** How much tiles and the system bars' bands cover the wallpaper, by default. */
        const val GLASS = 0.88

        val THEME = Setting.Name("theme", "The Omarchy theme, by its directory name in ~/.local/share/omarchy/themes or ~/.config/omarchy/themes (yours win).")
        val BACKGROUND = Setting.Name("background", "A file name from the theme's backgrounds/ or ~/.config/omarchy/backgrounds/<theme>/. Unset: the theme's first.")
        val ANDROID_WALLPAPER = Setting.Flag("background.android", false, "true: home shows Android's own wallpaper instead of the theme's picture, live ones included; the theme's colors stay, and Linux apps keep the theme's background.")

        val APP_TILES = Setting.Flag("home.app-tiles", true, "Apps on home in a tile like a widget; false draws bare icons on the wallpaper.")
        val APP_LABELS = Setting.Flag("home.app-labels", true, "Apps' names under their icons on home; false shows the icons alone, a little bigger.")
        val RECENT_APPS = Setting.Flag("home.recent-apps", true, "The strip above the prompt bar: the dock (home.dock) or the apps used lately, which strip.owl in the widgets folder draws; false hides it.")
        val DOCK = Setting.Flag("home.dock", true, "true: the strip holds a dock of up to 5 apps you pick (long-press an app, add to dock); false: the apps used lately.")
        val DOCK_BOX = Setting.Flag("home.dock-box", true, "The dock on a box of the tiles' glass; false leaves its icons bare on the wallpaper.")
        val DOCK_HEIGHT = Setting.Number("home.dock-height", 100.0, 48.0..160.0, "The dock's height in dp; its icons grow to fill it, as wide as five fit across. 56 is the strip's own height, 100 takes the pill's row too.")
        val SETTINGS_STRIP = Setting.Number("home.settings-strip", 24.0, 0.0..64.0, "An unseen strip in dp under home's grid, above the pill and the dock (or recent apps): long-press it for settings, however full the grid is. 0: none, the grid reaches down to them.")
        val HOME_PILL = Setting.Flag("home.pill", false, "A pill above the strip that does what swiping down on home does, named after it: search, notifications or apps. None while swiping down does nothing.")
        val PROMPT_BAR = Setting.Flag("home.prompt-bar", false, "The prompt bar on home; false shows it only with the app panel open (a swipe or the pill), and home reaches further down.")
        val WEB_SEARCH =
            Setting.Spec(
                "home.web-search",
                "The web search the prompt bar's row above the agent's opens in the default browser: an address with %s where the words go, " +
                    "\"https://duckduckgo.com/?q=%s\". Unset: Google.",
            ) { require(isWebSearch(it)) { "takes a web address with %s where the words go" } }
        val HOME_ROWS = Setting.Number("home.rows", 9.0, 0.0..14.0, "Rows of the home grid in portrait: 0 as many square cells as fit, or a number to stretch or squeeze the cells to. Tiles below the last row move up, or to the next page with room.")
        val EMPTY_PAGE_LEFT = Setting.Flag("home.empty-page-left", true, "The empty page left of home's leftmost, inviting a new face; false ends home at its own first page.")
        val EMPTY_PAGE_RIGHT =
            Setting.Flag(
                "home.empty-page-right",
                false,
                "The empty page after home's last, for new tiles; false shows it only while a tile is selected or carried, to drop it on.",
            )
        val HOME_PAGE = Setting.Count("home.home-page", 1, -99..99, "The page home opens on and Home returns to: 1 is the first page of tiles, 0 the face left of it, -1 the one left of that. A number with no page of its own takes the first page after it, or the last page when it is past them all.")
        val COLUMNS = Setting.Count("home.columns", 6, 4..9, "Columns of home's grid. Fewer make bigger cells, and apps show their names under their icons once a cell is tall enough.")
        val FORCE_SINGLE_PAGE =
            Setting.Flag(
                "home.single-page",
                false,
                "One page even on a screen shaped like an unfolded foldable's; false shows two there, auto-detected from the screen's shape and width.",
            )
        val COVER_SCREEN =
            Setting.Flag(
                "home.cover-screen",
                true,
                "An upright grid and the bar below it on a foldable's cover screen, whose window is wider than tall while the phone stands upright; false turns the grid on its side there as in a phone's landscape.",
            )
        val UNFOLDED_LAYOUT =
            Setting.Flag(
                "home.unfolded-layout",
                false,
                "A home of its own on a foldable's unfolded inner screen, one wide page whose tiles can span the hinge, kept under [unfolded] in home/layout.toml; it starts from home's pages side by side. False shows home's pages there as home.single-page says.",
            )
        val UNFOLDED_COLUMNS = Setting.Count("home.unfolded-columns", 12, 6..12, "Columns of the unfolded inner screen's grid, with home.unfolded-layout.")

        val GAPS_IN = Setting.Number("widgets.gaps-in", 6.0, 0.0..24.0, "Space in dp between two of home's widgets (all of it, unlike Hyprland's gaps_in, which each window has on its side).")
        val GAPS_OUT = Setting.Number("widgets.gaps-out", 6.0, 0.0..48.0, "Space in dp from home's widgets, the strip and the prompt bar to the screen's edges.")
        val TILE_OPACITY =
            Setting.Number(
                "widgets.opacity",
                GLASS,
                0.0..1.0,
                "How much widgets, the prompt bar and the rails cover the wallpaper (terminal widgets too, as far as terminal.opacity leaves foot's background clear): 0 clear, 1 solid. The system bars' bands have their own.",
            )
        val WIDGET_BLUR = Setting.Number("widgets.blur", 0.0, 0.0..64.0, "Blurs the wallpaper behind widgets, the prompt bar and the rails, in dp, like Hyprland's blur behind Omarchy's windows: 0 none, 20 frosted.")
        val TILE_FROST = Setting.Flag("widgets.frost", false, "Upstream's frosted-glass switch: while widgets.blur is 0, blurs the wallpaper behind widgets by ${TILE_FROST_DP.toInt()} dp.")

        /** How much widgets.frost blurs, in dp: owl's frost: 24, as its examples use. */
        const val TILE_FROST_DP = 24.0
        val TILE_BORDER_WIDTH = Setting.Number("widgets.border-width", 2.0, 0.0..8.0, "How thick widgets' outlines are, in dp. 0 draws none, but the focused one's.")
        val TILE_BORDER = Setting.Color("widgets.border", "The outline of widgets, the prompt bar and the rails: \"theme\" is the theme's border color.")
        val TILE_BORDER_FOCUSED = Setting.Color("widgets.border-focused", "The outline of the widget in use or being arranged: \"theme\" is the theme's accent.")

        val SCREEN_GAPS_OUT = Setting.Number("screens.gaps-out", 6.0, 0.0..48.0, "Space in dp from full-screen panels (settings, style, the stores) to the screen's edges.")
        val SCREEN_BORDER_WIDTH = Setting.Number("screens.border-width", 2.0, 0.0..8.0, "How thick full-screen panels' outlines are, in dp.")

        val KEYBAR_GAPS_OUT = Setting.Number("keybar.gaps-out", 6.0, 0.0..48.0, "Space in dp from the terminal key bar's frame to the screen's sides and the keyboard.")
        val KEYBAR_BORDER_WIDTH = Setting.Number("keybar.border-width", 2.0, 0.0..8.0, "How thick the terminal key bar's frame is, in dp. 0 draws none.")

        val MONOCHROME_ICONS = Setting.Flag("icons.monochrome", false, "App icons as silhouettes in the accent color, as on Omarchy, rather than in their own colors.")
        val ICON_PACK = Setting.Name("icons.pack", "An icon pack for Nova, ADW or Lawnchair, by its app's package name: Android apps it has an icon for draw with that one. Unset: each app's own icon. An icon set in an app's customize wins either way.")

        val CORNER_SCALE = Setting.Number("corners.scale", 0.0, 0.0..2.0, "Multiplies every frame's corner radius: 0 square (Omarchy), 0.5 soft, 1 round like stock Android.")

        val STATUS_BAR = Bar("status-bar", "Android's status bar at the top of home")
        val STATUS_BAR_SHOWN = Setting.Flag("status-bar.shown", true, "Android's status bar on home; false hides it until a swipe down from the top edge.")
        val NAVIGATION_BAR = Bar("navigation-bar", "Android's gesture or button bar on home")

        // The app drawer: what it lists in what order, and how it looks.
        val DRAWER_SORT = Setting.Choice("drawer.sort", listOf("name", "used", "new"), "The order of the drawer's apps: \"name\" A to Z, \"used\" most used first, \"new\" newest installed first.")
        val DRAWER_LETTERS = Setting.Flag("drawer.letters", true, "A rail of letters along the drawer's edge to jump to the apps they start; only while it's sorted by name.")
        val DRAWER_SUGGESTIONS = Setting.Flag("drawer.suggestions", true, "A row of the apps used most at the top of the drawer.")
        val DRAWER_NEW = Setting.Flag("drawer.new-badge", true, "A dot on apps installed in the last three days and not opened since.")
        val DRAWER_COLUMNS = Setting.Number("drawer.columns", 0.0, 0.0..8.0, "Apps in a row of the drawer: 0 as many as fit, or a number.")
        val DRAWER_ICON = Setting.Number("drawer.icon-size", 52.0, 36.0..80.0, "The drawer's icons, in dp.")
        val DRAWER_LABELS = Setting.Flag("drawer.labels", true, "Apps' names under their icons in the drawer; search results always show them.")
        val DRAWER_SECTIONS = Setting.Flag("drawer.sections", true, "The drawer's apps under headings (linux, shortcuts, android); false lists them all in one list.")
        // Phone build: these three, the drawer in pages by Smart Launcher's categories.
        val DRAWER_LAYOUT =
            Setting.Choice(
                "drawer.layout",
                listOf("list", "pages"),
                "\"list\": the drawer's apps in one list, under headings; \"pages\": a page for each category (drawer.categories) and each of your groups, " +
                    "swiped sideways or picked in a bar of their icons under them, as Smart Launcher's app page.",
            )
        val DRAWER_CATEGORIES =
            Setting.Choice(
                "drawer.categories",
                listOf("smart", "android"),
                "What the drawer's pages sort Android apps into: \"smart\" Smart Launcher's (contacts, internet, games, media, utilities, settings, and those " +
                    "drawer.extra-categories adds), guessed from what each app handles, its declared kind and its name; \"android\" the kinds apps declare " +
                    "(games, audio, video, photos, social, news, maps, productivity, accessibility), \"other\" for the many that declare none. " +
                    "A group of the same name adds its apps to the page.",
            )
        val DRAWER_EXTRAS =
            Setting.Spec(
                "drawer.extra-categories",
                "Smart Launcher's further categories the drawer's pages add, as it does on request, comma-separated: social, photography, navigation, reading, " +
                    "music, entertainment, productivity, shopping, personalization, finance, business, education, travel, lifestyle, fitness, sport, weather, " +
                    "smart home, medical, wearable. An app goes to one of these when it's added, else to its first six's. Unset: none.",
            ) { v -> v.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { require(it in SmartCategories.EXTRAS) { "isn't one of Smart Launcher's categories: $it" } } }
        val DRAWER_OPACITY = Setting.Number("drawer.opacity", 0.97, 0.0..1.0, "How much the app drawer covers home: 0 clear, 1 solid. A panel swiping down opens sets its own, with opacity: in its file.")
        val DRAWER_BLUR = Setting.Number("drawer.blur", 0.0, 0.0..48.0, "Blurs home behind the drawer, in dp (Android 12 and later).")
        val DRAWER_LOCK = Setting.Flag("drawer.lock-hidden", false, "Showing hidden apps asks for the fingerprint, face or screen lock first.")

        /** [FONT]'s value for Android's own monospace font. */
        const val SYSTEM_FONT = "system"

        val FONT = Setting.Text("font", SYSTEM_FONT, "The font family of the launcher's text and widgets: \"system\" is Android's monospace; fc-list :spacing=100 lists those Linux has.")
        val TERMINAL_FONT = Setting.Text("terminal.font", "JetBrains Mono", "The terminals' font family; fc-list :spacing=100 lists those installed.")
        val TERMINAL_TEXT = Setting.Number("terminal.text", 12.0, 6.0..32.0, "The terminals' em size in dp, before Android's font size: 10 smaller, 12 default, 14 larger.")
        val TERMINAL_OPACITY = Setting.Number("terminal.opacity", 1.0, 0.0..1.0, "How much the terminals' background covers the wallpaper: foot's alpha, for new terminals and open ones alike.")
        val EXTRA_KEYS =
            Setting.Spec(
                "terminal.extra-keys",
                "The keys above the soft keyboard, in Termux's extra-keys format, best in single quotes: " +
                    "'[[ESC, TAB, CTRL, ALT, {key: LEFT, popup: {macro: \"ALT b\", display: \"word\"}}, DOWN, UP, RIGHT]]'. " +
                    "Swipe a key up to send its popup. Up to ${ExtraKeysLayout.MAX_ROWS} rows of ${ExtraKeysLayout.MAX_KEYS}; '[]' hides the bar. " +
                    "Phone build: while it's set, these stand in for keybar.owl's keys; unset, keybar.owl has the bar.",
            ) { ExtraKeysLayout.parse(it) }
        val TERMINAL_BUILT_IN =
            Setting.Flag(
                "terminal.built-in",
                false,
                "New terminal windows in the launcher's own terminal rather than foot: the phone's keyboard as in any app, the theme and font set directly. foot stays installed, and terminals already open stay as they are.",
            )
        val TERMINAL_SUGGESTIONS = Setting.Flag("terminal.keyboard-suggestions", true,"The terminals' input as a normal text field, so the keyboard can suggest words and clipboard items, glide-type and dictate; false hides these but passes raw keys. Text reaches the terminal a word at a time. Takes effect when the keyboard next opens.")

        val KEYBOARD_BUTTON =
            Setting.Flag(
                "window.keyboard-button",
                true,
                "The ⌨ button in the corner of terminals and Linux apps, which shows or hides the phone's keyboard. Without it, a tap on the line with the cursor opens the keyboard (anywhere in the launcher's own terminal) and Android's back closes it.",
            )

        val SWIPE_UP =
            Setting.Text(
                "gestures.swipe-up",
                "drawer.owl",
                "The owl panel swiping up shows in the drawer's place while settings › gestures sets swiping up to \"owl panel\" (otherwise the drawer, drawer.owl, opens): a panel's file name in ~/.config/omalauncher/widgets, by default drawer.owl. One that's gone or doesn't compile falls back to drawer.owl, then to .stock-drawer.owl, the drawer as it ships.",
            )
        val SWIPE_DOWN =
            Setting.Text(
                "gestures.swipe-down",
                "none",
                "The owl panel swiping down brings from the top while settings › gestures sets swiping down to \"owl panel\": \"none\" nothing, or a panel's file name in ~/.config/omalauncher/widgets (\"my-panel.owl\"); one that's gone or doesn't compile opens nothing.",
            )
    }

    /** A system bar's band on home; [name] is its section in the file. */
    @Immutable
    class Bar(
        name: String,
        what: String,
    ) {
        val framed = Setting.Flag("$name.framed", false, "$what on a band of the tiles' glass; false leaves the bare wallpaper.")
        val background = Setting.Color("$name.background", "The band's color: \"theme\" is the theme's background, like the tiles.")
        val opacity = Setting.Number("$name.opacity", GLASS, 0.0..1.0, "How much the band covers the wallpaper: ${Toml.format(GLASS)} like the tiles by default (widgets.opacity), 1 solid.")
        val border = Setting.Color("$name.border", "The line on the band's side facing the widgets: \"theme\" follows widgets.border.", noneAllowed = true)
        val borderWidth = Setting.Number("$name.border-width", 2.0, 0.0..8.0, "How thick that line is, in dp; 0 draws none.")
        val all = listOf(framed, background, opacity, border, borderWidth)
    }
}

/**
 * style.toml: the launcher's [Style] as a file, which the Style menu, agents
 * and the user all edit. It holds only what differs from the defaults, so a
 * new setting needs no change to anyone's file; defaults.toml lists them all.
 * Keys it doesn't know are kept, for a newer launcher (after a downgrade) or
 * a typo the user can still see and fix.
 */
object StyleFile {
    /** The file's format. Bump it with a step in [MIGRATIONS] when a key is renamed or a value's meaning changes. */
    const val VERSION = 1
    const val VERSION_KEY = "version"

    /**
     * MIGRATIONS[n] turns a version n + 1 table into version n + 2, in place.
     * Adding a setting doesn't need one; renaming or reshaping one does, for
     * example `{ t -> t.remove("icons")?.let { t["icons.monochrome"] = it == "monochrome" } }`.
     */
    val MIGRATIONS: List<(MutableMap<String, Any>) -> Unit> = emptyList()

    val ALL: List<Setting<*>> =
        with(Style) {
            listOf(THEME, BACKGROUND, FONT, ANDROID_WALLPAPER, APP_TILES, APP_LABELS, RECENT_APPS, DOCK, DOCK_BOX, DOCK_HEIGHT, SETTINGS_STRIP, HOME_PILL, PROMPT_BAR, WEB_SEARCH, HOME_ROWS, EMPTY_PAGE_LEFT, EMPTY_PAGE_RIGHT, HOME_PAGE, COLUMNS, FORCE_SINGLE_PAGE, COVER_SCREEN, UNFOLDED_LAYOUT, UNFOLDED_COLUMNS) +
                listOf(GAPS_IN, GAPS_OUT, TILE_OPACITY, WIDGET_BLUR, TILE_FROST, TILE_BORDER_WIDTH, TILE_BORDER, TILE_BORDER_FOCUSED) +
                listOf(SCREEN_GAPS_OUT, SCREEN_BORDER_WIDTH, KEYBAR_GAPS_OUT, KEYBAR_BORDER_WIDTH, MONOCHROME_ICONS, ICON_PACK, CORNER_SCALE) +
                listOf(DRAWER_SORT, DRAWER_LETTERS, DRAWER_SUGGESTIONS, DRAWER_NEW, DRAWER_COLUMNS, DRAWER_ICON, DRAWER_LABELS, DRAWER_SECTIONS, DRAWER_LAYOUT, DRAWER_CATEGORIES, DRAWER_EXTRAS, DRAWER_OPACITY, DRAWER_BLUR, DRAWER_LOCK) +
                listOf(STATUS_BAR_SHOWN) + STATUS_BAR.all + NAVIGATION_BAR.all + listOf(TERMINAL_BUILT_IN, TERMINAL_FONT, TERMINAL_TEXT, TERMINAL_OPACITY, TERMINAL_SUGGESTIONS, EXTRA_KEYS, KEYBOARD_BUTTON, SWIPE_UP, SWIPE_DOWN)
        }

    private val byKey = ALL.associateBy { it.key }

    /** A file without a version was written by hand against the current defaults.toml; one below 1 reads as the first. */
    fun versionOf(table: Map<String, Any>) = ((table[VERSION_KEY] as? Double)?.toInt() ?: VERSION).coerceAtLeast(1)

    /** Brings [table] up to [VERSION]. A newer one (after a downgrade) is left as it is. */
    fun migrate(table: MutableMap<String, Any>) {
        // Phone build: its terminal.keyboard-text is upstream's terminal.keyboard-suggestions since 1.1.0. Not a numbered
        // step, which would take the version number upstream's own next one needs; saved under the new key with the next save.
        table.remove("terminal.keyboard-text")?.let { table.putIfAbsent(Style.TERMINAL_SUGGESTIONS.key, it) }
        var v = versionOf(table)
        while (v < VERSION) {
            MIGRATIONS[v - 1](table)
            v++
        }
        table[VERSION_KEY] = maxOf(v, VERSION).toDouble()
    }

    class Decoded(
        val style: Style,
        /** One line per key that was ignored, saying why. */
        val problems: List<String>,
    )

    /** [table]'s style; a key that's unknown or has a bad value is reported, and keeps its value from [previous]. */
    fun decode(
        table: Map<String, Any>,
        previous: Style = Style(),
    ): Decoded {
        val values = HashMap<String, Any?>()
        val problems = ArrayList<String>()
        for ((key, value) in table) {
            if (key == VERSION_KEY) continue
            val setting = byKey[key]
            if (setting == null) {
                problems += "$key: not a setting; see defaults.toml"
                continue
            }
            try {
                values[key] = setting.decode(value)
            } catch (e: IllegalArgumentException) {
                values[key] = previous[setting]
                problems += "$key: ${e.message}; keeping ${previous[setting]?.let(Toml::format) ?: "it unset"}"
            }
        }
        return Decoded(Style(values), problems)
    }

    /**
     * [table] with [style]'s values: a setting at its default is taken out,
     * so the file keeps saying only what was changed. Unknown keys stay.
     */
    fun encode(
        table: Map<String, Any>,
        style: Style,
    ): LinkedHashMap<String, Any> {
        val out = LinkedHashMap<String, Any>()
        out[VERSION_KEY] = (table[VERSION_KEY] as? Double) ?: VERSION.toDouble()
        for ((k, v) in table) if (k != VERSION_KEY && k !in byKey) out[k] = v
        // Known keys in the schema's order, so the sections come out the same way every time.
        for (setting in ALL) style[setting]?.takeIf { it != setting.default }?.let { out[setting.key] = it }
        return out
    }

    const val HEADER =
        "# The launcher's style. The Style menu writes it too; settings left out have\n" +
            "# their default, and defaults.toml next to this file lists them all.\n" +
            "# Changes show on the phone within a second; errors.txt says what was ignored.\n\n"

    /** defaults.toml: every setting with its default and what it does, for agents and users to look up. */
    fun defaultsText(): String =
        buildString {
            append("# Every setting style.toml takes, at its default. Copy what you want to change into\n")
            append("# style.toml next to this file. The launcher rewrites this file on updates.\n\n")
            append("$VERSION_KEY = $VERSION\n")
            var section = ""
            for (setting in ALL) {
                val s = setting.key.substringBefore('.', "")
                if (s != section) {
                    section = s
                    append("\n[").append(s).append("]\n")
                } else {
                    append('\n')
                }
                append("# ").append(setting.doc).append('\n')
                val name = setting.key.substringAfter('.')
                val default = setting.default
                if (default == null) append("# ").append(name).append(" = \"…\"\n") else append(name).append(" = ").append(Toml.format(default)).append('\n')
            }
        }
}
