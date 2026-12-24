package mk.skandi.generator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

private fun puzzle(number: Int, date: String, id: String = "%04d".format(number)) =
    Puzzle(1, id, number, date, 3, 3, listOf("###", "###", "###"), emptyList(), emptyList())

class ArchiveTest {
    private val good = listOf(puzzle(1, "2026-11-15"), puzzle(2, "2026-11-17"), puzzle(3, "2026-12-22"))

    /** The only error of [puzzles] with a matching index. */
    private fun errorOf(vararg puzzles: Puzzle) = checkArchive(puzzles.toList(), indexToJson(indexOf(puzzles.toList())))

    @Test fun `good archive has no errors, gaps between dates are fine`() =
        assertEquals(emptyList<String>(), checkArchive(good, indexToJson(indexOf(good))))

    @Test fun `index is sorted by number and round-trips`() {
        val entries = indexOf(good.reversed())
        assertEquals(listOf(1, 2, 3), entries.map { it.number })
        assertEquals(entries, parseIndex(indexToJson(entries)))
        assertEquals(emptyList<IndexEntry>(), parseIndex(indexToJson(emptyList())))
    }

    @Test fun `id must be the number with four digits`() =
        assertTrue(errorOf(puzzle(7, "2026-11-15", id = "7")).single().contains("\"0007\""))

    @Test fun `numbers and dates are unique`() {
        assertTrue(errorOf(puzzle(1, "2026-11-15"), puzzle(1, "2026-11-16")).any { "number 1" in it })
        assertTrue(errorOf(puzzle(1, "2026-11-15"), puzzle(2, "2026-11-15")).any { "date 2026-11-15" in it })
    }

    @Test fun `dates go up with numbers`() =
        assertTrue(errorOf(puzzle(1, "2026-11-16"), puzzle(2, "2026-11-15")).single().contains("must be dated after"))

    @Test fun `missing, stale and unreadable index`() {
        assertTrue(checkArchive(good, null).single().contains("missing"))
        assertTrue(checkArchive(good, indexToJson(indexOf(good.take(2)))).single().contains("doesn't match"))
        assertTrue(checkArchive(good, "{").single().contains("not a JSON object"))
    }

    @Test fun `index with the wrong shape is rejected`() {
        for (bad in listOf(
            "[]",
            """{"format": "1", "puzzles": []}""",
            """{"format": 2, "puzzles": []}""",
            """{"format": 1}""",
            """{"format": 1, "puzzles": [], "extra": 1}""",
            """{"format": 1, "puzzles": [{"id": "0001", "number": "1", "date": "2026-11-15"}]}""",
            """{"format": 1, "puzzles": [{"id": "0001", "number": 1}]}""",
        )) assertThrows(bad, FormatException::class.java) { parseIndex(bad) }
    }

    @Test fun `next date is the first free day, never in the past`() {
        val today = LocalDate.parse("2026-12-21")
        assertEquals("2026-12-21", nextDate(emptyList(), today))
        assertEquals("2026-12-21", nextDate(good.take(2), today)) // newest is long past
        assertEquals("2026-12-23", nextDate(good, today)) // newest is 2026-12-22
    }
}

class ArchiveCliTest {
    private val wordsArg = listOf("--words", File(repoRoot, "data/words/words.tsv").path)
    private fun folder() = File(Files.createTempDirectory("skandi").toFile(), "puzzles").apply { mkdirs() }
    /** Small grids, which take seconds; the default size compares puzzles for up to two minutes. */
    private fun generateInto(folder: File, name: String, vararg more: String) =
        generateCommand(listOf("--out", File(folder, name).path, "--seed", "5", "--width", "5", "--height", "6") + more + wordsArg)
    private fun read(folder: File, name: String) = parsePuzzle(File(folder, name).readText())
    private fun longAnswers(p: Puzzle) = p.entries().map { it.answer }.filter { it.length >= 3 }.toSet()

    @Test fun `number comes from the file name, date follows, index is updated, answers don't repeat`() {
        val f = folder()
        assertTrue(generateInto(f, "0003.json", "--date", "2099-01-31"))
        assertTrue(generateInto(f, "0004.json"))
        val a = read(f, "0003.json")
        val b = read(f, "0004.json")
        assertEquals(3 to 4, a.number to b.number)
        assertEquals("2099-02-01", b.date)
        assertEquals(emptySet<String>(), longAnswers(a) intersect longAnswers(b))
        assertEquals(indexOf(listOf(a, b)), parseIndex(File(f, INDEX_FILE).readText()))
    }

    @Test fun `avoid takes 0 or more`() {
        val f = folder()
        val small = arrayOf("--avoid", "0")
        assertTrue(generateInto(f, "0001.json", "--date", "2099-01-01", *small))
        for (n in 2..6) assertTrue(generateInto(f, "000$n.json", *small))
        val answers = puzzleFiles(f).flatMap { longAnswers(read(f, it.name)) }
        assertTrue("some answer repeats", answers.size > answers.toSet().size)
        assertFalse(generateInto(f, "0003.json", "--avoid", "-1"))
    }

    @Test fun `a date that clashes with a neighbour is refused`() {
        val f = folder()
        assertTrue(generateInto(f, "0002.json", "--date", "2099-01-10"))
        assertFalse(generateInto(f, "0003.json", "--date", "2099-01-10"))
        assertFalse(generateInto(f, "0001.json", "--date", "2099-01-10"))
        assertEquals(listOf("0002.json"), puzzleFiles(f).map { it.name })
        assertTrue(generateInto(f, "0001.json", "--date", "2099-01-09"))
    }

    @Test fun `an unreadable puzzle stops generate and index instead of being left out`() {
        val f = folder()
        assertTrue(generateInto(f, "0001.json", "--date", "2099-01-01"))
        val index = File(f, INDEX_FILE).readText()
        File(f, "0002.json").writeText("{")
        assertFalse(generateInto(f, "0003.json"))
        assertFalse(File(f, "0003.json").exists())
        assertFalse(indexCommand(listOf(f.path)))
        assertEquals(index, File(f, INDEX_FILE).readText())
    }

    @Test fun `a picture asked for by name may repeat`() {
        val f = folder()
        assertTrue(generateInto(f, "0001.json", "--date", "2099-01-01", "--picture", "oblak.svg"))
        assertTrue(generateInto(f, "0002.json", "--picture", "oblak.svg"))
        assertEquals(setOf("ОБЛАК"), longAnswers(read(f, "0001.json")) intersect longAnswers(read(f, "0002.json")))
    }

    @Test fun `index needs one folder`() {
        assertFalse(indexCommand(emptyList()))
        assertFalse(indexCommand(listOf("/no/such/folder")))
    }
}
