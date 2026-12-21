package app.wraith.client

import app.wraith.client.ui.MatrixField
import app.wraith.client.ui.matrixGlyph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MatrixFieldTest {
    @Test fun staysHiddenUntilConnectedAndClearsAfterDisconnect() {
        val field = MatrixField(Random(7))
        val rows = 60
        repeat(60) { field.step(false, 1f / 60) }
        assertEquals(0f, field.visibility, 0f)
        assertEquals(0f, field.elapsed, 0f)

        // The first connected frame resets the field: every head is still above the screen.
        field.step(true, 0f)
        assertEquals(0f, field.visibility, 0f)
        assertTrue(field.columns.all { field.head(it, rows) < 0f })

        repeat(60) { field.step(true, 1f / 60) }
        assertEquals(1f, field.visibility, 0f)
        assertTrue(field.columns.any { field.head(it, rows) > 0f })

        val elapsed = field.elapsed
        repeat(60) { field.step(false, 1f / 60) }
        assertEquals(elapsed, field.elapsed, 0f)
        assertEquals(0f, field.visibility, 0f)

        // Reconnecting starts the rain over instead of continuing the old trails.
        field.step(true, 1f / 60)
        assertTrue(field.elapsed < elapsed)
        assertEquals(0.05f, field.visibility, 0.001f)
    }

    @Test fun columnsFallAndReconnectReshufflesThem() {
        val field = MatrixField(Random(11))
        field.step(true, 0f)
        val rows = 60
        val column = field.columns[0]
        val start = field.head(column, rows)
        field.step(true, 1f / 600)
        assertTrue(field.head(column, rows) > start)

        val before = field.columns.map { it.speed to it.trail }
        repeat(10) { field.step(false, 1f / 60) }
        field.step(true, 0f)
        assertNotEquals(before, field.columns.map { it.speed to it.trail })
    }

    @Test fun trailLeavesTheBottomBeforeTheColumnWraps() {
        val field = MatrixField(Random(19))
        field.step(true, 0f)
        val rows = 60
        val column = field.columns[0]
        val span = rows + 2 * column.trail
        val initialPhase = column.lead * column.trail / span
        fun timeAt(head: Float) = ((((head + column.trail) / span - initialPhase) % 1f) + 1f) % 1f / column.speed

        // The oldest trail glyph is still on the last row when the head is two rows below the screen.
        val lastVisible = field.head(column, rows, timeAt(rows + column.trail - 2f))
        assertTrue(lastVisible - (column.trail - 1) < rows)

        // By the end of the cycle the whole trail, not just the head, has left through the bottom.
        val gone = field.head(column, rows, timeAt(rows + column.trail - 0.5f))
        assertTrue(gone - (column.trail - 1) >= rows)
    }

    @Test fun glyphsAreStableAndInsideTheAlphabet() {
        val glyphs = HashSet<Int>()
        for (column in 0 until 8) {
            for (row in 0 until 8) {
                val glyph = matrixGlyph(column, row, 3)
                assertEquals(glyph, matrixGlyph(column, row, 3))
                assertTrue(glyph in 0 until 81)
                glyphs += glyph
            }
        }
        assertTrue(glyphs.size > 16)
        assertNotEquals(matrixGlyph(0, 0, 3), matrixGlyph(0, 0, 4))
    }
}
