package dev.omalauncher.widgets

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import dev.omalauncher.upgrade.Versioned
import dev.omalauncher.upgrade.mapEntries
import org.json.JSONObject

data class Cell(
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
) {
    val right get() = x + w
    val bottom get() = y + h

    fun overlaps(o: Cell) = x < o.right && o.x < right && y < o.bottom && o.y < bottom

    fun rescaled(
        from: Int,
        to: Int,
        minWidth: Int = 1,
    ): Cell {
        if (from == to) return this
        val x = x * to / from
        // A tile in layout.toml can start past its own columns, so x can be at or past the new edge.
        val w = maxOf((w * to / from).coerceIn(1, (to - x).coerceAtLeast(1)), minWidth.coerceAtMost(to))
        return copy(x = x.coerceAtMost(to - w), w = w)
    }
}

const val FACE_PAGE = 0

fun isFacePage(page: Int) = page <= FACE_PAGE

/** A saved layout that doesn't say its columns has this many. */
const val CLASSIC_COLUMNS = 6

/** [key] names it in saved data and in layout.toml's `[cover]` and `[unfolded]` sections. */
enum class Screen(
    val key: String,
    val ownColumns: Boolean = false,
) {
    MAIN("main"),
    COVER("cover"),
    UNFOLDED("unfolded", ownColumns = true),
    ;

    fun fromMain(page: Int) = if (this == UNFOLDED && page >= 1) (page + 1) / 2 else page
}

fun seedUnfolded(
    main: List<Triple<String, Int, Cell?>>,
    mainColumns: Int,
    columns: Int,
    minWidth: (String) -> Int,
): Map<String, Pair<Int, Cell?>> {
    val kept = HashMap<Int, MutableList<Cell>>()
    return main.associate { (key, page, cell) ->
        val to = Screen.UNFOLDED.fromMain(page)
        val placed =
            cell
                ?.takeIf { page >= 1 }
                ?.let { if (page % 2 == 0) it.copy(x = it.x + mainColumns) else it }
                ?.rescaled(2 * mainColumns, columns, minWidth(key))
                ?.takeIf { c -> kept[to].orEmpty().none { it.overlaps(c) } }
                ?.also { kept.getOrPut(to) { ArrayList() } += it }
        key to (to to placed)
    }
}

class WidgetLayout(
    context: Context,
) {
    private val prefs = context.getSharedPreferences("widget_grid", Context.MODE_PRIVATE)
    private val cellsOf = Screen.entries.associateWith { mutableStateMapOf<String, Cell>() }
    private val pagesOf = Screen.entries.associateWith { java.util.concurrent.ConcurrentHashMap<String, Int>() }

    /** A widget's own glass opacity, set from its long-press bar; without one it has widgets.opacity. Phone build: on every screen. */
    private val glass = mutableStateMapOf<String, Double>()

    var screen: Screen by mutableStateOf(Screen.MAIN)
        private set

    var pageStamp by mutableIntStateOf(0)
        private set

    private val cells get() = cellsOf.getValue(screen)
    private val pages get() = pagesOf.getValue(screen)

    fun has(screen: Screen) = cellsOf.getValue(screen).isNotEmpty() || pagesOf.getValue(screen).isNotEmpty()

    fun show(screen: Screen) {
        if (screen == this.screen) return
        this.screen = screen
        pageStamp++
    }

    fun reset(screen: Screen) {
        cellsOf.getValue(screen).clear()
        pagesOf.getValue(screen).clear()
        pageStamp++
        save()
    }

    private val columnsBy = Screen.entries.filter { it.ownColumns }.associateWith { mutableIntStateOf(CLASSIC_COLUMNS) }
    private var mainColumns by mutableIntStateOf(CLASSIC_COLUMNS)

    fun columnsOf(screen: Screen) = columnsBy[screen]?.intValue ?: mainColumns

    val columns get() = columnsOf(screen)

    init {
        (Versioned.read(prefs.getString(LAYOUT, null), VERSION) as? JSONObject)?.let { data ->
            mainColumns = savedColumns(data, Screen.MAIN)
            for ((screen, c) in columnsBy) c.intValue = savedColumns(data, screen)
            load(data)
        }
    }

    private fun suffix(screen: Screen) = if (screen == Screen.MAIN) "" else "_${screen.key}"

    /** One saved before [screen] had its own columns has the main grid's. */
    private fun savedColumns(
        data: JSONObject,
        screen: Screen,
    ): Int {
        val main = data.optInt("columns", CLASSIC_COLUMNS).takeIf { it > 0 } ?: CLASSIC_COLUMNS
        return if (screen.ownColumns) data.optInt("columns${suffix(screen)}", main).takeIf { it > 0 } ?: main else main
    }

    private fun load(data: JSONObject) {
        // The main screen's keys are "cells" and "pages", as saved before there were two screens.
        for (screen in Screen.entries) {
            val suffix = suffix(screen)
            data.optJSONObject("cells$suffix")?.mapEntries { _, c -> Cell(c.getInt("x"), c.getInt("y"), c.getInt("w"), c.getInt("h")) }?.let(cellsOf.getValue(screen)::putAll)
            data.optJSONObject("pages$suffix")?.let { p -> for (k in p.keys()) pagesOf.getValue(screen)[k] = p.optInt(k, 1) }
        }
        data.optJSONObject("glass")?.let { g -> for (k in g.keys()) glass[k] = g.optDouble(k).coerceIn(0.0, 1.0) }
    }

    /** [name]'s own glass opacity (0 clear, 1 solid), or null for widgets.opacity. */
    fun glass(name: String) = glass[name]

    /** Sets [name]'s own glass opacity; null goes back to widgets.opacity. */
    fun setGlass(
        name: String,
        opacity: Double?,
    ) {
        if (opacity == null) glass.remove(name) else glass[name] = opacity.coerceIn(0.0, 1.0)
        save()
    }

    fun seed(
        screen: Screen,
        seed: Map<String, Pair<Int, Cell?>>,
    ) {
        val cells = cellsOf.getValue(screen)
        val pages = pagesOf.getValue(screen)
        for ((key, at) in seed) {
            pages[key] = at.first
            at.second?.let { cells[key] = it }
        }
        pageStamp++
        save()
    }

    fun regrid(
        to: Int,
        tiles: List<List<HomeItem>>,
        screen: Screen = Screen.MAIN,
    ) {
        val from = columnsOf(screen)
        if (to == from) return
        val minWidth = tiles.flatten().associate { it.key to it.minSize.first }
        val on = Screen.entries.filter { if (screen.ownColumns) it == screen else !it.ownColumns }
        for (s in on) {
            val screenCells = cellsOf.getValue(s)
            for ((key, c) in screenCells.toMap()) screenCells[key] = c.rescaled(from, to, minWidth[key] ?: 1)
        }
        columnsBy[screen]?.let { it.intValue = to } ?: run { mainColumns = to }
        val cells = cellsOf.getValue(screen)
        for (items in tiles) {
            val kept = ArrayList<Cell>()
            for (item in items) {
                val c = cells[item.key]?.let { if (item.resizable) it else it.copy(w = 1, h = 1) } ?: continue
                if (kept.any { it.overlaps(c) }) cells.remove(item.key) else kept += c
            }
        }
        save()
    }

    fun page(
        name: String,
        screen: Screen = this.screen,
    ): Int? = pagesOf.getValue(screen)[name]

    fun chosenPage(
        name: String,
        screen: Screen = this.screen,
    ): Int? = pagesOf.getValue(screen)[name] ?: if (screen == Screen.MAIN) null else pagesOf.getValue(Screen.MAIN)[name]?.let(screen::fromMain)

    fun pageOn(
        name: String,
        filePage: Int,
        screen: Screen = this.screen,
    ): Int = chosenPage(name, screen) ?: screen.fromMain(filePage)

    fun setPage(
        name: String,
        page: Int,
        screen: Screen = this.screen,
    ) {
        pagesOf.getValue(screen)[name] = page
        pageStamp++
        save()
    }

    fun cell(
        name: String,
        screen: Screen = this.screen,
    ) = cellsOf.getValue(screen)[name]

    fun set(
        name: String,
        cell: Cell,
        screen: Screen = this.screen,
    ) {
        val cells = cellsOf.getValue(screen)
        if (cells[name] != cell) cells[name] = cell
    }

    fun portraitRows(size: String) = prefs.getInt(PORTRAIT_ROWS + size, 0).takeIf { it > 0 }

    fun setPortraitRows(
        size: String,
        rows: Int,
    ) {
        if (portraitRows(size) != rows) prefs.edit { putInt(PORTRAIT_ROWS + size, rows) }
    }

    var grid: Pair<Int, Int>? = null
        private set

    fun owner(items: List<HomeItem>): HomeItem? {
        val face = items.filter { it.isFace }.sortedBy { !pages.containsKey(it.key) }.firstOrNull() ?: return null
        return face.takeIf { items.none { !it.isFace && cells[it.key] != null } }
    }

    /** Never rewrites saved cells: a page made small for a while (keyboard, rotation) must not destroy the user's layout. */
    fun place(
        items: List<HomeItem>,
        cols: Int,
        rows: Int,
    ): List<HomeItem> {
        grid = cols to rows
        val owner = owner(items)
        if (owner != null) return items.filter { it.key != owner.key }
        var changed = false
        val homeless = ArrayList<HomeItem>()
        for (item in items) {
            if (item.isFace) {
                homeless += item
                continue
            }
            if (cells[item.key] != null) continue
            val spot = freeSpot(item, items, cols, rows)
            if (spot == null) {
                homeless += item
                continue
            }
            cells[item.key] = spot
            changed = true
        }
        if (changed) save()
        return homeless
    }

    fun claim(
        item: HomeItem,
        others: List<HomeItem>,
    ): Boolean {
        val (cols, rows) = grid ?: return false
        val rest = others.filter { it.key != item.key }
        if (item.isFace) return rest.isEmpty()
        if (rest.any { it.isFace }) return false
        place(rest, cols, rows)
        cells[item.key] = freeSpot(item, others, cols, rows) ?: return false
        save()
        return true
    }

    private fun freeSpot(
        item: HomeItem,
        items: List<HomeItem>,
        cols: Int,
        rows: Int,
    ): Cell? {
        // Shortcuts always show as 1x1, whatever an old saved cell says.
        val others = items.mapNotNull { other -> if (other.key == item.key) null else cells[other.key]?.let { if (other.resizable) it else it.copy(w = 1, h = 1) } }
        val (pw, ph) = item.size ?: (cols / 2 to 3)
        val w = pw.coerceIn(1, cols)
        val h = ph.coerceIn(1, rows)
        for (y in 0..rows - h) for (x in 0..cols - w) {
            val c = Cell(x, y, w, h)
            if (others.none { it.overlaps(c) }) return c
        }
        return null
    }

    fun setAll(moved: Map<String, Cell>) {
        if (moved.isEmpty()) return
        cells.putAll(moved)
        save()
    }

    fun clearCell(
        name: String,
        screen: Screen = this.screen,
    ) {
        cellsOf.getValue(screen).remove(name)
    }

    fun remove(name: String) {
        for (c in cellsOf.values) c.remove(name)
        for (p in pagesOf.values) p.remove(name)
        glass.remove(name)
        pageStamp++
        save()
    }

    @Volatile var geometry: Triple<Float, Float, Int>? = null

    @Volatile var pageSize: Pair<Int, Int>? = null

    @Volatile var turned = false

    fun tilePx(
        cells: Pair<Int, Int>,
        metrics: android.util.DisplayMetrics,
    ): Pair<Int, Int> {
        val (cellW, cellH, gap) = cellGeometry(metrics)
        val (across, down) = if (turned) cells.second to cells.first else cells
        return (across * cellW).toInt() - gap to (down * cellH).toInt() - gap
    }

    /** The fewest cells, at most [columns] across, whose tile is at least [px] (width, height) big; [tilePx] the other way round. */
    fun cellsFor(
        px: Pair<Int, Int>,
        metrics: android.util.DisplayMetrics,
    ): Pair<Int, Int> {
        val (cellW, cellH, gap) = cellGeometry(metrics)
        val across = kotlin.math.ceil((px.first + gap) / cellW).toInt().coerceAtLeast(1)
        val down = kotlin.math.ceil((px.second + gap) / cellH).toInt().coerceAtLeast(1)
        val (w, h) = if (turned) down to across else across to down
        return w.coerceAtMost(columns) to h
    }

    /** [geometry]; before the home grid was laid out, an estimate from the screen width. */
    private fun cellGeometry(metrics: android.util.DisplayMetrics) =
        geometry ?: run {
            val gap = Math.round(6 * metrics.density)
            val cell = (metrics.widthPixels - gap) / columns.toFloat()
            Triple(cell, cell, gap)
        }

    fun pagePx(metrics: android.util.DisplayMetrics) = pageSize ?: (metrics.widthPixels to (metrics.heightPixels * 0.8f).toInt())

    fun save() {
        val data = JSONObject().put("columns", mainColumns)
        for ((screen, c) in columnsBy) data.put("columns${suffix(screen)}", c.intValue)
        for (screen in Screen.entries) {
            val suffix = suffix(screen)
            val json = JSONObject()
            for ((name, c) in cellsOf.getValue(screen)) json.put(name, JSONObject().put("x", c.x).put("y", c.y).put("w", c.w).put("h", c.h))
            data.put("cells$suffix", json).put("pages$suffix", JSONObject(pagesOf.getValue(screen) as Map<*, *>))
        }
        data.put("glass", JSONObject(glass.toMap() as Map<*, *>))
        prefs.edit { putString(LAYOUT, Versioned.write(VERSION, data)) }
        onSave()
    }

    var onSave: () -> Unit = {}

    private companion object {
        const val LAYOUT = "layout"
        const val VERSION = 1
        const val PORTRAIT_ROWS = "portrait_rows_"
    }
}

/** A tile on home as [fitIntoRows] sees it: its key, page and saved cell; an app ([resizable] false) shows 1x1. */
internal data class FitTile(
    val key: String,
    val page: Int,
    val cell: Cell,
    val resizable: Boolean,
) {
    /** The cell it takes on the grid. */
    val shown get() = if (resizable) cell else cell.copy(w = 1, h = 1)
}

/**
 * Fits [tiles] on [pages] into [rows] of [cols]: a tile reaching below keeps its width and its height (cut to
 * [rows]), moving up its own column as far as it can stay low, else to the first free spot of its size on its
 * page, else to the first later page with room, or a new one after the last. Tiles that fit stay put. Returns the
 * page and cell of each tile that moved; the rest of the layout is untouched.
 */
internal fun fitIntoRows(
    tiles: List<FitTile>,
    pages: List<Int>,
    cols: Int,
    rows: Int,
): Map<String, Pair<Int, Cell>> {
    val taken = HashMap<Int, MutableList<Cell>>()
    val (fit, over) = tiles.partition { it.shown.bottom <= rows }
    for (t in fit) taken.getOrPut(t.page) { mutableListOf() } += t.shown
    val moved = LinkedHashMap<String, Pair<Int, Cell>>()

    fun free(
        page: Int,
        c: Cell,
    ) = taken[page].orEmpty().none { it.overlaps(c) }

    fun firstFree(
        page: Int,
        w: Int,
        h: Int,
    ): Cell? {
        for (y in 0..rows - h) for (x in 0..cols - w) Cell(x, y, w, h).takeIf { free(page, it) }?.let { return it }
        return null
    }

    val carried = ArrayList<Pair<FitTile, Pair<Int, Int>>>()
    for (t in over.sortedWith(compareBy({ it.page }, { it.shown.y }, { it.shown.x }))) {
        val w = t.shown.w.coerceIn(1, cols)
        val h = t.shown.h.coerceIn(1, rows)
        val x = t.shown.x.coerceIn(0, cols - w)
        // Up its own column, as low as it fits: the nearest spot to where it was.
        val spot = (rows - h downTo 0).map { Cell(x, it, w, h) }.firstOrNull { free(t.page, it) } ?: firstFree(t.page, w, h)
        if (spot != null) {
            taken.getOrPut(t.page) { mutableListOf() } += spot
            moved[t.key] = t.page to spot
        } else {
            carried += t to (w to h)
        }
    }
    // Pages there are, and ones opened for overflow, which later overflow can share.
    val known = (pages + tiles.map { it.page }).toSortedSet()
    for ((t, size) in carried) {
        val (w, h) = size
        val later = known.filter { it > t.page } + ((known.lastOrNull() ?: 1) + 1)
        val (page, spot) = later.firstNotNullOf { p -> firstFree(p, w, h)?.let { p to it } }
        known += page
        taken.getOrPut(page) { mutableListOf() } += spot
        moved[t.key] = page to spot
    }
    return moved
}

/**
 * Closes the gaps between [tiles], one page's, on a grid of [cols] and [rows] (phone build: home menu › auto sort).
 * In reading order (top to bottom, left to right) each tile takes the first free spot of its shown size, so they pack
 * up and to the left and keep their order. Returns the cell of each tile that moved, or null when one wouldn't fit:
 * then nothing moves, rather than a tile falling off the page.
 */
internal fun closeGaps(
    tiles: List<FitTile>,
    cols: Int,
    rows: Int,
): Map<String, Cell>? {
    val taken = ArrayList<Cell>()
    val moved = LinkedHashMap<String, Cell>()
    val down = maxOf(rows, tiles.maxOfOrNull { it.shown.bottom } ?: 0)
    for (t in tiles.sortedWith(compareBy({ it.shown.y }, { it.shown.x }))) {
        val w = t.shown.w.coerceIn(1, cols)
        val h = t.shown.h.coerceIn(1, down)
        val spot =
            (0..down - h).asSequence().flatMap { y -> (0..cols - w).asSequence().map { x -> Cell(x, y, w, h) } }
                .firstOrNull { c -> taken.none { it.overlaps(c) } } ?: return null
        taken += spot
        if (spot != t.shown) moved[t.key] = spot
    }
    return moved
}
