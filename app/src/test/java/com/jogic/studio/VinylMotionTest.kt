package com.jogic.studio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VinylMotionTest {
    @Test fun discAndSleeveAreFullyInsideSafeCanvas() {
        for(show in listOf(true,false)) {
            val g=VinylGeometry.forSleeve(show)
            assertTrue(g.centerX-g.radius>=65f && g.centerX+g.radius<=905f)
            assertTrue(g.centerY-g.radius>=460f && g.centerY+g.radius<1220f)
            if(show) assertTrue(g.sleeveX+g.sleeveSize+5f<g.centerX-g.radius)
        }
    }
    @Test fun recordMakesOneRevolutionEvery1800ms() {
        assertEquals(0f,vinylAngle(0),0.001f)
        assertEquals(180f,vinylAngle(900),0.001f)
        assertEquals(0f,vinylAngle(1800),0.001f)
        assertEquals(90f,vinylAngle(2250),0.001f)
    }
}
