package app.wraith.client

import app.wraith.client.ui.navRubber
import app.wraith.client.ui.navStretch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavLensTest {
    @Test fun stretchGrowsWithSpeedInBothDirectionsButHasALimit() {
        assertEquals(0f, navStretch(0f, 700f), 0f)
        val speeds = listOf(100f, 400f, 900f, 2000f)
        val stretches = speeds.map { navStretch(it, 700f) }
        assertEquals(stretches.sorted(), stretches)
        assertEquals(stretches, speeds.map { navStretch(-it, 700f) })
        assertTrue(navStretch(1_000_000f, 700f) <= 1f)
    }

    @Test fun lensFollowsTheFingerInsideAndGivesWayALittleOutside() {
        assertEquals(50f, navRubber(50f, 10f, 90f, 12f), 0f)
        assertTrue(navRubber(120f, 10f, 90f, 12f) in 90f..102f)
        assertTrue(navRubber(1_000_000f, 10f, 90f, 12f) <= 102f)
        assertTrue(navRubber(-1_000_000f, 10f, 90f, 12f) >= -2f)
    }
}
