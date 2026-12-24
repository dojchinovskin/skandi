package mk.skandi.generator

/**
 * A quick test of whether a layout can be filled from the word list, used while searching for layouts.
 *
 * It narrows every slot to the words whose letters could still fit, cell by cell, until nothing changes
 * (arc consistency). A slot left with no words means the layout certainly can't be filled; the reverse
 * isn't guaranteed, so [Filler] still does the real fill. Words and letter sets are packed into longs, so
 * a check is a few thousand bit operations.
 */
class LetterCheck(words: List<Word>) {
    private val byLength: Map<Int, List<String>> = words.map { it.answer }.groupBy { it.length }

    /** masks[length][position][letter]: bit i set when word i of that length has that letter there. */
    private val masks: Map<Int, Array<Array<LongArray>>> = byLength.mapValues { (length, list) ->
        Array(length) { pos ->
            Array(LETTERS) { letter ->
                LongArray(longs(list.size)).also { m -> list.forEachIndexed { i, w -> if (w[pos] == MACEDONIAN_LETTERS[letter]) m.set(i) } }
            }
        }
    }

    /** anywhere[length][position]: the letters some word of that length has there, one bit per letter. */
    private val anywhere: Map<Int, IntArray> = masks.mapValues { (_, m) ->
        IntArray(m.size) { pos -> (0 until LETTERS).fold(0) { set, l -> if (m[pos][l].any { it != 0L }) set or (1 shl l) else set } }
    }

    /** How many words of [length] have [letter] at [position]. */
    fun count(length: Int, position: Int, letter: Char): Int =
        masks[length]?.get(position)?.get(MACEDONIAN_LETTERS.indexOf(letter))?.sumOf { it.countOneBits() } ?: 0

    /**
     * How many slots end up with no word that fits; 0 means the layout passes this check.
     * [fixed] pins a word to a slot (by index), as the picture's answer is.
     */
    fun deadSlots(slots: List<Slot>, fixed: Map<Int, String> = emptyMap()): Int {
        if (slots.isEmpty()) return 0
        if (slots.any { it.length !in byLength }) return slots.count { it.length !in byLength }
        val width = slots.maxOf { maxOf(it.start.col, it.cell(it.length - 1).col) } + 1
        val height = slots.maxOf { maxOf(it.start.row, it.cell(it.length - 1).row) } + 1
        val cellLetters = IntArray(width * height) { ALL_LETTERS } // allowed letters per cell, one bit per letter
        val fits = LongArray(longs(byLength.values.maxOf { it.size }))
        val domains = slots.mapIndexed { i, s ->
            val list = byLength.getValue(s.length)
            LongArray(longs(list.size)).also { d ->
                val word = fixed[i]
                if (word == null) d.setAll(list.size) else list.indexOf(word).let { w -> if (w >= 0) d.set(w) }
            }
        }
        val dead = BooleanArray(slots.size)
        // Which slots cross each cell (at most one across, one down), to recheck only what a change touches.
        val across = IntArray(width * height) { -1 }
        val down = IntArray(width * height) { -1 }
        slots.forEachIndexed { i, s ->
            for (pos in 0 until s.length) {
                val c = s.cell(pos)
                (if (s.dir == Dir.ACROSS) across else down)[c.row * width + c.col] = i
            }
        }
        // Start from the letters each position can have at all; that's the same for every slot of a length.
        for ((i, s) in slots.withIndex()) {
            if (i in fixed) continue
            val any = anywhere.getValue(s.length)
            for (pos in 0 until s.length) s.cell(pos).let { c -> cellLetters[c.row * width + c.col] = cellLetters[c.row * width + c.col] and any[pos] }
        }
        val waiting = BooleanArray(slots.size) { true }
        val queue = ArrayDeque(slots.indices.toList())
        while (queue.isNotEmpty()) {
            val i = queue.removeFirst()
            waiting[i] = false
            if (dead[i]) continue
            val s = slots[i]
            val m = masks.getValue(s.length)
            val any = anywhere.getValue(s.length)
            val d = domains[i]
            // Keep only words whose every letter is still allowed in its cell.
            for (pos in 0 until s.length) {
                val c = s.cell(pos)
                val allowed = cellLetters[c.row * width + c.col] and any[pos]
                if (allowed == any[pos]) continue
                fits.fill(0L)
                var rest = allowed
                while (rest != 0) { fits.or(m[pos][rest.countTrailingZeroBits()]); rest = rest and (rest - 1) }
                d.and(fits)
            }
            if (d.all { it == 0L }) { dead[i] = true; continue }
            // The letters these words can put in each cell narrow the crossing slots.
            for (pos in 0 until s.length) {
                val c = s.cell(pos)
                val k = c.row * width + c.col
                val before = cellLetters[k]
                var after = 0
                var rest = before
                while (rest != 0) {
                    val letter = rest.countTrailingZeroBits()
                    if (d.intersects(m[pos][letter])) after = after or (1 shl letter)
                    rest = rest and (rest - 1)
                }
                if (after == before) continue
                cellLetters[k] = after
                val other = if (s.dir == Dir.ACROSS) down[k] else across[k]
                if (other >= 0 && !waiting[other] && !dead[other]) { waiting[other] = true; queue += other }
            }
        }
        return dead.count { it }
    }

    private companion object {
        val LETTERS = MACEDONIAN_LETTERS.length
        val ALL_LETTERS = (1 shl LETTERS) - 1
        fun longs(n: Int) = (n + 63) / 64
        fun LongArray.set(i: Int) { this[i / 64] = this[i / 64] or (1L shl (i % 64)) }
        fun LongArray.setAll(n: Int) { for (i in 0 until n) set(i) }
        // `fits` may be longer than the word sets; only the overlapping longs matter.
        fun LongArray.or(o: LongArray) { for (k in o.indices) this[k] = this[k] or o[k] }
        fun LongArray.and(o: LongArray) { for (k in indices) this[k] = this[k] and o[k] }
        fun LongArray.intersects(o: LongArray): Boolean { for (k in indices) if (this[k] and o[k] != 0L) return true; return false }
    }
}
