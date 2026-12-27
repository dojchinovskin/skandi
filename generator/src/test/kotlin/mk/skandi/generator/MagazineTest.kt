package mk.skandi.generator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MagazineTest {
    // ОКО / КОС / down: ОК, КО, ОС; the picture is on the right.
    private val rows = parseGrid("####*\n#ОКО*\n#КОС*\n")
    private fun word(answer: String, picture: String? = null, vararg clues: String = arrayOf("Опис")) = Word(answer, clues.toList(), picture, 0)
    private val words = listOf(word("ОКО", "oko.svg"), word("КОС"), word("ОК"), word("КО"), word("ОС"))
    private val pictures = mapOf("oko.svg" to PictureInfo("oko.svg", "Око", "Skandi", 0))

    @Test fun `builds a valid puzzle with straight arrows and the picture answer`() {
        val p = magazinePuzzle(rows, words, pictures, 7, "2026-12-26", seed = 1)
        assertEquals(Report(emptyList(), emptyList()), validate(p))
        assertTrue(p.clues.none { it.bent })
        assertEquals(listOf(PICTURE_CLUE), p.clues.filter { it.highlight }.map { it.text })
        assertEquals(Picture(Cell(0, 4), 1, 3, "oko.svg", "Око", "Skandi"), p.pictures.single())
        assertEquals("0007", p.id)
    }

    @Test fun `a clue cell with no answer beside it becomes a filler, without a warning`() {
        val p = magazinePuzzle(rows, words, pictures, 7, "2026-12-26", seed = 1)
        assertEquals(".###*", p.grid[0])
    }

    @Test fun `a filler that could hold a clue is still reported`() {
        val p = magazinePuzzle(rows, words, pictures, 7, "2026-12-26", seed = 1)
        val hole = p.copy(grid = listOf(p.grid[0], ".ОКО*", p.grid[2]), clues = p.clues.filter { it.cell != Cell(1, 0) })
        assertTrue(validate(hole).warnings.any { "filler" in it })
    }

    @Test fun `lists words without a clue`() {
        assertEquals(listOf("КОС"), missingClues(rows, words.filter { it.answer != "КОС" }))
        val e = assertThrows(GenerateException::class.java) { magazinePuzzle(rows, words.drop(2), pictures, 7, "2026-12-26", 1) }
        assertTrue(e.message!!, "ОКО, КОС" in e.message!!)
    }

    @Test fun `avoids a clue that names another answer`() {
        val tricky = words.filter { it.answer != "КОС" } + word("КОС", null, "Има око", "Птица")
        for (seed in 1L..10L) assertEquals("Птица", magazinePuzzle(rows, tricky, pictures, 7, "2026-12-26", seed).clues.first { it.cell == Cell(2, 0) }.text)
    }

    @Test fun `a word that comes back gets another clue`() {
        val two = words.filter { it.answer != "КОС" } + word("КОС", null, "Птица", "Црна пее в мај")
        for (seed in 1L..10L) {
            fun clue(used: Set<Pair<String, String>>) = magazinePuzzle(rows, two, pictures, 7, "2026-12-26", seed, usedClues = used).clues.first { it.cell == Cell(2, 0) }.text
            assertEquals("Црна пее в мај", clue(setOf("КОС" to "Птица")))
            clue(setOf("КОС" to "Птица", "КОС" to "Црна пее в мај")) // all used: any clue will do
        }
    }

    @Test fun `refuses a broken grid`() {
        assertThrows(GenerateException::class.java) { parseGrid("##\n#") }
        assertThrows(GenerateException::class.java) { parseGrid("#A") } // Latin
        assertThrows(GenerateException::class.java) { magazinePuzzle(listOf("ОКО"), words, pictures, 7, "2026-12-26", 1) } // no clue cell
    }
}
