package com.jogic.studio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VinylMotionTest {
    @Test fun discAndSleeveAreFullyInsideSafeCanvas() {
        for(show in listOf(true,false)) {
            val g=VinylGeometry.forSleeve(show)
            assertTrue(g.centerX-g.radius>=65f && g.centerX+g.radius<=1015f)
            assertTrue(g.centerY-g.radius>=460f && g.centerY+g.radius<1220f)
            val left=if(show)g.sleeveX else g.centerX-g.radius
            val right=g.centerX+g.radius
            assertEquals(540f,(left+right)/2f,.001f)
            if(show) {
                // Half the record is under the sleeve, and only the right half is rendered.
                assertEquals(g.sleeveX+g.sleeveSize,g.centerX,0.001f)
                assertEquals(g.centerX,g.visibleDiscLeft,0.001f)
                assertEquals(g.sleeveY+g.sleeveSize/2f,g.centerY,0.001f)
                assertTrue(g.centerX-g.radius>=g.sleeveX)
                assertTrue(g.sleeveX+g.sleeveSize+5f<=1015f && g.sleeveY+g.sleeveSize+8f<1220f)
            } else {
                assertEquals(g.centerX-g.radius,g.visibleDiscLeft,0.001f)
            }
        }
    }
    @Test fun recordMakesOneRevolutionEvery1800ms() {
        assertEquals(0f,vinylAngle(0),0.001f)
        assertEquals(180f,vinylAngle(900),0.001f)
        assertEquals(0f,vinylAngle(1800),0.001f)
        assertEquals(90f,vinylAngle(2250),0.001f)
    }
}
