package com.pianopro.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.pianopro.app.ui.Navy

/** Botón «Opciones» de la ficha y su menú, que flota sobre la partitura sin moverla. */
@Composable
internal fun OptionsMenu(open: Boolean, onOpen: (Boolean) -> Unit, rows: @Composable ColumnScope.() -> Unit) {
    Box {
        Button(onClick = { onOpen(!open) }, modifier = Modifier.height(40.dp), shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = Color.White)) { Text(if (open) "Opciones ▴" else "Opciones ▾", maxLines = 1) }
        if (open) {
            val screen = LocalConfiguration.current
            val gap = with(LocalDensity.current) { 6.dp.roundToPx() }
            Popup(remember(gap) { UnderRight(gap) }, onDismissRequest = { onOpen(false) }, properties = PopupProperties(focusable = true)) {
                Surface(shape = RoundedCornerShape(16.dp), shadowElevation = 10.dp, tonalElevation = 2.dp, color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.width(minOf(430, screen.screenWidthDp - 24).dp).heightIn(max = (screen.screenHeightDp - 24).dp)
                        .verticalScroll(rememberScrollState()).padding(vertical = 6.dp), content = rows)
                }
            }
        }
    }
}

/** Una opción del menú: título, resumen de cómo está y, al tocarla, sus ajustes. [current] = la que está desplegada (solo una a la vez). */
@Composable
internal fun OptionRow(title: String, summary: String, current: String?, onToggle: (String) -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shown = current == title
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(shown) { if (shown) { withFrameNanos { }; view.bringIntoView() } }
    Column(Modifier.bringIntoViewRequester(view)) {
        Row(Modifier.fillMaxWidth().clickable { onToggle(title) }.heightIn(min = 55.dp).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Titles(title, summary, Modifier.weight(1f))
            Text(if (shown) "▴" else "▾", style = MaterialTheme.typography.titleMedium, color = Navy)
        }
        if (shown) Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

/** Una opción del menú que solo se enciende o se apaga. */
@Composable
internal fun OptionSwitch(title: String, summary: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.heightIn(min = 55.dp).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Titles(title, summary, Modifier.weight(1f))
        Switch(on, onChange)
    }
}

@Composable
private fun Titles(title: String, summary: String, modifier: Modifier) = Column(modifier) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    Text(summary, style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270))
}

/** Debajo del botón y pegado a su derecha; si no cabe hasta abajo, sube lo justo. */
private class UnderRight(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset =
        IntOffset((anchorBounds.right - popupContentSize.width).coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width)),
            (anchorBounds.bottom + gap).coerceIn(0, maxOf(0, windowSize.height - popupContentSize.height - gap)))
}
