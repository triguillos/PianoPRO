package com.pianopro.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.core.curriculum.LessonNav
import com.pianopro.core.curriculum.Step

/**
 * Botón «Al siguiente» de una pieza o ejercicio de una lección (unidad, lección de método o trimestre).
 * Sale siempre, se haya superado o no, y navega dejando la lección detrás: «Atrás» desde lo siguiente vuelve a la lección.
 * [primary] = botón relleno (pantalla de resultado); si no, contorneado.
 */
@Composable
fun NextStepButton(vm: MainViewModel, pieceId: String, itemId: String, primary: Boolean = true) {
    // Dentro de la sesión de hoy manda su lista; en la prueba de nivel, la prueba
    val session = NextStep.sessionCourse(vm)
    if (session != null) { SessionNextButton(vm, session, pieceId, itemId, primary); return }
    if (NextStep.placementCourse(vm, pieceId, itemId) != null || itemId == MainViewModel.FUN_ITEM) return
    vm.store.data.collectAsStateWithLifecycle().value
    val next = remember(pieceId, itemId) { runCatching { LessonNav.next(itemId, pieceId) }.getOrNull() } ?: return
    // Si lo siguiente está bloqueado (hay que superar esta pieza antes), el botón lo dice y no deja pasar
    val lock = NextStep.target(next)?.let { vm.lockOf(it) }
    if (lock != null) {
        OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Lock, null); Text(" " + if (lock.item?.id == itemId) "Para pasar al siguiente, supera antes esta pieza" else lock.reason, maxLines = 3)
        }
        return
    }
    val onClick = { NextStep.go(vm, itemId, next) }
    if (primary) Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(next.label) }
    else OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(next.label) }
}

/** «Al siguiente» cuando se ha entrado desde «Sesión de hoy»: lo que toca según su lista y, si ya está todo, volver a ella. */
@Composable
private fun SessionNextButton(vm: MainViewModel, courseId: String, pieceId: String, itemId: String, primary: Boolean) {
    val user = vm.store.data.collectAsStateWithLifecycle().value.currentUser ?: return
    val course = com.pianopro.core.curriculum.UnitCourses.course(courseId) ?: return
    val tasks = com.pianopro.app.ui.screens.sessionOf(vm, user, course) ?: return
    val now = com.pianopro.core.progress.SessionPlanner.current(tasks)
    // Sigue tocando esto mismo: primero hay que superarlo (o, si es un repaso, evaluarlo una vez)
    if (now != null && now.itemId == itemId && (now.pieceId == null || now.pieceId == pieceId)) {
        OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Lock, null); Text(if (now.must) " Para seguir con la sesión, evalúala una vez" else " Para pasar al siguiente, supera antes esta pieza", maxLines = 3)
        }
        return
    }
    val label = now?.let { "Al siguiente de hoy: ${it.title}" } ?: "Volver a la sesión de hoy"
    val onClick = {
        while (vm.current != Screen.SessionS(courseId)) if (!vm.back()) break
        if (now != null) com.pianopro.app.ui.screens.openTask(vm, now)
    }
    if (primary) Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(label, maxLines = 2) }
    else OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(label, maxLines = 2) }
}

object NextStep {
    /** Curso de la sesión de hoy desde la que se ha llegado aquí (null si se ha entrado por el curso o por otro sitio). */
    fun sessionCourse(vm: MainViewModel): String? {
        val at = vm.stack.indexOfLast { it is Screen.SessionS }
        return if (at < 0 || vm.stack.drop(at).any { it is Screen.UnitCourseS || it is Screen.PlacementS }) null else (vm.stack[at] as Screen.SessionS).courseId
    }

    /** Curso cuya prueba de nivel se está haciendo con esta pieza (null si no es de la prueba). */
    fun placementCourse(vm: MainViewModel, pieceId: String, itemId: String): String? {
        if (itemId != MainViewModel.FUN_ITEM) return null
        val user = vm.store.currentUser ?: return null
        // La pieza que se abrió desde la prueba lo sigue siendo después de evaluarla, aunque la prueba ya pida otra
        val at = vm.stack.indexOfLast { it is Screen.PlacementS }
        val opened = vm.stack.getOrNull(at + 1) as? Screen.PieceS
        if (at >= 0 && opened?.pieceId == pieceId) return (vm.stack[at] as Screen.PlacementS).courseId.takeIf { it in user.placement }
        return com.pianopro.core.progress.Placement.courseAsking(user, pieceId)
    }

    /** Vuelve a la prueba de nivel, que ya propone la obra siguiente o da el resultado. */
    fun backToPlacement(vm: MainViewModel, courseId: String) {
        val screen = Screen.PlacementS(courseId)
        if (screen in vm.stack) while (vm.current != screen) { if (!vm.back()) break }
        else { while (vm.stack.size > 1 && isExercise(vm.current)) if (!vm.back()) break; vm.go(screen) }
    }

    /** Pantalla de una lección: la unidad (cursos por unidades) o la lección/trimestre. */
    fun lessonScreen(step: Step): Screen = if (LessonNav.isUnit(step)) Screen.UnitS(step.id) else Screen.StepS(step.id)

    private fun isExercise(s: Screen) = s is Screen.PieceS || s is Screen.ItemS || s is Screen.EvaluateS || s is Screen.ResultS || s is Screen.PracticeS || s is Screen.SightTutorS

    /**
     * Va a lo siguiente: quita de la pila las pantallas de la pieza actual, deja (o pone) la lección y abre lo que sigue encima.
     * Así «Atrás» lleva siempre a la lección y no a la pantalla principal.
     */
    fun go(vm: MainViewModel, itemId: String, next: LessonNav.Next) {
        val step = LessonNav.stepOfItem(itemId) ?: return
        val lesson = lessonScreen(step)
        val at = vm.stack.indexOfLast { it == lesson }
        if (at >= 0) {
            while (vm.stack.size > at + 1) if (!vm.back()) break
        } else {
            while (vm.stack.size > 1 && isExercise(vm.current)) if (!vm.back()) break
            vm.go(lesson)
        }
        when (next) {
            is LessonNav.Next.NextLesson -> { vm.back(); vm.go(lessonScreen(next.step)) }
            is LessonNav.Next.BackToLesson -> {}
            else -> target(next)?.let { vm.go(it) }
        }
    }

    /**
     * Pantalla que abre «Al siguiente»: la pieza (si el elemento tiene una, o en una canción por escalones el primer escalón,
     * igual que la sesión de hoy), la pantalla de elección si hay que elegir, o la lección siguiente.
     */
    fun target(next: LessonNav.Next): Screen? = when (next) {
        is LessonNav.Next.PieceInItem -> Screen.PieceS(next.piece.id, next.item.id)
        is LessonNav.Next.NextItem -> (next.item.options.singleOrNull() ?: next.item.options.firstOrNull()?.takeIf { com.pianopro.core.progress.Lessons.sequential(next.item) })
            ?.let { Screen.PieceS(it.id, next.item.id) } ?: Screen.ItemS(next.item.id)
        is LessonNav.Next.NextLesson -> lessonScreen(next.step)
        is LessonNav.Next.BackToLesson -> null
    }
}

/** Ventana de «¡Unidad 1.4 completada!» o «¡Lección de hoy terminada!»: qué hacer ahora. */
@Composable
fun DayEndDialog(vm: MainViewModel) {
    // En mitad de un recital no se interrumpe: sale al terminar
    if (vm.current is Screen.StageS) return
    val d = vm.dayEnd ?: return
    val bold = androidx.compose.ui.text.font.FontWeight.Bold
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { vm.dayEnd = null },
        title = { Text(d.title) },
        text = {
            androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                d.lines.forEach { Text(it) }
                if (d.left.isEmpty()) d.nextLabel?.let { Text("Lo siguiente: $it", fontWeight = bold) }
            }
        },
        confirmButton = {
            androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                val repeat = d.advice?.repeat
                if (repeat != null) Button(onClick = { vm.repeatAdvised() }) { Text("Repetir «${d.advice?.repeatTitle}»", maxLines = 2) }
                val label = if (d.left.isNotEmpty()) "Seguir con lo de hoy" else if (d.next != null) "Seguir avanzando" else null
                if (label != null) {
                    if (repeat == null) Button(onClick = { vm.keepGoing() }) { Text(label) }
                    else OutlinedButton(onClick = { vm.keepGoing() }) { Text(label) }
                }
                androidx.compose.material3.TextButton(onClick = { vm.endForToday() }) { Text("Terminar por hoy") }
            }
        },
    )
}
