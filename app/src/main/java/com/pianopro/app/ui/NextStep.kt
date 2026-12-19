package com.pianopro.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
    val next = remember(pieceId, itemId) { runCatching { LessonNav.next(itemId, pieceId) }.getOrNull() } ?: return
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
            is LessonNav.Next.PieceInItem -> vm.go(Screen.PieceS(next.piece.id, next.item.id))
            is LessonNav.Next.NextItem -> vm.go(next.item.options.singleOrNull()?.let { Screen.PieceS(it.id, next.item.id) } ?: Screen.ItemS(next.item.id))
            is LessonNav.Next.NextLesson -> { vm.back(); vm.go(lessonScreen(next.step)) }
            is LessonNav.Next.BackToLesson -> {}
        }
    }
}
