package com.pianopro.core

import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.tour.TourSpot
import com.pianopro.core.tour.WelcomeTour
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * El recorrido de bienvenida no puede señalar ni nombrar algo que ya no existe. Se comprueba contra el código de las pantallas.
 * Si falla al cambiar un módulo: corrige su pieza en WelcomeTour.kt.
 */
class WelcomeTourTest {
    private val ui = File("../app/src/main/java/com/pianopro/app/ui")
    /** Pantallas de la app, sin comentarios y sin la Ayuda ni sus novedades antiguas (que nombran cosas de otras versiones). */
    private val sources: Map<String, String> = ui.walk().filter { it.extension == "kt" && it.name != "HelpScreen.kt" && it.name != "WelcomeTourPanel.kt" }
        .associate { it.name to it.readText().replace(Regex("(?m)^\\s*(//|\\*|/\\*).*$"), "") }
    private val home = sources.getValue("ProgramScreens.kt").substringAfter("fun HomeScreen(").substringBefore("\n@Composable")

    @Test fun cadaPiezaSeñalaAlgoQueEstaEnInicio() {
        for (p in WelcomeTour.pieces)
            assertTrue(Regex("TourSpot\\.${p.spot}\\b").containsMatchIn(home), "«${p.title}» señala ${p.spot}, que ya no está marcado en Inicio")
        // «Sin piano» cambia de sitio según haya piano o no: la marca tiene que estar en los dos
        for (l in home.lines().filter { "AwayHomeCard(" in it }) assertTrue("TourSpot.SIN_PIANO" in l, "Falta la marca del recorrido en: ${l.trim()}")
        assertEquals(TourSpot.entries.toSet(), WelcomeTour.pieces.map { it.spot }.toSet(), "Cada sitio marcado tiene su pieza")
        assertEquals(WelcomeTour.pieces.size, WelcomeTour.pieces.distinctBy { it.spot }.size, "Una pieza por módulo")
    }

    @Test fun losNombresQueCitaExistenEnLaApp() {
        val all = sources.values.joinToString("\n")
        for (p in WelcomeTour.pieces) for (n in WelcomeTour.names(p.text))
            assertTrue(Regex("\"\\s*" + Regex.escape(n) + "\\b").containsMatchIn(all), "La pieza «${p.title}» nombra «$n», que ya no sale en ninguna pantalla")
    }

    @Test fun loNuevoDeInicioSeDecide() {
        val tiles = Regex("Tile\\(\"[^\"]*\", (?:\"([^\"]+)\"|com\\.pianopro\\.app\\.ui\\.Recitals\\.(MANY))").findAll(home)
            .map { it.groupValues[1].ifEmpty { "Recitales" } }.toSet()
        assertEquals(Regex("\\bTile\\(").findAll(home).count(), tiles.size, "Hay baldosas de Inicio que esta prueba no sabe leer")
        val told = WelcomeTour.pieces.flatMap { WelcomeTour.names(it.text) }.toSet()
        assertEquals(emptySet(), tiles - told - WelcomeTour.leftOut, "Novedad en Inicio: cuéntala en una pieza del recorrido o apúntala en leftOut")
        assertEquals(emptySet(), WelcomeTour.leftOut - tiles, "leftOut nombra algo que ya no está en Inicio")
    }

    @Test fun elFinalAbreCursosQueExisten() {
        for (s in WelcomeTour.starts) s.courseId?.let { id ->
            val c = assertNotNull(UnitCourses.course(id), "«${s.label}» abre el curso $id, que no existe")
            val name = s.detail.substringBefore(":")
            assertTrue(name in c.title, "«${s.label}» lo llama «$name» y el curso es «${c.title}»")
        }
    }

    @Test fun esCorto() {
        assertTrue(WelcomeTour.pieces.size <= 7, "Demasiadas piezas para un recorrido corto")
        for (p in WelcomeTour.pieces) assertTrue(p.text.length <= 160, "«${p.title}» es demasiado largo (${p.text.length})")
    }
}
