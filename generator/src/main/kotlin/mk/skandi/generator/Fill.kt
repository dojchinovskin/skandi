package mk.skandi.generator

import java.util.Random

/**
 * Fills a layout's slots with words so that crossing letters agree and no word is used twice.
 *
 * Backtracking search: always fill the slot with the fewest words left that still fit (it's the most
 * likely to fail, so fail early), and after each choice work out what that rules out everywhere else:
 * a slot keeps only words whose letters the crossing slots still allow, over and over until nothing changes
 * (arc consistency, as in [LetterCheck]). That finds dead ends many words earlier than checking only the
 * slots next to the choice. Words are kept as bit sets per (length, position, letter).
 */
class Filler(words: List<Word>) {
    private val byLength: Map<Int, List<Word>> = words.groupBy { it.answer.length }

    /** index[length][position][letter] = words of that length with that letter at that position. */
    private val index: Map<Int, Array<Array<LongArray>>> = byLength.mapValues { (length, list) ->
        Array(length) { pos ->
            Array(MACEDONIAN_LETTERS.length) { letter ->
                LongArray(longs(list.size)).also { m ->
                    list.forEachIndexed { i, w -> if (w.answer[pos] == MACEDONIAN_LETTERS[letter]) m[i shr 6] = m[i shr 6] or (1L shl i) }
                }
            }
        }
    }

    val lengths: Map<Int, Int> get() = byLength.mapValues { it.value.size }

    /**
     * Returns a word for every slot, or null if there is none within [maxSteps] tries
     * (the caller then tries another layout). [fixed] slots must get exactly the given word.
     * Words with fewer [uses] (in recent puzzles) are tried first.
     */
    fun fill(slots: List<Slot>, random: Random, maxSteps: Int = 1_500, fixed: Map<Slot, Word> = emptyMap(), uses: Map<String, Int> = emptyMap()): Map<Slot, Word>? {
        if (slots.any { it.length !in byLength }) return null
        val n = slots.size
        if (n == 0) return emptyMap()
        val lists = slots.map { byLength.getValue(it.length) }
        val masks = slots.map { index.getValue(it.length) }
        // Cells are numbered; cellSlots[c] = the one or two slots through a cell.
        val number = HashMap<Cell, Int>()
        val cells = slots.map { s -> IntArray(s.length) { number.getOrPut(s.cell(it)) { number.size } } }
        val cellSlots = Array(number.size) { mutableListOf<Int>() }
        cells.forEachIndexed { i, cs -> cs.forEach { cellSlots[it] += i } }

        // The state the search narrows: words left per slot, letters left per cell (a bit per letter).
        var domains = Array(n) { i -> LongArray(longs(lists[i].size)).also { d -> for (w in lists[i].indices) d[w shr 6] = d[w shr 6] or (1L shl w) } }
        var letters = IntArray(number.size) { (1 shl MACEDONIAN_LETTERS.length) - 1 }
        val chosen = IntArray(n) { -1 }
        for ((slot, word) in fixed) {
            val i = slots.indexOf(slot)
            val w = byLength[slot.length]?.indexOfFirst { it.answer == word.answer } ?: -1
            if (i < 0 || w < 0) return null
            only(domains[i], w)
        }
        var steps = 0
        val fits = LongArray(domains.maxOf { it.size })
        val waiting = BooleanArray(n)

        /** Narrows everything that follows from the slots in [queue]; false when some slot has no word left. */
        fun narrow(queue: ArrayDeque<Int>): Boolean {
            waiting.fill(false)
            queue.forEach { waiting[it] = true }
            while (queue.isNotEmpty()) {
                val i = queue.removeFirst()
                waiting[i] = false
                val d = domains[i]
                for (pos in cells[i].indices) {
                    fits.fill(0L)
                    var rest = letters[cells[i][pos]]
                    while (rest != 0) {
                        val m = masks[i][pos][rest.countTrailingZeroBits()]
                        for (k in m.indices) fits[k] = fits[k] or m[k]
                        rest = rest and (rest - 1)
                    }
                    for (k in d.indices) d[k] = d[k] and fits[k]
                }
                if (d.all { it == 0L }) return false
                for (pos in cells[i].indices) {
                    val c = cells[i][pos]
                    var after = 0
                    var rest = letters[c]
                    while (rest != 0) {
                        val letter = rest.countTrailingZeroBits()
                        val m = masks[i][pos][letter]
                        if (d.indices.any { d[it] and m[it] != 0L }) after = after or (1 shl letter)
                        rest = rest and (rest - 1)
                    }
                    if (after == letters[c]) continue
                    letters[c] = after
                    for (other in cellSlots[c]) if (other != i && !waiting[other]) { waiting[other] = true; queue += other }
                }
            }
            return true
        }

        fun search(filled: Int): Boolean {
            if (filled == n) return true
            // Most constrained open slot first; ties go to the longer slot (more crossings to check).
            var slot = -1
            var fewest = Int.MAX_VALUE
            for (i in 0 until n) {
                if (chosen[i] >= 0) continue
                val left = domains[i].sumOf { it.countOneBits() }
                if (left < fewest || (left == fewest && slots[i].length > slots[slot].length)) { slot = i; fewest = left }
            }
            val d = domains[slot]
            val candidates = lists[slot].indices.filter { d[it shr 6] and (1L shl it) != 0L }.shuffled(random)
                .let { a -> if (uses.isEmpty()) a else a.sortedBy { uses[lists[slot][it].answer] ?: 0 } } // stable: random among equals
            for (w in candidates) {
                if (++steps > maxSteps) return false
                val savedDomains = domains
                val savedLetters = letters
                domains = Array(n) { domains[it].copyOf() }
                letters = letters.copyOf()
                chosen[slot] = w
                only(domains[slot], w)
                val queue = ArrayDeque(listOf(slot))
                // No word twice: take this one out of the other open slots of the same length.
                for (other in 0 until n) {
                    if (chosen[other] >= 0 || slots[other].length != slots[slot].length || domains[other][w shr 6] and (1L shl w) == 0L) continue
                    domains[other][w shr 6] = domains[other][w shr 6] and (1L shl w).inv()
                    queue += other
                }
                if (narrow(queue) && search(filled + 1)) return true
                domains = savedDomains
                letters = savedLetters
                chosen[slot] = -1
                if (steps > maxSteps) return false
            }
            return false
        }

        if (!narrow(ArrayDeque(slots.indices.toList())) || !search(0)) return null
        return slots.indices.associate { slots[it] to lists[it][chosen[it]] }
    }

    private fun only(d: LongArray, w: Int) { d.fill(0L); d[w shr 6] = 1L shl w }
    private fun longs(n: Int) = (n + 63) / 64
}
