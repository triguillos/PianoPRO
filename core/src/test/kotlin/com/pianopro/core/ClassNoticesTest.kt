package com.pianopro.core

import com.pianopro.core.teaching.ClassNotices
import com.pianopro.core.teaching.ClassNotices.Read
import com.pianopro.core.teaching.ClassNotices.Shown
import com.pianopro.core.teaching.ClassNotices.State
import com.pianopro.core.teaching.ClassNotices.Task
import kotlin.test.Test
import kotlin.test.assertEquals

/** Qué avisos de clase se retiran solos y, sobre todo, cuáles no. */
class ClassNoticesTest {
    private fun shown(vararg tags: String, account: String? = "yo", at: Long = 100) = tags.map { Shown(it, at, account) }
    private fun <T> read(v: T, at: Long = 200) = Read(at, v)
    private fun stale(shown: List<Shown>, s: State) = ClassNotices.stale("yo", shown, s)
    private val friends = read(mapOf("profe" to "friends", "alumna" to "friends"))
    private val two = shown("deberes:a", "deberes:b")

    @Test fun `al quitar unos deberes se va su aviso y se queda el otro`() {
        assertEquals(listOf("deberes:a"), stale(two, State(friends, homework = read(mapOf("b" to Task("profe", false))))))
    }

    @Test fun `los deberes hechos tambien se van`() {
        assertEquals(listOf("deberes:b"), stale(two, State(friends, homework = read(mapOf("a" to Task("profe", false), "b" to Task("profe", true))))))
    }

    @Test fun `sin deberes en el servidor no queda ninguno`() {
        assertEquals(listOf("deberes:a", "deberes:b"), stale(two, State(friends, homework = read(emptyMap()))))
    }

    @Test fun `peticion pendiente se queda, retirada o contestada se va`() {
        val n = shown("clase-pide:profe")
        assertEquals(emptyList(), stale(n, State(friends, teachers = read(mapOf("profe" to "asked")))))
        assertEquals(listOf("clase-pide:profe"), stale(n, State(friends, teachers = read(emptyMap()))))
        assertEquals(listOf("clase-pide:profe"), stale(n, State(friends, teachers = read(mapOf("profe" to "active")))))
        // Un dato que no se entiende no es una respuesta
        assertEquals(emptyList(), stale(n, State(friends, teachers = read(mapOf("profe" to "")))))
    }

    @Test fun `el aviso del profesor se va si el alumno le quita el permiso`() {
        val n = shown("clase-permite:alumna")
        assertEquals(emptyList(), stale(n, State(friends, students = mapOf("alumna" to read("active")))))
        assertEquals(listOf("clase-permite:alumna"), stale(n, State(friends, students = mapOf("alumna" to read(null)))))
        assertEquals(listOf("clase-permite:alumna"), stale(n, State(friends, students = mapOf("alumna" to read("asked")))))
        // Se sabe de otro alumno, no de ella
        assertEquals(emptyList(), stale(n, State(friends, students = mapOf("otro" to read(null)))))
    }

    @Test fun `el aviso de un ejercicio aplazado se va con la clase`() {
        val n = shown("aplazado:alumna:x1")
        assertEquals(emptyList(), stale(n, State(friends, students = mapOf("alumna" to read("active")))))
        assertEquals(listOf("aplazado:alumna:x1"), stale(n, State(friends, students = mapOf("alumna" to read(null)))))
        assertEquals(emptyList(), stale(n, State(friends, students = mapOf("otro" to read(null)))))
    }

    @Test fun `al dejar de ser amigos se van los avisos de esa persona`() {
        val n = shown("deberes:a", "deberes:b", "clase-pide:profe", "clase-permite:alumna")
        val s = State(read(mapOf("otro" to "friends", "alumna" to "friends")), teachers = read(mapOf("profe" to "asked")),
            homework = read(mapOf("a" to Task("profe", false), "b" to Task("otro", false))), students = mapOf("alumna" to read("active")))
        assertEquals(listOf("deberes:a", "clase-pide:profe"), stale(n, s))
    }

    @Test fun `si no se ha podido leer no se retira nada`() {
        val n = shown("deberes:a", "clase-pide:profe", "clase-permite:alumna")
        assertEquals(emptyList(), stale(n, State()))
        assertEquals(emptyList(), stale(n, State(friends)))
        // Sin la lista de amigos, los deberes que siguen ahí se quedan
        assertEquals(emptyList(), stale(n, State(homework = read(mapOf("a" to Task("profe", false))))))
    }

    @Test fun `lo leido antes de salir el aviso no lo retira`() {
        assertEquals(emptyList(), stale(shown("deberes:nuevo", at = 300), State(friends, homework = read(emptyMap(), at = 200))))
    }

    @Test fun `no toca otras cuentas ni otras partes de la app`() {
        val empty = State(read(emptyMap()), read(emptyMap()), read(emptyMap()), mapOf("x" to read(null)))
        assertEquals(emptyList(), stale(shown("deberes:a", "clase-pide:x", account = "otra") + shown("deberes:a", account = null), empty))
        assertEquals(emptyList(), stale(shown("cancion:a", "playlist:a", "solicitud:x", "aceptada:x", "invitacion:a", "resumen", ""), empty))
    }
}
