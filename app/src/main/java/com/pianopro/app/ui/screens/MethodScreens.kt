package com.pianopro.app.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.ui.Gold
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Progress
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.core.curriculum.MethodsData

/** Pestaña «Métodos de enseñanza»: recorridos desde cero, más sencillos que el programa de conservatorio. */
@Composable
fun MethodsScreen(vm: MainViewModel) {
    vm.store.data.collectAsStateWithLifecycle().value
    val calc = vm.calculator() ?: return
    PScaffold(vm, "Métodos de enseñanza") {
        Text("Caminos para aprender a tu ritmo, sin exámenes ni cursos: elige uno y avanza lección a lección. " +
            "Puedes llevar varios a la vez y combinarlos con el programa de conservatorio. " +
            "Lo que superes en un sitio cuenta también en los demás.", style = MaterialTheme.typography.bodyMedium)
        for (m in MethodsData.visible) {
            val p = calc.methodProgress(m)
            val done = calc.completedLessons(m)
            SectionCard(onClick = { vm.go(Screen.MethodDetail(m.id)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy, modifier = Modifier.weight(1f))
                    if (done == m.lessons.size) Icon(Icons.Filled.CheckCircle, "Completado", tint = OkGreen)
                }
                Text(m.subtitle, style = MaterialTheme.typography.bodyMedium)
                Text(m.forWhom, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                Progress(p)
                Text("${(p * 100).toInt()} % completado · $done de ${m.lessons.size} lecciones", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Un método: su barra de progreso, el siguiente paso y sus lecciones (cada una con su progreso, como los trimestres). */
@Composable
fun MethodScreen(vm: MainViewModel, methodId: String) {
    vm.store.data.collectAsStateWithLifecycle().value
    val calc = vm.calculator() ?: return
    val m = MethodsData.methodOrNull(methodId) ?: return
    val p = calc.methodProgress(m)
    PScaffold(vm, m.title) {
        SectionCard(container = Navy) {
            Label(m.subtitle, Gold)
            Text(m.title, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
            Progress(p)
            Text("${(p * 100).toInt()} % del método · ${calc.completedLessons(m)} de ${m.lessons.size} lecciones",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFFDCE3EE))
        }
        Text(m.description)
        val next = calc.methodNext(m)
        if (next != null) {
            val (lesson, item) = next
            SectionCard(onClick = { vm.go(vm.itemScreen(item)) }, container = MaterialTheme.colorScheme.secondaryContainer) {
                Label("Siguiente paso")
                Text("Lección ${lesson.number}: ${item.title}", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.PlayArrow, null, tint = Navy); Text("Continuar", color = Navy, fontWeight = FontWeight.Bold) }
            }
        } else {
            SectionCard { Text("¡Has terminado este método! Prueba otro o sigue con el programa de conservatorio.") }
        }
        Label("Lecciones")
        for (l in m.lessons) {
            val st = calc.stepState(l)
            SectionCard(onClick = { vm.go(Screen.StepS(l.id)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${l.number}. ${l.title}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (st.done) Icon(Icons.Filled.CheckCircle, "Completada", tint = OkGreen)
                }
                Text(l.description, style = MaterialTheme.typography.bodySmall)
                Progress(st.progress)
            }
        }
        Text("Material: ${m.sources}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
}
