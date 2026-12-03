package com.nanzhufeng.ai.ui

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationDrawerGlassTest {
    @Test
    fun `glass follows the drawer through both compact and expanded window anchors`() {
        for (width in listOf(394f, 814f)) {
            assertEquals(0f, conversationDrawerFraction(-width, width, false), 0f)
            assertEquals(0.5f, conversationDrawerFraction(-width / 2f, width, false), 0f)
            assertEquals(1f, conversationDrawerFraction(0f, width, true), 0f)
        }
    }

    @Test
    fun `glass stays in bounds when the window anchor is missing or is updated`() {
        assertEquals(0f, conversationDrawerFraction(Float.NaN, 394f, false), 0f)
        assertEquals(1f, conversationDrawerFraction(Float.NaN, 394f, true), 0f)
        assertEquals(1f, conversationDrawerFraction(0f, 0f, true), 0f)
        assertEquals(0f, conversationDrawerFraction(-814f, 394f, false), 0f)
        assertEquals(1f, conversationDrawerFraction(8f, 394f, false), 0f)
    }

    @Test
    fun `incoming drawer starts unfocused and comes into focus early`() {
        assertEquals(1f, drawerForegroundBlur(0f), 0f)
        assertTrue(drawerForegroundBlur(0.05f) > 0.7f)
        assertTrue(drawerForegroundBlur(0.28f) < 0.1f)
        assertEquals(0f, drawerForegroundBlur(0.48f), 0f)
        assertEquals(0f, drawerForegroundBlur(1f), 0f)
    }

    @Test
    fun `backdrop loses focus continuously with the opening edge leading`() {
        for (position in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            assertEquals(0f, drawerBackdropBlur(0f, position), 0f)
            assertEquals(1f, drawerBackdropBlur(1f, position), 0f)
            var previous = 0f
            for (step in 1..100) {
                val value = drawerBackdropBlur(step / 100f, position)
                assertTrue(value >= previous)
                assertTrue(value - previous < 0.05f)
                previous = value
            }
        }
        for (progress in listOf(0.2f, 0.4f, 0.6f, 0.8f)) {
            assertTrue(drawerBackdropBlur(progress, 0.25f) > drawerBackdropBlur(progress, 0.75f))
            val beforeEdge = drawerBackdropBlur(progress, progress - 0.001f)
            val afterEdge = drawerBackdropBlur(progress, progress + 0.001f)
            assertTrue(abs(beforeEdge - afterEdge) < 0.01f)
        }
    }
}
