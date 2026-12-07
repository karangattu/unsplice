package com.unsplice

import org.junit.Assert.assertEquals
import org.junit.Test

class MotionTest {

    @Test
    fun triggersRightWhenAllowedAndPastThreshold() {
        assertEquals(SwipeDirection.Right, swipeDirectionAt(161f, 160f, allowRight = true, allowLeft = true))
    }

    @Test
    fun triggersLeftWhenAllowedAndPastNegativeThreshold() {
        assertEquals(SwipeDirection.Left, swipeDirectionAt(-161f, 160f, allowRight = true, allowLeft = true))
    }

    @Test
    fun returnsNoneWithinOrAtExactThreshold() {
        assertEquals(SwipeDirection.None, swipeDirectionAt(160f, 160f, allowRight = true, allowLeft = true))
        assertEquals(SwipeDirection.None, swipeDirectionAt(-160f, 160f, allowRight = true, allowLeft = true))
        assertEquals(SwipeDirection.None, swipeDirectionAt(0f, 160f, allowRight = true, allowLeft = true))
    }

    @Test
    fun ignoresDisallowedDirections() {
        assertEquals(SwipeDirection.None, swipeDirectionAt(200f, 160f, allowRight = false, allowLeft = true))
        assertEquals(SwipeDirection.None, swipeDirectionAt(-200f, 160f, allowRight = true, allowLeft = false))
    }
}
