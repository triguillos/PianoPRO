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
    if (itemId == MainViewModel.FUN_ITEM) return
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

object NextStep {
    /** Pantalla de una lección: la unidad (cursos por unidades) o la lección/trimestre. */
    fun lessonScreen(step: Step): Screen = if (LessonNav.isUnit(step)) Screen.UnitS(step.id) else Screen.StepS(step.id)

    private fun isExercise(s: Screen) = s is Screen.PieceS || s is Screen.ItemS || s is Screen.EvaluateS || s is Screen.ResultS || s is Screen.PracticeS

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
