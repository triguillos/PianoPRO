package com.pianopro.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pianopro.core.tour.TourSpot
import com.pianopro.core.tour.WelcomeTour

/** Por dónde va el recorrido de bienvenida (null = no se está viendo). Los textos están en core/tour/WelcomeTour.kt. */
class TourState {
    var step by mutableStateOf<Int?>(null)
        private set
    val spot: TourSpot? get() = step?.let { WelcomeTour.pieces.getOrNull(it)?.spot }

    fun start() { step = 0 }
    fun close() { step = null }
    fun next() { step = step?.let { minOf(it + 1, WelcomeTour.pieces.size) } }
    fun previous() { step = step?.let { if (it > 0) it - 1 else null } }
}

/**
 * Marca un sitio de Inicio que el recorrido puede señalar: cuando le toca, se desplaza hasta verse y se rodea con un marco.
 * [frame] = false si el propio elemento pinta el suyo (un chip es más bajo que su zona táctil y el marco no se ajustaría a él).
 */
@Composable
fun Modifier.tourSpot(vm: MainViewModel, spot: TourSpot, frame: Boolean = true): Modifier {
    val margin = with(LocalDensity.current) { 12.dp.toPx() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val requester = remember { BringIntoViewRequester() }
    val on = vm.tour.spot == spot
    LaunchedEffect(on) {
        if (!on) return@LaunchedEffect
        // El panel de abajo cambia de alto con cada pieza: se espera a que la pantalla esté colocada
        repeat(3) { withFrameNanos { } }
        // Con un poco de aire, para que no quede pegado al panel
        requester.bringIntoView(Rect(0f, -margin, size.width.toFloat(), size.height + margin))
    }
    val placed = bringIntoViewRequester(requester).onSizeChanged { size = it }
    return if (on && frame) placed.border(4.dp, Gold, RoundedCornerShape(14.dp)) else placed
}

/** Panel del recorrido, abajo en Inicio: una pieza cada vez y, al final, por dónde empezar. */
@Composable
fun WelcomeTourPanel(vm: MainViewModel) {
    val tour = vm.tour
    val step = tour.step ?: return
    val piece = WelcomeTour.pieces.getOrNull(step)
    BackHandler { tour.previous() }
    Box(Modifier.fillMaxWidth().background(Navy).navigationBarsPadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = MaxContentWidth).fillMaxWidth()
                .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.6f).dp)
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Label("Primeros pasos · ${step + 1} de ${WelcomeTour.pieces.size + 1}", Gold)
            Text(piece?.let { "${it.icon}  ${it.title}" } ?: WelcomeTour.START_TITLE,
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
            if (piece != null) Text(piece.text, style = MaterialTheme.typography.bodyLarge, color = Color(0xFFDCE3EE))
            else for (s in WelcomeTour.starts) SectionCard(onClick = {
                tour.close()
                vm.go(s.courseId?.let { Screen.UnitCourseS(it) } ?: Screen.Conservatory)
            }) {
                Text(s.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
                Text(s.detail, style = MaterialTheme.typography.bodyMedium)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { tour.close() }) { Text(if (piece != null) "Saltar" else "Lo decido luego", color = Color.White) }
                Box(Modifier.weight(1f))
                if (step > 0) TextButton(onClick = { tour.previous() }) { Text("Anterior", color = Color.White) }
                if (piece != null) Button(onClick = { tour.next() },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)) { Text("Siguiente", fontWeight = FontWeight.Bold) }
            }
        }
    }
}
