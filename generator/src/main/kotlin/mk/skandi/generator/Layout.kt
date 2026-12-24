package mk.skandi.generator

import java.util.Random
import kotlin.math.ln

/** A place for one answer: a maximal run of 2+ letter cells, across or down. */
data class Slot(val start: Cell, val dir: Dir, val length: Int) {
    fun cell(i: Int) = Cell(start.row + i * dir.dRow, start.col + i * dir.dCol)
    val cells get() = List(length) { cell(it) }
}

/** Where a slot's clue goes: in clue cell [cell], with its answer starting [start] of it. */
data class ClueSpot(val cell: Cell, val start: Start)

/**
 * A grid of clue cells, letter cells and picture cells, with no filler: the shape of a puzzle before the
 * words go in. Picture cells are fixed; the search only flips cells between clue and letter.
 * Immutable; [flip] returns a copy.
 */
class Layout(
    val width: Int,
    val height: Int,
    private val clue: BooleanArray,
    private val picture: BooleanArray = BooleanArray(width * height),
) {
    init {
        require(clue.size == width * height && picture.size == width * height)
        require(clue.indices.none { clue[it] && picture[it] }) { "a cell can't be both clue and picture" }
    }

    fun inside(c: Cell) = c.row in 0 until height && c.col in 0 until width
    fun isClue(c: Cell) = inside(c) && clue[c.row * width + c.col]
    fun isPicture(c: Cell) = inside(c) && picture[c.row * width + c.col]
    fun isLetter(c: Cell) = inside(c) && !clue[c.row * width + c.col] && !picture[c.row * width + c.col]
    val cells: List<Cell> get() = List(width * height) { Cell(it / width, it % width) }
    val clueCells: List<Cell> get() = cells.filter { isClue(it) }
    val letterCells: List<Cell> get() = cells.filter { isLetter(it) }

    /** Turns a clue cell into a letter or back. Picture cells can't be flipped. */
    fun flip(c: Cell): Layout {
        require(!isPicture(c)) { "picture cells are fixed" }
        return Layout(width, height, clue.copyOf().also { it[c.row * width + c.col] = !it[c.row * width + c.col] }, picture)
    }

    /** Every maximal run of 2+ letters, across and down; these are the answers. */
    val slots: List<Slot> by lazy {
        buildList {
            for (dir in Dir.entries) for (c in cells) {
                if (!isLetter(c) || isLetter(c.prev(dir))) continue
                val length = generateSequence(c) { it.next(dir) }.takeWhile { isLetter(it) }.count()
                if (length >= 2) add(Slot(c, dir, length))
            }
        }
    }

    /** Letter cells that are in no slot (alone both across and down). The format forbids them. */
    fun orphans(): Int = cells.count { c -> isLetter(c) && Dir.entries.none { isLetter(c.next(it)) || isLetter(c.prev(it)) } }

    /**
     * The clue spots a slot could use: the clue cell left of its first letter (spot RIGHT) or above it
     * (spot BELOW). Straight or bent arrow, whichever fits; see format/README.md.
     */
    fun spotsFor(s: Slot): List<ClueSpot> = buildList {
        val left = Cell(s.start.row, s.start.col - 1)
        val above = Cell(s.start.row - 1, s.start.col)
        if (isClue(left)) add(ClueSpot(left, Start.RIGHT))
        if (isClue(above)) add(ClueSpot(above, Start.BELOW))
    }

    /** The best clue assignment; see [ClueAssignment]. */
    val assignment: ClueAssignment by lazy { assignClues(this) }

    /** The grid as text: '#' clue, '*' picture, '-' letter (for tests and debugging). */
    override fun toString() = (0 until height).joinToString("\n") { r ->
        (0 until width).joinToString("") { c ->
            when {
                clue[r * width + c] -> "#"
                picture[r * width + c] -> "*"
                else -> "-"
            }
        }
    }

    companion object {
        fun parse(text: String): Layout {
            val rows = text.trim().lines().map { it.trim() }
            val all = rows.joinToString("")
            return Layout(rows[0].length, rows.size, all.map { it == '#' }.toBooleanArray(), all.map { it == '*' }.toBooleanArray())
        }
    }
}

/**
 * Which clue spot each slot uses. Complete when every slot has a spot (one clue per answer) and every clue
 * cell holds at least one clue; [missing] counts how far from that the layout is.
 */
data class ClueAssignment(val spots: Map<Slot, ClueSpot>, val missing: Int) {
    val complete get() = missing == 0
}

/**
 * Assigns clue spots as a flow with lower bounds:
 * source → slot (exactly 1) → spot (at most 1 slot per spot) → clue cell (1 or 2 clues) → sink.
 * A spot is a (cell, start) pair, so a cell never holds two clues starting the same way.
 */
fun assignClues(layout: Layout): ClueAssignment {
    val slots = layout.slots
    val clueCells = layout.clueCells
    val spots = slots.flatMap { layout.spotsFor(it) }.distinct()
    val cellIndex = clueCells.withIndex().associate { it.value to it.index }

    // Nodes: S, T, slots, spots, cells, then S' and T' for the lower bounds.
    val s = 0
    val t = 1
    val slot0 = 2
    val spot0 = slot0 + slots.size
    val cell0 = spot0 + spots.size
    val s2 = cell0 + clueCells.size
    val t2 = s2 + 1
    val flow = Flow(t2 + 1)
    val excess = IntArray(t2 + 1)
    fun edge(u: Int, v: Int, lower: Int, upper: Int): Int {
        excess[v] += lower
        excess[u] -= lower
        return flow.add(u, v, upper - lower)
    }

    slots.indices.forEach { edge(s, slot0 + it, 1, 1) }
    val spotIndex = spots.withIndex().associate { it.value to it.index }
    val slotEdges = slots.mapIndexed { i, slot ->
        layout.spotsFor(slot).map { spot -> spot to edge(slot0 + i, spot0 + spotIndex.getValue(spot), 0, 1) }
    }
    spots.forEachIndexed { i, spot -> edge(spot0 + i, cell0 + cellIndex.getValue(spot.cell), 0, 1) }
    clueCells.indices.forEach { edge(cell0 + it, t, 1, 2) }
    edge(t, s, 0, Int.MAX_VALUE / 2)

    var needed = 0
    for (v in excess.indices) {
        if (excess[v] > 0) { flow.add(s2, v, excess[v]); needed += excess[v] }
        if (excess[v] < 0) flow.add(v, t2, -excess[v])
    }
    val got = flow.max(s2, t2)

    val assigned = HashMap<Slot, ClueSpot>()
    slots.forEachIndexed { i, slot ->
        slotEdges[i].firstOrNull { (_, e) -> flow.used(e) > 0 }?.let { (spot, _) -> assigned[slot] = spot }
    }
    return ClueAssignment(assigned, needed - got)
}

/** A small max-flow (Edmonds–Karp); graphs here have about a hundred nodes. */
private class Flow(n: Int) {
    private val adj = Array(n) { mutableListOf<Int>() }
    private val to = mutableListOf<Int>()
    private val cap = mutableListOf<Int>()
    private val original = mutableListOf<Int>()

    /** Adds u → v with capacity [c]; returns the edge id. */
    fun add(u: Int, v: Int, c: Int): Int {
        adj[u] += to.size; to += v; cap += c; original += c
        adj[v] += to.size; to += u; cap += 0; original += 0
        return to.size - 2
    }

    fun used(e: Int) = original[e] - cap[e]

    fun max(s: Int, t: Int): Int {
        var total = 0
        while (true) {
            val via = IntArray(adj.size) { -1 }
            val queue = ArrayDeque(listOf(s))
            while (queue.isNotEmpty() && via[t] < 0) {
                val u = queue.removeFirst()
                for (e in adj[u]) {
                    val v = to[e]
                    if (cap[e] > 0 && via[v] < 0 && v != s) { via[v] = e; queue += v }
                }
            }
            if (via[t] < 0) return total
            var push = Int.MAX_VALUE
            var v = t
            while (v != s) { push = minOf(push, cap[via[v]]); v = to[via[v] xor 1] }
            v = t
            while (v != s) { cap[via[v]] -= push; cap[via[v] xor 1] += push; v = to[via[v] xor 1] }
            total += push
        }
    }
}

/** What the layout search aims for. */
data class LayoutGoal(
    /** Answer lengths the word list can fill; a slot of any other length counts as a fault. */
    val lengths: Set<Int>,
    /**
     * Penalty per answer of 2, 3 and 4 letters: the owner finds short ones dull and wants long words (2026-12).
     * Every clue cell needs an answer, so fewer short answers also means fewer clue cells and longer rows.
     */
    val shortPenalties: List<Double> = listOf(6.0, 3.5, 1.0),
    /** How many words there are of each length; without it the search ignores [tightPenalty]. */
    val wordCounts: Map<Int, Int> = emptyMap(),
    /**
     * Penalty for a slot crossed so often that few words can be expected to fit, see [Sketch]. It leads to an open
     * weave, where long words cross at about every other letter instead of at each one.
     */
    val tightPenalty: Double = 1.5,
    /** If set, slots the word list certainly can't fill count as faults too. */
    val letters: LetterCheck? = null,
    /** If set, the layout needs a slot this word can fill (the picture's answer). */
    val needWord: String? = null,
    /** Slots whose word is already decided (the long words); the search keeps their cells as they are. */
    val pinned: Map<Slot, String> = emptyMap(),
) {
    /** [pinned] by index in [slots], the form [LetterCheck] takes. */
    fun pinsIn(slots: List<Slot>): Map<Int, String> =
        if (pinned.isEmpty()) emptyMap() else buildMap { slots.forEachIndexed { i, s -> pinned[s]?.let { put(i, it) } } }
}

/**
 * How far a layout is from usable: 0 means every rule in format/README.md holds (no orphan letters,
 * every slot has a fillable length, a complete clue assignment) and, with [LayoutGoal.letters], that no slot
 * is certainly unfillable.
 */
fun faults(layout: Layout, goal: LayoutGoal): Int {
    val slots = layout.slots
    val pins = goal.pinsIn(slots)
    val dead = goal.letters?.deadSlots(slots, pins) ?: 0
    var faults = layout.orphans() + slots.count { it.length !in goal.lengths } + layout.assignment.missing + dead
    val need = goal.needWord
    if (need != null) {
        val targets = slots.indices.filter { slots[it].length == need.length && it !in pins }
        // Only worth the extra checks once the rest passes; until then "not yet" is enough.
        val fits = targets.isNotEmpty() && dead == 0 &&
            (goal.letters == null || targets.any { goal.letters.deadSlots(slots, pins + (it to need)) == 0 })
        if (!fits) faults++
    }
    return faults
}

/**
 * Searches for a usable layout by simulated annealing: start from random cells, flip one cell at a time,
 * keep changes that lower the cost (and sometimes ones that raise it, less often as it cools).
 * The cost is faults plus the preferences in [LayoutGoal]. It runs on plain arrays ([Sketch]) without the letter check,
 * which is slow; that check, and the exact clue assignment, decide at the end whether the result is returned.
 * Null when it isn't usable; the caller then tries again.
 */
fun searchLayout(
    width: Int,
    height: Int,
    goal: LayoutGoal,
    random: Random,
    steps: Int = 60_000,
    picture: Set<Cell> = emptySet(),
    deadline: Long = Long.MAX_VALUE,
    fixed: Map<Cell, Boolean> = emptyMap(),
): Layout? = searchLayouts(width, height, goal, random, steps, picture, deadline, fixed, atMost = 1).firstOrNull()

/**
 * As [searchLayout], but keeps wandering near the grid it found and returns up to [atMost] different usable ones, best
 * first. A neighbour costs far less than a new search, and one of them can often be filled when the first can't.
 */
fun searchLayouts(
    width: Int,
    height: Int,
    goal: LayoutGoal,
    random: Random,
    steps: Int = 60_000,
    picture: Set<Cell> = emptySet(),
    /** System.nanoTime() after which to stop early (returns null); Long.MAX_VALUE for no limit. */
    deadline: Long = Long.MAX_VALUE,
    /** Cells that must stay as they are: true for a clue cell, false for a letter (around the long words). */
    fixed: Map<Cell, Boolean> = emptyMap(),
    atMost: Int = 20,
): List<Layout> {
    // The top-left cell is always a clue (unless it's picture): a letter there could have no clue next to it.
    val still = fixed + (Cell(0, 0) to true)
    val sketch = Sketch(width, height, goal)
    val free = mutableListOf<Int>()
    for (i in 0 until width * height) {
        val c = Cell(i / width, i % width)
        val asClue = random.nextDouble() < START_CLUES
        sketch.kind[i] = when {
            c in picture -> Sketch.PICTURE
            still[c] ?: asClue -> Sketch.CLUE
            else -> Sketch.LETTER
        }
        if (c !in picture && c !in still) free += i
    }
    var cost = sketch.cost()
    val checked = HashSet<String>()
    val found = LinkedHashMap<String, Pair<Double, Layout>>()
    /** Keeps the sketch if it passes the exact checks. */
    fun keepIfUsable() {
        val key = sketch.kind.joinToString("")
        if (!checked.add(key)) return
        val layout = Layout(
            width, height,
            BooleanArray(width * height) { sketch.kind[it] == Sketch.CLUE },
            BooleanArray(width * height) { sketch.kind[it] == Sketch.PICTURE },
        )
        if (faults(layout, goal) == 0) found[key] = cost to layout
    }
    val total = if (free.isEmpty()) 0 else steps + steps / 2 // the extra half wanders at the end temperature
    for (step in 0 until total) {
        if (step % 512 == 0 && System.nanoTime() > deadline) return emptyList()
        if (step >= steps && step % 40 == 0) {
            sketch.cost() // the last try may have been undone
            if (sketch.faults == 0) keepIfUsable()
            if (found.size >= atMost || checked.size >= MAX_CHECKS) break
        }
        val temp = START_TEMP * Math.pow(END_TEMP / START_TEMP, minOf(1.0, step.toDouble() / steps))
        val i = free[random.nextInt(free.size)]
        sketch.kind[i] = 1 - sketch.kind[i]
        val next = sketch.cost()
        if (next <= cost - temp * ln(1.0 - random.nextDouble())) cost = next else sketch.kind[i] = 1 - sketch.kind[i]
    }
    sketch.cost()
    if (found.isEmpty() && sketch.faults == 0) keepIfUsable()
    return found.values.sortedBy { it.first }.map { it.second }
}

/** Share of clue cells to start from, near where good grids end up. */
private const val START_CLUES = 0.27
private const val START_TEMP = 2.5
private const val END_TEMP = 0.5

/** Exact checks per search: they're slow, and when this many neighbours fail the rest will too. */
private const val MAX_CHECKS = 60

/** Weight of one fault in the search cost: above any single preference. */
private const val FAULT_COST = 5.0

/**
 * A layout as plain int arrays, for the thousands of tries per second the search makes; [Layout] is the readable form.
 * [cost] recounts everything: slots, orphans, clue assignment and preferences.
 */
private class Sketch(val width: Int, val height: Int, val goal: LayoutGoal) {
    val kind = IntArray(width * height)
    /** Broken rules found by the last [cost]. The clue assignment is a lower bound; [assignClues] is exact. */
    var faults = 0
        private set

    private val fillable = BooleanArray(maxOf(width, height) + 1) { it in goal.lengths }
    private val needLength = goal.needWord?.length ?: 0
    /** How many pinned slots have the needed length: those can't take the picture's word. */
    private val needSlots = if (needLength == 0) 0 else 1 + goal.pinned.values.count { it.length == needLength }

    // Per slot: its possible clue spots, numbered 2 × cell (answer starts right) or 2 × cell + 1 (below), or -1.
    private val left = IntArray(width * height * 2)
    private val above = IntArray(width * height * 2)
    private var slots = 0
    private val inSlot = IntArray(width * height)
    private val start = IntArray(width * height * 2)
    private val length = IntArray(width * height * 2)
    /** ln of the number of words per length: how much choice a slot starts with. */
    private val choice = DoubleArray(maxOf(width, height) + 1) { ln((goal.wordCounts[it] ?: 1).toDouble()) }
    /** The letter each cell already has from a pinned word, or a space. */
    private val known = CharArray(width * height) { ' ' }.also { k ->
        for ((slot, word) in goal.pinned) slot.cells.forEachIndexed { i, c -> k[c.row * width + c.col] = word[i] }
    }
    private val fitting = HashMap<Int, Double>()

    /** ln of how many words of [length] have [letter] at [position]; far below zero when there are none. */
    private fun fitting(length: Int, position: Int, letter: Char): Double =
        fitting.getOrPut((length * 64 + position) * 64 + MACEDONIAN_LETTERS.indexOf(letter)) {
            goal.letters?.count(length, position, letter)?.let { if (it == 0) -8.0 else ln(it.toDouble()) } ?: choice[length]
        }
    // Matchings: which slot holds each spot, and which slot answers for each clue cell.
    private val spotSlot = IntArray(width * height * 2)
    private val cellSlot = IntArray(width * height)
    private val seen = IntArray(width * height * 2)
    private var round = 0

    fun cost(): Double {
        slots = 0
        inSlot.fill(0)
        var preference = 0.0
        faults = 0
        var needed = 0
        for (dir in 0..1) {
            val step = if (dir == 0) 1 else width
            val lines = if (dir == 0) height else width
            val size = if (dir == 0) width else height
            for (line in 0 until lines) {
                var i = if (dir == 0) line * width else line
                var run = 0
                for (k in 0..size) {
                    if (k < size && kind[i] == LETTER) run++
                    else {
                        if (run >= 2) {
                            val first = i - run * step
                            val row = first / width
                            val col = first % width
                            left[slots] = if (col > 0 && kind[first - 1] == CLUE) 2 * (first - 1) else -1
                            above[slots] = if (row > 0 && kind[first - width] == CLUE) 2 * (first - width) + 1 else -1
                            for (n in 0 until run) inSlot[first + n * step]++
                            start[slots] = if (dir == 0) first else -1 - first // the sign tells the direction
                            length[slots] = run
                            slots++
                            if (!fillable[run]) faults++
                            if (run == needLength) needed++
                            if (run - 2 < goal.shortPenalties.size) preference += goal.shortPenalties[run - 2]
                        }
                        run = 0
                    }
                    i += step
                }
            }
        }
        for (i in kind.indices) {
            if (kind[i] == LETTER && inSlot[i] == 0) faults++
        }
        if (goal.wordCounts.isNotEmpty()) for (s in 0 until slots) preference += goal.tightPenalty * tightness(s)
        if (needed < needSlots) faults++
        faults += unassigned()
        return FAULT_COST * faults + preference
    }

    /**
     * How far slot [s] is from having enough choice. A crossing leaves about one word in [LETTER_CHOICE] squared, so
     * each of the two words pays half of that; what's left of ln(number of words) should stay above [SPARE_CHOICE].
     */
    private fun tightness(s: Int): Double {
        val across = start[s] >= 0
        val first = if (across) start[s] else -1 - start[s]
        val step = if (across) 1 else width
        var crossings = 0
        var decided = 0
        var words = choice[length[s]]
        for (n in 0 until length[s]) {
            val cell = first + n * step
            if (known[cell] != ' ') {
                decided++
                words += fitting(length[s], n, known[cell]) - choice[length[s]] // as if letters were independent
            } else if (inSlot[cell] == 2) crossings++
        }
        if (decided == length[s]) return 0.0 // a pinned word itself
        return maxOf(0.0, SPARE_CHOICE + crossings * LETTER_CHOICE - words)
    }

    /** Slots that can't all get a spot of their own, plus clue cells that can't all get a slot of their own. */
    private fun unassigned(): Int {
        spotSlot.fill(-1)
        cellSlot.fill(-1)
        var missing = 0
        var used = 0
        for (s in 0 until slots) {
            round++
            if (!spotFor(s)) missing++
            round++
            if (cellFor(s)) used++
        }
        return missing + kind.count { it == CLUE } - used
    }

    /** Gives slot [s] a spot, moving other slots to their second choice when needed (augmenting path). */
    private fun spotFor(s: Int): Boolean = trySpot(s, left[s]) || trySpot(s, above[s])
    private fun trySpot(s: Int, spot: Int): Boolean {
        if (spot < 0 || seen[spot] == round) return false
        seen[spot] = round
        if (spotSlot[spot] >= 0 && !spotFor(spotSlot[spot])) return false
        spotSlot[spot] = s
        return true
    }

    private fun cellFor(s: Int): Boolean = tryCell(s, left[s]) || tryCell(s, above[s])
    private fun tryCell(s: Int, spot: Int): Boolean {
        if (spot < 0 || seen[spot / 2] == round) return false
        seen[spot / 2] = round
        if (cellSlot[spot / 2] >= 0 && !cellFor(cellSlot[spot / 2])) return false
        cellSlot[spot / 2] = s
        return true
    }

    companion object {
        /** Half of ln(1 / the chance that two words agree on a letter), about 1 in 14 for Macedonian. */
        const val LETTER_CHOICE = 1.3
        const val SPARE_CHOICE = 0.5
        const val LETTER = 0
        const val CLUE = 1
        const val PICTURE = 2
    }
}
