package com.pianopro.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.LessonNav
import com.pianopro.core.curriculum.Step
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.Optionals

/**
 * Botón «Al siguiente» de una pieza o ejercicio de una lección (unidad, lección de método o trimestre).
 * Sale siempre, se haya superado o no, y navega dejando la lección detrás: «Atrás» desde lo siguiente vuelve a la lección.
 * [primary] = botón relleno (pantalla de resultado); si no, contorneado.
 */
@Composable
fun NextStepButton(vm: MainViewModel, pieceId: String, itemId: String, primary: Boolean = true) {
    NextStep.reviewStep(vm)?.let { ReviewNextButton(vm, it, pieceId, primary); return }
    // Dentro de la sesión de hoy manda su lista; en la prueba de nivel, la prueba
    val data = vm.store.data.collectAsStateWithLifecycle().value
    // Un opcional de una lección ya terminada sigue con los demás opcionales, también dentro de la sesión de hoy
    val owner = if (itemId == MainViewModel.FUN_ITEM) NextStep.yourSongItem(vm) ?: itemId else itemId
    val step = remember(owner) { LessonNav.stepOfItem(owner) }
    val item = step?.items?.firstOrNull { it.id == owner }
    val opt = data.currentUser?.let { u -> remember(u) { Optionals(u) } }
    if (step != null && item != null && opt != null && opt.walking(item, step) && !NextStep.inReview(vm, pieceId)) {
        val after = remember(opt, owner) { opt.after(item, step) }
        if (after != null) { NextAction("Al siguiente opcional: ${after.title}", primary) { NextStep.openOptional(vm, step, after) }; return }
        // Era el último: a la lección siguiente (o, en la sesión de hoy, a lo que toque)
        if (NextStep.sessionCourse(vm) == null) {
            val next = remember(owner) { LessonNav.nextLesson(step) }?.let { LessonNav.Next.NextLesson(it, LessonNav.isUnit(it)) } ?: LessonNav.Next.BackToLesson(step, LessonNav.isUnit(step))
            NextAction(next.label, primary) { NextStep.leaveLesson(vm); vm.go(NextStep.lessonScreen((next as? LessonNav.Next.NextLesson)?.step ?: step)) }
            return
        }
    }
    val session = NextStep.sessionCourse(vm)
    if (session != null) { SessionNextButton(vm, session, pieceId, itemId, primary); return }
    if (NextStep.placementCourse(vm, pieceId, itemId) != null || itemId == MainViewModel.FUN_ITEM) return
    val next = remember(pieceId, itemId) { runCatching { LessonNav.next(itemId, pieceId) }.getOrNull() } ?: return
    // Si lo siguiente está bloqueado (hay que superar esta pieza antes), el botón lo dice y no deja pasar
    val lock = NextStep.target(next)?.let { vm.lockOf(it) }
    if (lock != null) {
        OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Lock, null); Text(" " + if (lock.item?.id == itemId) "Para pasar al siguiente, supera antes esta pieza" else lock.reason, maxLines = 3)
        }
        return
    }
    // Lo obligatorio ya está: antes de dejar la lección se pregunta por sus opcionales (la primera vista es uno de ellos)
    val leaving = when (next) {
        is LessonNav.Next.PieceInItem -> false
        is LessonNav.Next.NextItem -> next.item.optional
        else -> true
    }
    val offer = if (leaving && item?.optional == false && step != null && opt != null) remember(opt, owner) { opt.toOffer(step) } else emptyList()
    if (offer.isNotEmpty()) {
        val lesson = remember(owner) { LessonNav.nextLesson(step!!) }
        val label = lesson?.let { LessonNav.Next.NextLesson(it, LessonNav.isUnit(it)) } ?: LessonNav.Next.BackToLesson(step!!, LessonNav.isUnit(step))
        NextOrOptionals(vm, step!!, offer, label.label, primary) { NextStep.go(vm, owner, label) }
        return
    }
    NextAction(next.label, primary) { NextStep.go(vm, itemId, next) }
}

@Composable
private fun NextAction(label: String, primary: Boolean, onClick: () -> Unit) {
    if (primary) Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(label, maxLines = 2) }
    else OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(label, maxLines = 2) }
}

/** «Al siguiente» cuando toca pasar de lección y quedan opcionales: primero pregunta si se quieren hacer. */
@Composable
private fun NextOrOptionals(vm: MainViewModel, step: Step, offer: List<Item>, label: String, primary: Boolean, onNext: () -> Unit) {
    var asking by rememberSaveable(step.id) { mutableStateOf(false) }
    NextAction(label, primary) { asking = true }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Antes de seguir") },
        text = { OptionalsQuestion(step, offer) },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                Button(onClick = { asking = false; NextStep.openOptional(vm, step, offer.first()) }) { Text(YES_OPTIONALS) }
                OutlinedButton(onClick = { asking = false; onNext() }) { Text(if (LessonNav.nextLesson(step) != null) NO_OPTIONALS else "No, terminar aquí") }
            }
        },
    )
}

private const val YES_OPTIONALS = "Sí, realizar los opcionales"
private const val NO_OPTIONALS = "No, pasar a la siguiente lección"

/** La pregunta y la lista de lo que hay: «Te quedan 2 ejercicios opcionales…». */
@Composable
private fun OptionalsQuestion(step: Step, items: List<Item>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val one = items.size == 1
        val where = "${if (Lessons.article(step) == "el") "del" else "de la"} ${Lessons.label(step)}"
        Text(if (one) "Te queda un ejercicio opcional $where:" else "Te quedan ${items.size} ejercicios opcionales $where:")
        items.forEach { Text("• ${it.kind.etiqueta}: ${it.title}") }
        val it = if (one) "hacerlo" else "hacerlos"
        Text(if (LessonNav.nextLesson(step) != null) "¿Quieres $it antes de pasar a la siguiente lección?" else "¿Quieres $it ahora?", fontWeight = FontWeight.Bold)
    }
}

/** «Al siguiente» cuando se ha entrado desde «Sesión de hoy»: lo que toca según su lista y, si ya está todo, volver a ella. */
@Composable
private fun SessionNextButton(vm: MainViewModel, courseId: String, pieceId: String, itemId: String, primary: Boolean) {
    val user = vm.store.data.collectAsStateWithLifecycle().value.currentUser ?: return
    val course = com.pianopro.core.curriculum.UnitCourses.course(courseId) ?: return
    val tasks = com.pianopro.app.ui.screens.sessionOf(vm, user, course) ?: return
    val now = com.pianopro.core.progress.SessionPlanner.current(tasks, itemId)
    // Sigue tocando esto mismo: primero hay que superarlo (o, si es un repaso, evaluarlo una vez)
    if (now != null && now.itemId == itemId && (now.pieceId == null || now.pieceId == pieceId)) {
        OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Lock, null); Text(if (now.must || now.once) " Para seguir con la sesión, tócala entera una vez" else " Para pasar al siguiente, supera antes esta pieza", maxLines = 3)
        }
        return
    }
    // Con la lección recién terminada, antes de seguir con lo de hoy se pregunta por sus opcionales. En un repaso de otro día, no
    val step = LessonNav.stepOfItem(itemId)
    val offer = if (step == null || now?.stepId == step.id || now?.must == true || tasks.any { it.must && it.itemId == itemId } ||
        step.items.first { it.id == itemId }.optional) emptyList() else remember(user, itemId) { Optionals(user).toOffer(step) }
    val label = now?.let { "Al siguiente de hoy: ${it.title}" } ?: "Volver a la sesión de hoy"
    val onClick = {
        while (vm.current != Screen.SessionS(courseId)) if (!vm.back()) break
        if (now != null) com.pianopro.app.ui.screens.openTask(vm, now)
    }
    if (offer.isNotEmpty()) NextOrOptionals(vm, step!!, offer, label, primary) { onClick() }
    else NextAction(label, primary) { onClick() }
}

/** «Al siguiente» cuando se ha entrado desde la pantalla de un repaso: lo siguiente de la lista del día o, si ya está, volver a ella. */
@Composable
private fun ReviewNextButton(vm: MainViewModel, stepId: String, pieceId: String, primary: Boolean) {
    val user = vm.store.data.collectAsStateWithLifecycle().value.currentUser ?: return
    val day = remember(user, stepId) { com.pianopro.core.progress.Reviews.of(user, stepId)?.today(startOfToday()) }
    if (day?.lines?.any { it.piece.id == pieceId && !it.done } == true) {
        OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Lock, null); Text(" Para seguir con el repaso, tócala entera una vez", maxLines = 3)
        }
        return
    }
    val next = day?.next
    NextAction(next?.let { "Al siguiente del repaso: ${it.title}" } ?: "Volver al repaso", primary) {
        while (NextStep.reviewStep(vm) == stepId && !NextStep.isReview(vm.current)) if (!vm.back()) break
        if (next != null) vm.go(Screen.PieceS(next.piece.id, next.item.id))
    }
}

object NextStep {
    /** true si esa pieza es lo nuevo del repaso de hoy: aunque en su unidad sea opcional, aquí hay que evaluarla. */
    fun freshToday(vm: MainViewModel, itemId: String, pieceId: String): Boolean {
        val c = com.pianopro.core.curriculum.UnitCourses.courseOfItem(itemId) ?: return false
        val user = vm.store.currentUser ?: return false
        return com.pianopro.core.progress.Reviews.active(user, c, startOfToday())?.second?.lines?.any { it.pick.fresh && it.piece.id == pieceId } == true
    }

    internal fun isReview(s: Screen): Boolean = reviewOf(s) != null
    private fun reviewOf(s: Screen): String? = when (s) {
        is Screen.UnitS -> s.stepId
        is Screen.ItemS -> LessonNav.stepOfItem(s.itemId)?.id
        else -> null
    }?.takeIf { com.pianopro.core.curriculum.UnitCourses.unit(it)?.isReview == true }

    /** La unidad de repaso desde cuya pantalla se ha llegado aquí (null si se ha entrado por la sesión de hoy o por otro sitio). */
    fun reviewStep(vm: MainViewModel): String? {
        val at = vm.stack.indexOfLast { it is Screen.SessionS || it is Screen.UnitS || it is Screen.ItemS || it is Screen.UnitCourseS }
        return vm.stack.getOrNull(at)?.let { reviewOf(it) }
    }

    /** true si esa pieza es de lo que toca repasar hoy en el curso cuya sesión está abierta. */
    fun inReview(vm: MainViewModel, pieceId: String): Boolean {
        val c = sessionCourse(vm)?.let { com.pianopro.core.curriculum.UnitCourses.course(it) } ?: return false
        val user = vm.store.currentUser ?: return false
        return com.pianopro.core.progress.Reviews.active(user, c, startOfToday())?.second?.lines?.any { it.piece.id == pieceId } == true
    }

    /** El ejercicio «Tu canción» desde el que se ha abierto la canción que se está tocando (null si se ha abierto desde otro sitio). */
    fun yourSongItem(vm: MainViewModel): String? = vm.stack.filterIsInstance<Screen.PieceS>()
        .lastOrNull { it.itemId != MainViewModel.FUN_ITEM }?.itemId?.takeIf { id -> vm.item(id)?.kind == ItemKind.TU_CANCION }

    /** Quita de la pila todo lo que haya encima de Inicio, de la sesión de hoy o de la lista del curso o método. */
    fun leaveLesson(vm: MainViewModel) {
        while (vm.stack.size > 1 && vm.current.let { isExercise(it) || it is Screen.MySongS || it is Screen.UnitS || it is Screen.StepS }) if (!vm.back()) break
    }

    /** Abre un opcional de [step] con la lección debajo, para que «Atrás» vuelva a ella. Si se viene de la sesión de hoy, esta sigue detrás. */
    fun openOptional(vm: MainViewModel, step: Step, item: Item) {
        leaveLesson(vm)
        vm.go(lessonScreen(step))
        target(LessonNav.Next.NextItem(item))?.let { vm.go(it) }
    }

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
                val unit = d.unit
                if (unit != null && d.optionals.isNotEmpty()) OptionalsQuestion(unit, d.optionals)
                else if (d.left.isEmpty()) d.nextLabel?.let { Text("Lo siguiente: $it", fontWeight = bold) }
            }
        },
        confirmButton = {
            androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                val repeat = d.advice?.repeat
                if (repeat != null) {
                    val again = @Composable { Text("Repetir «${d.advice?.repeatTitle}»", maxLines = 2) }
                    if (d.optionals.isEmpty()) Button(onClick = { vm.repeatAdvised() }) { again() } else OutlinedButton(onClick = { vm.repeatAdvised() }) { again() }
                }
                if (d.optionals.isNotEmpty()) {
                    Button(onClick = { vm.doOptionals() }) { Text(YES_OPTIONALS) }
                    if (d.left.isNotEmpty() || d.next != null) OutlinedButton(onClick = { vm.skipOptionals() }) { Text(if (d.onlyReviewsLeft) "No, seguir con los repasos de hoy" else NO_OPTIONALS) }
                }
                val label = if (d.optionals.isNotEmpty()) null else if (d.left.isNotEmpty()) "Seguir con lo de hoy" else if (d.next != null) "Seguir avanzando" else null
                if (label != null) {
                    if (repeat == null) Button(onClick = { vm.keepGoing() }) { Text(label) }
                    else OutlinedButton(onClick = { vm.keepGoing() }) { Text(label) }
                }
                androidx.compose.material3.TextButton(onClick = { vm.endForToday() }) { Text("Terminar por hoy") }
            }
        },
    )
}
