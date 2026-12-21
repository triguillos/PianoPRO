package com.pianopro.core

import com.pianopro.core.practice.AutoLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AutoLevelTest {
    @Test fun followsThePlayer() {
        val a = AutoLevel()
        repeat(20) { a.onPlayed(100) }
        // El acompañamiento de Martinillo (62 en la partitura) sube hasta cerca de tu fuerza
        val v = a.velocityFor(62, AutoLevel.reference(listOf(62, 62, 62)), 0.9)
        assertTrue(v in 85..95, "v=$v")
    }

    @Test fun softPlayingSoftAccompaniment() {
        val a = AutoLevel()
        repeat(20) { a.onPlayed(40) }
        assertTrue(a.velocityFor(62, 62.0, 0.9) in 33..40)
    }

    @Test fun keepsInnerDynamics() {
        val a = AutoLevel(80.0)
        val ref = AutoLevel.reference(listOf(62, 56, 56, 62, 62))
        assertTrue(a.velocityFor(56, ref, 1.0) < a.velocityFor(62, ref, 1.0))
    }

    @Test fun oneAccentBarelyMovesIt() {
        val a = AutoLevel()
        repeat(20) { a.onPlayed(70) }
        val before = a.player
        a.onPlayed(127)
        assertTrue(a.player - before < 10)
    }

    @Test fun neverSilent() {
        val a = AutoLevel()
        repeat(30) { a.onPlayed(1) }
        assertTrue(a.velocityFor(62, 62.0, 0.5) >= AutoLevel.MIN_OUT)
    }

    @Test fun louderThanThePlayerWithoutPassingTheMaximum() {
        val a = AutoLevel()
        repeat(30) { a.onPlayed(80) }
        assertTrue(a.velocityFor(62, 62.0, 1.15) in 90..94)
        repeat(30) { a.onPlayed(120) }
        assertEquals(127, a.velocityFor(62, 62.0, 1.6))
    }

    @Test fun median() { assertEquals(62.0, AutoLevel.reference(listOf(56, 62, 62, 90))) }
}
