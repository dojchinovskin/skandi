package mk.skandi.generator

import kotlinx.serialization.json.JsonPrimitive
import java.util.Random

/** The clue of every picture answer; the word list holds only ordinary clues (data/words/README.md). */
const val PICTURE_CLUE = "Што е на сликата?"

/** What to build. */
data class GenerateRequest(
    val width: Int,
    val height: Int,
    val seed: Long,
    val number: Int,
    val date: String,
    val id: String = "%04d".format(number),
    /** Put a picture block in the grid (milestone 5); false gives letters and clues only. */
    val withPicture: Boolean = true,
    /** Picture file to use (a word's `слика`); null picks one of the picture words at random. */
    val pictureFile: String? = null,
    /** Picture block size in cells; null picks one from the grid size, see [defaultPictureSize]. */
    val pictureSize: Pair<Int, Int>? = null,
    /** Layouts to try before giving up; each gets a fresh annealing run and a fill attempt. */
    val attempts: Int = 5_000,
    /** Give up after this long too, e.g. when the word list is too small. */
    val timeLimitMillis: Long = 60_000,
    /** How often each answer was used in recent puzzles; less used words are preferred. */
    val recentUses: Map<String, Int> = emptyMap(),
    /** Finished puzzles to compare before taking the best, see [flaws]; stops early at a flawless one. */
    val candidates: Int = 5,
    /** Long words (see [MIN_LONG_WORD]) to build the grid around: the owner wants every puzzle to have some. */
    val longWords: Int = 0,
    /** Words that must be among the long ones, e.g. ones the owner asked for. */
    val withWords: List<String> = emptyList(),
)

/** From how many letters a word counts as long. */
const val MIN_LONG_WORD = 9

/** A generated puzzle plus how much work it took (shown by the command, useful for tuning). */
data class Generated(val puzzle: Puzzle, val attempt: Int, val fillAttempts: Int, val cutShort: Boolean = false)

/** Answer lengths worth building slots for: the list must have at least this many words of a length. */
const val MIN_WORDS_PER_LENGTH = 10

/** A square block of a third to half the grid's shorter side, 3×3 in 7×9 and 8×12: it leaves long rows beside it. */
fun defaultPictureSize(width: Int, height: Int): Pair<Int, Int> = ((minOf(width, height) + 2) / 3).coerceAtLeast(1).let { it to it }

/** Thrown for requests that can't work at all (no usable picture, list too small); the message says why. */
class GenerateException(message: String) : Exception(message)

/**
 * Builds a valid, fully dense puzzle (no filler cells) from [words], with a picture block when
 * [GenerateRequest.withPicture] is set, or returns null after [GenerateRequest.attempts] layouts or
 * [GenerateRequest.timeLimitMillis]. The same request and words give the same puzzle, unless the
 * time limit cuts the comparison short ([Generated.cutShort]), which depends on the machine. [pictures] is data/words/pictures.tsv, for the picture's description and credit.
 */
fun generate(words: List<Word>, request: GenerateRequest, pictures: Map<String, PictureInfo> = emptyMap()): Generated? {
    if (request.width !in MIN_SIZE..MAX_SIZE || request.height !in MIN_SIZE..MAX_SIZE) throw GenerateException("size must be $MIN_SIZE to $MAX_SIZE")
    val random = Random(request.seed)
    val filler = Filler(words)
    val lengths = filler.lengths.filterValues { it >= MIN_WORDS_PER_LENGTH }.keys
    if (lengths.isEmpty()) throw GenerateException("the word list needs at least $MIN_WORDS_PER_LENGTH words of some length")

    // Words that can be the picture's answer: they have a picture with a description, and a usable length.
    val pictureWords = if (!request.withPicture) emptyList() else {
        val (pw, ph) = request.pictureSize ?: defaultPictureSize(request.width, request.height)
        if (pw < 1 || ph < 1 || pw >= request.width || ph >= request.height) {
            throw GenerateException("picture block ${pw}×$ph doesn't fit a ${request.width}×${request.height} grid with room for words")
        }
        val usable = words.filter { it.picture != null && it.picture in pictures && it.answer.length in lengths && it.answer.length <= maxOf(request.width, request.height) }
        val chosen = if (request.pictureFile == null) usable else usable.filter { it.picture == request.pictureFile }
        if (chosen.isEmpty()) {
            throw GenerateException(
                if (request.pictureFile == null) "no word has a picture listed in pictures.tsv"
                else "no usable word has the picture ${request.pictureFile} (check words.tsv and pictures.tsv)",
            )
        }
        chosen
    }
    // The long words to choose from: they run down, the longer side of a phone puzzle.
    val asked = request.withWords.map { a -> words.find { it.answer == a } ?: throw GenerateException("$a is not in the word list, or was used in the last few puzzles") }
    asked.find { it.answer.length > request.height }?.let { throw GenerateException("${it.answer} needs a grid at least ${it.answer.length} high") }
    val longCount = maxOf(request.longWords, asked.size)
    val longChoices = words.filter { it.answer.length in MIN_LONG_WORD..request.height && it !in asked }
        .let { all -> all.filter { (request.recentUses[it.answer] ?: 0) == 0 }.ifEmpty { all } }
    if (longChoices.size + asked.size < longCount) throw GenerateException("not enough words of $MIN_LONG_WORD to ${request.height} letters for $longCount long words")
    val letters = LetterCheck(words)

    var fillAttempts = 0
    var best: Pair<Int, Generated>? = null
    var made = 0
    val deadline = System.nanoTime() + request.timeLimitMillis * 1_000_000
    for (attempt in 1..request.attempts) {
        if (made >= request.candidates || System.nanoTime() > deadline) break
        val placed = if (pictureWords.isEmpty()) null else placePicture(request, pictureWords, pictures, random)
        val longs = if (longCount == 0) LongWords.NONE else {
            val chosen = asked + longChoices.filter { it != placed?.word }.shuffled(random).take(longCount - asked.size)
            placeLongWords(chosen, request.width, request.height, placed?.cells.orEmpty(), random) ?: continue
        }
        // Only the asked words are decided now; the others just reserve a place of their length, and the filler
        // picks what fits there. Deciding them all up front leaves almost no grid that can be filled.
        val decided = longs.slots.filterValues { it in asked }
        val pinned = decided.mapValues { it.value.answer }
        val goal = LayoutGoal(lengths + longs.slots.keys.map { it.length }, letters = letters, needWord = placed?.word?.answer, pinned = pinned, wordCounts = filler.lengths)
        val layouts = searchLayouts(request.width, request.height, goal, random, picture = placed?.cells.orEmpty(), deadline = deadline, fixed = longs.cells)
        // The next candidate gets a new layout search, so candidates don't all look alike.
        val puzzle = layouts.firstNotNullOfOrNull { layout ->
            // Pin the picture word to one of the slots of its length (trying them in random order).
            val pins = goal.pinsIn(layout.slots)
            val targets = if (placed == null) listOf(null) else layout.slots.indices
                .filter { it !in pins && layout.slots[it].length == placed.word.answer.length && letters.deadSlots(layout.slots, pins + (it to placed.word.answer)) == 0 }
                .map { layout.slots[it] }.shuffled(random)
            targets.firstNotNullOfOrNull { target ->
                fillAttempts++
                val fixed = decided + if (target == null) emptyMap() else mapOf(target to placed!!.word)
                filler.fill(layout.slots, random, fixed = fixed, uses = request.recentUses)
                    ?.let { toPuzzle(layout, it, request, random, placed?.let { p -> p.picture to target!! }) }
            }
        } ?: continue
        // Belt and braces: never hand back a puzzle the validator would reject.
        val report = validate(puzzle)
        check(report.ok) { "generated an invalid puzzle (a generator bug): ${report.errors}" }
        val flaws = flaws(puzzle, request.recentUses)
        if (best == null || flaws < best!!.first) best = flaws to Generated(puzzle, attempt, fillAttempts)
        if (flaws == 0) return best!!.second
        made++
    }
    return best?.second?.copy(fillAttempts = fillAttempts, cutShort = made < request.candidates && System.nanoTime() > deadline)
}

/** Longest line and number of lines a clue has in half a clue cell on a phone (measured on the site). */
private const val SPLIT_LINE = 12
private const val SPLIT_LINES = 2

/** Whether a clue fits comfortably in a cell it shares with another clue. */
internal fun fitsSplitCell(text: String): Boolean {
    var lines = 1
    var length = 0
    for (word in text.split(' ')) {
        if (word.length > SPLIT_LINE) return false
        if (length > 0 && length + 1 + word.length > SPLIT_LINE) { lines++; length = 0 }
        length += word.length + if (length > 0) 1 else 0
    }
    return lines <= SPLIT_LINES
}

/** Whether a word in a clue is [answer] or a form of it with a short ending (НОВ and „Нова“, ЕЛЕН and „еленот“). */
internal fun givesAway(clueWord: String, answer: String) = clueWord.startsWith(answer) && clueWord.length - answer.length <= 2

private val CLUE_WORD = Regex("""\p{L}+""")

/**
 * What makes a valid puzzle less nice, in points: a clue that gives away another answer (15), a 2-letter answer (6),
 * a long clue in a split cell (3), a 3-letter answer (3), a 4-letter answer (1), each recent use of an answer (2), and each
 * answer of 7+ letters it's short of three, in grids that have room for them (4).
 */
internal fun flaws(p: Puzzle, recentUses: Map<String, Int>): Int {
    val answers = p.entries().map { it.answer }
    val clueWords = p.clues.flatMap { c -> CLUE_WORD.findAll(c.text).map { it.value.uppercase() }.toList() }.toSet()
    return 15 * answers.count { a -> a.length > 2 && clueWords.any { givesAway(it, a) } } +
        6 * answers.count { it.length == 2 } +
        3 * p.clues.groupBy { it.cell }.values.filter { it.size > 1 }.flatten().count { !fitsSplitCell(it.text) } +
        3 * answers.count { it.length == 3 } +
        answers.count { it.length == 4 } +
        2 * answers.sumOf { recentUses[it] ?: 0 } +
        if (maxOf(p.width, p.height) < MIN_LONG_WORD) 0 else 4 * maxOf(0, 3 - answers.count { it.length >= 7 })
}

/** A picture block for one attempt: which word it shows and which cells it covers. */
private data class PlacedPicture(val word: Word, val picture: Picture, val cells: Set<Cell>)

/** Where the long words go: their slots, and the cells the layout search must leave alone (true: clue cell). */
internal data class LongWords(val slots: Map<Slot, Word>, val cells: Map<Cell, Boolean>) {
    companion object { val NONE = LongWords(emptyMap(), emptyMap()) }
}

/**
 * Puts [words] into the grid, running down, each in its own random column with at least one column between
 * them (long words side by side would need every pair of letters to start a word). The cell above and below
 * a word becomes a clue cell; a word that starts at the top edge or under the picture has its clue on the left.
 * Null when no arrangement is found in a few tries.
 */
internal fun placeLongWords(words: List<Word>, width: Int, height: Int, picture: Set<Cell>, random: Random): LongWords? {
    retry@ for (attempt in 1..100) {
        val slots = LinkedHashMap<Slot, Word>()
        val cells = HashMap<Cell, Boolean>()
        /** Claims a cell; false when it's already something else. */
        fun claim(c: Cell, clue: Boolean) = c !in picture && !(c == Cell(0, 0) && !clue) && cells.getOrPut(c) { clue } == clue
        for (word in words) {
            val length = word.answer.length
            if (length > height) return null
            val col = random.nextInt(width)
            if (slots.keys.any { Math.abs(it.start.col - col) < 2 }) continue@retry
            val slot = Slot(Cell(random.nextInt(height - length + 1), col), Dir.DOWN, length)
            if (!slot.cells.all { claim(it, false) }) continue@retry
            val above = Cell(slot.start.row - 1, col)
            val below = Cell(slot.start.row + length, col)
            if (below.row < height && below !in picture && !claim(below, true)) continue@retry
            if (above.row >= 0 && above !in picture) { if (!claim(above, true)) continue@retry }
            else if (col == 0 || !claim(Cell(slot.start.row, col - 1), true)) continue@retry
            slots[slot] = word
        }
        return LongWords(slots, cells)
    }
    return null
}

/** Picks a picture word and puts its block in a random corner of the grid. */
private fun placePicture(request: GenerateRequest, words: List<Word>, info: Map<String, PictureInfo>, random: Random): PlacedPicture {
    val word = words[random.nextInt(words.size)]
    val (w, h) = request.pictureSize ?: defaultPictureSize(request.width, request.height)
    val row = if (random.nextBoolean()) 0 else request.height - h
    val col = if (random.nextBoolean()) 0 else request.width - w
    val meta = info.getValue(word.picture!!)
    val picture = Picture(Cell(row, col), w, h, meta.file, meta.alt, meta.credit)
    val cells = (row until row + h).flatMap { r -> (col until col + w).map { c -> Cell(r, c) } }.toSet()
    return PlacedPicture(word, picture, cells)
}

/**
 * Puts the words into the grid and picks one clue per word. With [picture], its cells become '*' and the
 * given slot's answer is the highlighted picture answer with [PICTURE_CLUE].
 */
fun toPuzzle(layout: Layout, fill: Map<Slot, Word>, request: GenerateRequest, random: Random, picture: Pair<Picture, Slot>? = null): Puzzle {
    val grid = Array(layout.height) { r ->
        CharArray(layout.width) { c ->
            when {
                layout.isClue(Cell(r, c)) -> CLUE
                layout.isPicture(Cell(r, c)) -> PICTURE
                else -> FILLER
            }
        }
    }
    for ((slot, word) in fill) slot.cells.forEachIndexed { i, c -> grid[c.row][c.col] = word.answer[i] }
    // Go through slots in layout order, not map order: Slot's hash includes an enum, whose hash differs
    // between JVM runs, and the random clue choices must happen in the same order for the same seed.
    val clues = layout.slots.map { slot ->
        val spot = layout.assignment.spots.getValue(slot)
        val word = fill.getValue(slot)
        if (slot == picture?.second) Clue(spot.cell, slot.dir, PICTURE_CLUE, highlight = true, start = spot.start)
        else {
            val shared = layout.assignment.spots.values.count { it.cell == spot.cell } > 1
            val fitting = if (shared) word.clues.filter(::fitsSplitCell).ifEmpty { word.clues } else word.clues
            Clue(spot.cell, slot.dir, fitting[random.nextInt(fitting.size)], start = spot.start)
        }
    }.sortedWith(compareBy({ it.cell.row }, { it.cell.col }, { it.start }))
    return Puzzle(
        format = 1,
        id = request.id,
        number = request.number,
        date = request.date,
        width = layout.width,
        height = layout.height,
        grid = grid.map { String(it) },
        clues = clues,
        pictures = listOfNotNull(picture?.first),
    )
}

/** Writes a puzzle as JSON in the same layout as the hand-made 0001.json: one clue per line. */
fun puzzleToJson(p: Puzzle): String {
    fun q(s: String) = JsonPrimitive(s).toString() // quoted and escaped
    val clues = p.clues.joinToString(",\n") { c ->
        buildString {
            append("    { \"row\": ${c.cell.row}, \"col\": ${c.cell.col}, \"dir\": ${q(c.dir.json)}")
            if (c.bent) append(", \"start\": ${q(c.start.json)}")
            append(", \"text\": ${q(c.text)}")
            if (c.highlight) append(", \"highlight\": true")
            append(" }")
        }
    }
    val pictures = p.pictures.joinToString(",\n") { pic ->
        "    { \"row\": ${pic.cell.row}, \"col\": ${pic.cell.col}, \"width\": ${pic.width}, \"height\": ${pic.height}, " +
            "\"file\": ${q(pic.file)}, \"alt\": ${q(pic.alt)}, \"credit\": ${q(pic.credit)} }"
    }
    fun list(body: String) = if (body.isEmpty()) "[]" else "[\n$body\n  ]"
    return """
        |{
        |  "format": ${p.format},
        |  "id": ${q(p.id)},
        |  "number": ${p.number},
        |  "date": ${q(p.date)},
        |  "width": ${p.width},
        |  "height": ${p.height},
        |  "grid": ${list(p.grid.joinToString(",\n") { "    ${q(it)}" })},
        |  "clues": ${list(clues)},
        |  "pictures": ${list(pictures)}
        |}
        |
    """.trimMargin()
}

/** A plain-text view of a puzzle for the terminal: the grid, then every answer with its clue. */
fun preview(p: Puzzle): String = buildString {
    p.grid.forEach { row -> appendLine(row.toCharArray().joinToString(" ")) }
    appendLine()
    for (e in p.entries()) {
        val arrow = when {
            e.clue.dir == Dir.ACROSS && !e.clue.bent -> "▸"
            e.clue.dir == Dir.DOWN && !e.clue.bent -> "▾"
            e.clue.dir == Dir.ACROSS -> "↳"
            else -> "⤵"
        }
        appendLine("  ${e.clue.cell} $arrow ${e.answer.padEnd(7)} ${e.clue.text}")
    }
}
