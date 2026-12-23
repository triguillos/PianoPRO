package com.pianopro.core.away

import com.pianopro.core.curriculum.ModernCourse
import com.pianopro.core.curriculum.UnitCourses

/**
 * En qué unidad se enseña lo que pregunta cada cuestión de [TheoryBank]: hasta entonces no sale en «Sin piano».
 * La Escuela va seguida, de Iniciación a 6.º de Enseñanzas Profesionales; «Piano moderno» lleva su propio orden.
 * Lo que un curso no explica en ninguna clase no se pregunta en él, salvo unos pocos signos y palabras de las partituras
 * que ninguna clase explica: esos esperan al examen final de un curso en el que ya se han encontrado.
 */
object TheoryLessons {
    /** Todas las unidades de la Escuela, en el orden en que se estudian. */
    val school: List<String> by lazy { UnitCourses.all.filter { it.id != ModernCourse.ID }.flatMap { c -> c.units.map { it.id } } }
    val modern: List<String> by lazy { UnitCourses.course(ModernCourse.ID)!!.units.map { it.id } }

    private val SCHOOL: Map<String, String> = parse("""
        esc-p11: fig-dura-w fig-dura-h fig-dura-q fig-nombre-w fig-nombre-h fig-nombre-q cuantas-hw cuantas-qh plica-que pulso-que
        esc-p11: do-teclado re-teclado mi-teclado fa-teclado sol-teclado la-teclado si-teclado negras-grupos agudo-derecha dedo-1 dedo-3 dedo-5 pulgar-do
        esc-p12: clave-sol clave-sol-linea pentagrama mas-aguda do-central leer-grado barra doble-barra compas-arriba compas-fuerte pulso-3 pulso-4 falta-1 falta-2 falta-3
        esc-p13: clave-fa clave-fa-linea mas-grave izquierda-do izquierda-sube
        esc-p14: mano-izq-clave en-vertical
        esc-p15: fig-dura-h. cuantas-qh. falta-5 falta-6 que-compas-1 que-compas-2 que-compas-3 que-compas-4 compas-abajo vals dos-cuatro din-p din-mp din-mf din-f matiz-dura
        esc-p16: melodia-bajo
        esc-p21: sil-w sil-h sil-q silencio-que falta-4 que-compas-8
        esc-p22: stacc punto-lado legato lig-expresion
        esc-p23: pulgar-sol
        esc-p24: int-2 int-3 int-4 int-5 int-linea int-armonico
        esc-p25: fig-dura-e fig-nombre-e sil-e cuantas-e cuantas-eh corchete-barra lig-prol falta-7 falta-8 que-compas-5 que-compas-7
        esc-p31: sostenido bemol becuadro alt-duracion negra-fa int-semitono tono
        esc-p32: paso-pulgar
        esc-p33: escala-mayor escala-sol escala-fa negra-si arm-0 arm-1 arm--1 arm-para-que
        esc-p34: acorde-do acorde-sol acorde-fa mayor-menor grados-ppales grado-v acorde-reposo
        esc-p35: fig-dura-q. falta-9 falta-10 falta-11 que-compas-6 anacrusa
        esc-p36: acorde-lam sensible relativa-do arm-m0
        esc-p39: plica-baja plica-sube plica-mal-1 plica-mal-2 plica-significado
        esc1-p12: acento dos-dos
        esc1-p13: arpegio-que
        esc1-p14: din-pp din-ff cresc dim arm-m1
        esc1-p21: seis-ocho minueto
        esc1-p22: menor-melodica
        esc1-p23: arm-2 arm-orden-s
        esc1-p24: vals-izquierda
        esc1-p31: arm-m-1
        esc1-p32: fig-dura-s fig-nombre-s cuantas-s falta-12
        esc1-p33: alberti-orden v-de-sol
        esc1-p34: forma-binaria forma-rondo
        esc1-p39: sil-s calderon allegro adagio ritardando da-capo
        esc2-p12: acorde-dis
        esc2-p13: sincopa arm-3
        esc2-p14: forma-sonata
        esc2-p21: arm-m2
        esc2-p22: arm--2 arm-orden-b
        esc2-p23: seis-ocho-pulso
        esc2-p24: arm-m-2
        esc2-p31: pedal
        esc2-p32: doce-semitonos enarm-1 enarm-2 int-6 int-7 int-8 int-3M int-3m int-5J
        esc2-p33: arm--3
        esc2-p34: acorde-aum
        esc2-p39: tenuto ottava
        esc3-p11: arm-4
        esc3-p12: septima-dom int-tritono
        esc3-p13: arm-m-3
        esc3-p14: trino mordente
        esc3-p21: arm-m3
        esc3-p22: arm--4
        esc3-p31: rubato
        esc3-p33: arm-m-4
        esc4-p23: inversion-1 inversion-2
        esc4-p39: cad-plagal cad-rota
        ep5-p13: arm-m4
    """)

    private val MODERN: Map<String, String> = parse("""
        pop-p11: do-teclado re-teclado mi-teclado fa-teclado sol-teclado la-teclado si-teclado negras-grupos agudo-derecha dedo-1 dedo-3 dedo-5 pulgar-do izquierda-do pulso-que acorde-do
        pop-p12: fig-dura-w fig-dura-h fig-dura-q fig-nombre-w fig-nombre-h fig-nombre-q cuantas-hw cuantas-qh plica-que sil-w sil-h sil-q silencio-que
        pop-p12: barra compas-arriba pulso-3 pulso-4 falta-1 falta-2 falta-3 falta-4
        pop-p13: acorde-sol cif-A cif-B cif-C cif-D cif-E cif-F cif-G
        pop-p14: acorde-fa grados-ppales grado-v acorde-reposo paso-pulgar
        pop-p15: acorde-lam relativa-do int-3M int-3m cif-m
        pop-p16: cif-inversion inversion-1 inversion-2
        pop-p21: cif-em cif-dm cif-minuscula
        pop-p22: cif-vuelta
        pop-p23: fig-dura-e fig-nombre-e cuantas-e cuantas-eh falta-7 falta-8
        pop-p25: negra-fa
        pop-p31: clave-sol clave-sol-linea pentagrama mas-aguda do-central leer-grado int-2 int-3 int-linea corchete-barra fig-dura-h. fig-dura-q. cuantas-qh. falta-9 falta-11
        pop-p32: clave-fa clave-fa-linea mas-grave mano-izq-clave en-vertical melodia-bajo
        pop-p33: cif-quinta
        pop-p34: sensible
        pop-p41: arpegio-que pedal
        pop-p42: sincopa
        pop-p43: negra-si mayor-menor cif-blues
        pop-p44: compas-abajo compas-fuerte vals vals-izquierda anacrusa falta-5 falta-6 falta-10 falta-12 cuantas-s fig-dura-s fig-nombre-s que-compas-2 que-compas-3 que-compas-6
        pop-p51: cif-7 septima-dom cif-sus4
        pop-p52: cif-251
        pop-p53: sostenido bemol arm-0 arm-1 arm--1 arm-2 arm-para-que escala-sol escala-fa v-de-sol
        pop-p55: cif-pentatonica
    """)

    private fun parse(text: String): Map<String, String> = text.trim().lines().flatMap { l ->
        val (unit, ids) = l.trim().split(": ")
        ids.split(' ').map { it to unit }
    }.let { pairs -> require(pairs.size == pairs.map { it.first }.toSet().size) { "pregunta en dos unidades" }; pairs.toMap() }

    private val schoolAt by lazy { SCHOOL.mapValues { (id, u) -> school.indexOf(u).also { require(it >= 0) { "$id: $u" } } } }
    private val modernAt by lazy { MODERN.mapValues { (id, u) -> modern.indexOf(u).also { require(it >= 0) { "$id: $u" } } } }

    /** Todas las preguntas que tienen unidad. */
    val ids: Set<String> get() = SCHOOL.keys + MODERN.keys

    /** Posición, en el orden del curso, de la unidad que enseña la pregunta [id]; null si ese curso no la enseña. */
    fun at(id: String, isModern: Boolean): Int? = (if (isModern) modernAt else schoolAt)[id]
}
