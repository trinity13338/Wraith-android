package app.wraith.client

import app.wraith.client.ui.StarField
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

class StarFieldTest {
    @Test fun driftFlightAndReconnect() {
        val sky = StarField(Random(227))
        repeat(60) { sky.step(false, 1f / 60) }
        assertEquals(1.3, hypot(sky.x, sky.y), 0.001)
        sky.step(true, 0.016f)
        val heading = sky.dx to sky.dy
        repeat(120) { sky.step(true, 1f / 60) }
        assertTrue(sky.speed > 0.99f)
        assertEquals(heading, sky.dx to sky.dy)
        repeat(120) { sky.step(false, 1f / 60) }
        assertTrue(sky.speed < 0.01f)
        sky.step(true, 0.016f)
        assertNotEquals(heading, sky.dx to sky.dy)
    }
}
