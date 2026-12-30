package com.konjed.ray.ui

import com.konjed.ray.ui.components.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class OccasionTest {
    private fun at(m: Int, d: Int, h: Int) = LocalDateTime.of(2027, m, d, h, 0)

    @Test fun bigSceneFollowsCalendarThenClock() {
        assertEquals(Scene.NewYear, bigScene(at(12, 31, 23), true))
        assertEquals(Scene.NewYear, bigScene(at(1, 1, 7), false))
        assertEquals(Scene.Night, bigScene(at(1, 2, 2), false))
        assertEquals(Scene.Nowruz, bigScene(at(3, 20, 12), false))
        assertEquals(Scene.Nowruz, bigScene(at(4, 2, 23), false))
        assertEquals(Scene.Day, bigScene(at(3, 19, 12), false))
        assertEquals(Scene.Day, bigScene(at(4, 3, 12), false))
        // asleep at night even with music on
        assertEquals(Scene.Night, bigScene(at(5, 5, 21), true))
        assertEquals(Scene.Music, bigScene(at(5, 5, 7), true))
        assertEquals(Scene.Morning, bigScene(at(5, 5, 6), false))
        assertEquals(Scene.Music, bigScene(at(5, 5, 20), true))
        assertEquals(Scene.Day, bigScene(at(5, 5, 12), false))
    }

    @Test fun logoShowsWhatHappensBeforeTheClock() {
        fun mood(now: LocalDateTime, connecting: Boolean = false, trouble: Boolean = false, speed: Boolean = false, ms: Long? = null, music: Boolean = false) =
            logoMood(now, connecting, trouble, speed, ms, music)
        val night = at(5, 5, 23)
        assertEquals(BirdMood.Busy, mood(night, connecting = true))
        assertEquals(BirdMood.Trouble, mood(night, trouble = true))
        assertEquals(BirdMood.Flying, mood(night, speed = true, ms = 60_000))
        assertEquals(BirdMood.Happy, mood(night, ms = 1_000))
        assertEquals(BirdMood.Sleep, mood(night, ms = 60_000, music = true))
        assertEquals(BirdMood.Chill, mood(at(5, 5, 12), music = true))
        assertEquals(BirdMood.Morning, mood(at(5, 5, 7)))
        assertEquals(BirdMood.Party, mood(at(3, 25, 2)))
        assertEquals(BirdMood.Idle, mood(at(5, 5, 12)))
        assertEquals(BirdMood.Happy, mood(at(5, 5, 12), ms = 6 * 60_000))
    }

    @Test fun snowsInWinterUnlessChosenOtherwise() {
        assertTrue(snowing(SNOW_AUTO, at(12, 1, 0)))
        assertTrue(snowing(SNOW_AUTO, at(2, 28, 23)))
        assertFalse(snowing(SNOW_AUTO, at(3, 1, 0)))
        assertFalse(snowing(SNOW_AUTO, at(11, 30, 23)))
        assertTrue(snowing(SNOW_ALWAYS, at(7, 1, 12)))
        assertFalse(snowing(SNOW_OFF, at(1, 15, 12)))
    }

    @Test fun snowFallsTowardsTheLowerSide() {
        assertEquals(0f, tiltDegrees(0f, 9.8f), 0.01f)
        assertTrue(tiltDegrees(-4f, 9f) > 0f)   // right side down
        assertTrue(tiltDegrees(4f, 9f) < 0f)
        assertEquals(0f, tiltDegrees(1f, 1f), 0.01f)   // lying flat
    }
}
