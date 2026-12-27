package mk.skandi.generator

import java.util.Random

/**
 * The magazine look (owner's wish, 2026-12-26): clues along the top row and the left column, a picture in a corner, and
 * one open block of letters where nearly every letter is in two words, with only a few clue cells inside.
 *
 * Filling such a grid takes tens of thousands of words, far more than words.tsv has clues for. So it's done in two steps:
 * `tools/magazine` finds a grid of letters, someone writes clues for its new words into words.tsv, and
 * [magazinePuzzle] here turns the two into a puzzle.
 */

/** Parses a grid text file: rows of letters with '#' clue, '*' picture and '.' for an empty corner. */
fun parseGrid(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.also { rows ->
    if (rows.isEmpty() || rows.any { it.length != rows[0].length }) throw GenerateException("the grid needs rows of the same length")
    rows.forEach { row -> row.find { it !in MACEDONIAN_LETTERS && it != CLUE && it != PICTURE && it != FILLER }?.let { throw GenerateException("'$it' is not allowed in a grid") } }
}

/** The answers in a grid, in reading order: across first, then down. */
fun gridSlots(rows: List<String>): List<Pair<Slot, String>> {
    val layout = Layout(
        rows[0].length, rows.size,
        rows.joinToString("").map { it == CLUE || it == FILLER }.toBooleanArray(),
        rows.joinToString("").map { it == PICTURE }.toBooleanArray(),
    )
    return layout.slots.map { s -> s to s.cells.map { rows[it.row][it.col] }.joinToString("") }
}

/** The answers in a grid that words.tsv has no clue for yet. */
fun missingClues(rows: List<String>, words: List<Word>): List<String> {
    val known = words.map { it.answer }.toSet()
    return gridSlots(rows).map { it.second }.filter { it !in known }.distinct()
}

/**
 * Builds the puzzle for a finished grid. Every answer gets its clue in the cell right before it, so all arrows are
 * straight. One answer must have a picture in words.tsv (the longest such, unless [pictureFile] names one); it becomes the
 * highlighted picture answer. A word that comes back gets a clue that [usedClues] (answer to clue text) doesn't have, if there is one.
 */
fun magazinePuzzle(rows: List<String>, words: List<Word>, pictures: Map<String, PictureInfo>, number: Int, date: String, seed: Long, pictureFile: String? = null, usedClues: Set<Pair<String, String>> = emptySet()): Puzzle {
    missingClues(rows, words).takeIf { it.isNotEmpty() }?.let { throw GenerateException("words.tsv has no clue for ${it.joinToString()}") }
    val byAnswer = words.associateBy { it.answer }
    val random = Random(seed)
    val slots = gridSlots(rows)
    val cells = rows.indices.flatMap { r -> rows[r].indices.map { Cell(r, it) } }
    val block = cells.filter { rows[it.row][it.col] == PICTURE }
    val shown = if (block.isEmpty()) null else slots.filter { s -> byAnswer.getValue(s.second).picture.let { it in pictures && (pictureFile == null || it == pictureFile) } }
        .maxByOrNull { it.second.length } ?: throw GenerateException("no answer in the grid has " + (pictureFile?.let { "the picture $it" } ?: "a picture"))
    val clueCells = slots.map { (s, _) -> s.start.prev(s.dir) }
    slots.zip(clueCells).find { (_, c) -> rows.getOrNull(c.row)?.getOrNull(c.col) != CLUE }
        ?.let { throw GenerateException("${it.first.second} has no clue cell before it") }
    val answers = slots.map { it.second }
    val clues = slots.mapIndexed { i, (slot, answer) ->
        if (slot == shown?.first) return@mapIndexed Clue(clueCells[i], slot.dir, PICTURE_CLUE, highlight = true, start = straight(slot.dir))
        val shared = clueCells.count { it == clueCells[i] } > 1
        // As in [flaws]: a clue shouldn't name another answer, and two clues in one cell should be short.
        val fine = byAnswer.getValue(answer).clues.let { all -> all.filter { c -> answers.none { it != answer && names(c, it) } }.ifEmpty { all } }
        val fitting = if (shared) fine.filter(::fitsSplitCell).ifEmpty { fine } else fine
        val fresh = fitting.filter { (answer to it) !in usedClues }.ifEmpty { fitting }
        Clue(clueCells[i], slot.dir, fresh[random.nextInt(fresh.size)], start = straight(slot.dir))
    }.sortedWith(compareBy({ it.cell.row }, { it.cell.col }, { it.start }))
    val picture = shown?.let {
        val info = pictures.getValue(byAnswer.getValue(it.second).picture!!)
        val first = block.first()
        Picture(first, block.maxOf { c -> c.col } - first.col + 1, block.maxOf { c -> c.row } - first.row + 1, info.file, info.alt, info.credit)
    }
    // A clue cell no answer starts at becomes a filler; the site prints the logo or the number in it.
    val grid = rows.mapIndexed { r, row -> String(CharArray(row.length) { c -> if (row[c] == CLUE && Cell(r, c) !in clueCells) FILLER else row[c] }) }
    return Puzzle(1, "%04d".format(number), number, date, rows[0].length, rows.size, grid, clues, listOfNotNull(picture))
}

private fun straight(dir: Dir) = if (dir == Dir.ACROSS) Start.RIGHT else Start.BELOW

private val WORD_IN_CLUE = Regex("""\p{L}+""")

/** Whether a clue gives away [answer], see [givesAway]. */
internal fun names(clue: String, answer: String) = WORD_IN_CLUE.findAll(clue).any { givesAway(it.value.uppercase(), answer) }
