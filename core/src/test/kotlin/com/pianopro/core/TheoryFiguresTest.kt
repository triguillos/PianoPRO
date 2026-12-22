package com.pianopro.core

import com.pianopro.core.curriculum.TheoryFigures
import com.pianopro.core.curriculum.UnitCourses
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class TheoryFiguresTest {
    @Test
    fun cadaDibujoTieneSuPng() {
        val dir = listOf(File("../app/src/main/assets/teoria"), File("app/src/main/assets/teoria")).firstOrNull { it.isDirectory } ?: return
        for (id in TheoryFigures.all.keys) assertTrue(File(dir, "$id.png").isFile, "Falta assets/teoria/$id.png")
    }

    @Test
    fun lasClavesDeLaTeoriaLlevanDibujo() {
        val sections = UnitCourses.all.flatMap { c -> c.units.flatMap { u -> u.lesson.sections } }
        val withFig = sections.count { TheoryFigures.forSection(it.title, it.text).isNotEmpty() }
        println("Apartados con dibujo: $withFig de ${sections.size}")
        assertTrue(withFig >= 60, "Solo $withFig apartados con dibujo")
        // Los ejemplos de Javier: plicas y silencios
        val figuras = sections.first { it.title == "Figuras y silencios" }
        val ids = TheoryFigures.forSection(figuras.title, figuras.text).map { it.id }
        assertTrue("partes-nota" in ids && "silencios" in ids, ids.toString())
    }

    @Test
    fun noSeRepiteEnUnaClase() {
        for (c in UnitCourses.all) for (u in c.units) {
            val ids = TheoryFigures.forLesson(u.lesson).flatten().map { it.id }
            assertTrue(ids.size == ids.toSet().size, "${u.id}: $ids")
        }
    }
}
