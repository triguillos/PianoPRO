package com.pianopro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Subdivisiones del compás que se pueden marcar con líneas de color. */
private val SUBDIVISIONS = listOf(0 to "Sin líneas", 1 to "Redonda", 2 to "Blanca", 4 to "Negra", 8 to "Corchea", 16 to "Semicorchea")

/**
 * Botón de la barra de arriba para ver las duraciones en la partitura (vale para toda la app):
 * notas proporcionales (una barra tan larga como lo que dura cada nota) y líneas de color que
 * subdividen el compás en redondas, blancas, negras, corcheas o semicorcheas.
 */
@Composable
fun DurationButton() {
    var open by remember { mutableStateOf(false) }
    val prop = UiPrefs.proportional
    val sub = UiPrefs.subdivision
    val on = prop || sub > 0 || UiPrefs.keyByNote
    Box {
        Box(Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(14.dp))
            .background(if (on) Color(0x33FFFFFF) else Color.Transparent)
            .clickable { open = true }
            .semantics { contentDescription = "Duraciones: proporcional ${if (prop) "sí" else "no"}" }
            .padding(horizontal = 8.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Dibujo: barras de distinta longitud, como notas proporcionales
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (w in listOf(14, 7, 7)) {
                        val m = Modifier.width(w.dp).height(6.dp).clip(RoundedCornerShape(3.dp))
                        Box(if (prop) m.background(Color(0xFFE9A23B)) else m.border(1.dp, Color(0xAAFFFFFF), RoundedCornerShape(3.dp)))
                    }
                }
                Text(if (prop) "Proporcional" else "Duración", color = Color.White, fontSize = 10.sp, lineHeight = 11.sp)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Notas proporcionales") },
                leadingIcon = { Checkbox(checked = prop, onCheckedChange = null) },
                onClick = { UiPrefs.toggleProportional() })
            DropdownMenuItem(
                text = { Text("Armadura nota a nota") },
                leadingIcon = { Checkbox(checked = UiPrefs.keyByNote, onCheckedChange = null) },
                onClick = { UiPrefs.toggleKeyByNote() })
            HorizontalDivider()
            Text("Subdividir compases", fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            for ((n, name) in SUBDIVISIONS) DropdownMenuItem(
                text = { Text(name) },
                leadingIcon = { RadioButton(selected = sub == n, onClick = null) },
                onClick = { UiPrefs.changeSubdivision(n); open = false })
        }
    }
}
