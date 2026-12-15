package com.pianopro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Nombres de las 7 notas (índice 0 = Do … 6 = Si), en el orden de [NoteColors.PALETTE]. */
val LETTER_NAMES = listOf("Do", "Re", "Mi", "Fa", "Sol", "La", "Si")

/**
 * Colores de notas al estilo Figurenotes / campanas Montessori: Do rojo, Re naranja, Mi amarillo, Fa verde,
 * Sol azul, La añil, Si violeta. Se elige con un botón de la barra de arriba y vale para toda la app:
 * cada nota (Do…Si) se puede marcar o desmarcar por separado.
 * Las teclas negras no se pintan; en la partitura, una nota alterada lleva el color de su nombre (Fa# verde).
 */
object NoteColors {
    /** Por nombre de nota: Do, Re, Mi, Fa, Sol, La, Si. El amarillo es algo más oscuro para que se lea sobre blanco. */
    val PALETTE = listOf(0xFFE53935, 0xFFFB8C00, 0xFFF2C40F, 0xFF43A047, 0xFF1E88E5, 0xFF3949AB, 0xFF8E24AA).map { Color(it) }
    private val HEX = listOf("#E53935", "#FB8C00", "#F2C40F", "#43A047", "#1E88E5", "#3949AB", "#8E24AA")
    private val WHITE_INDEX = intArrayOf(0, -1, 1, -1, 2, 3, -1, 4, -1, 5, -1, 6)

    private var prefs: android.content.SharedPreferences? = null
    /** Notas que se pintan (0 = Do … 6 = Si). */
    var letters by mutableStateOf<Set<Int>>(emptySet()); private set

    fun init(ctx: android.content.Context) {
        if (prefs != null) return
        prefs = ctx.getSharedPreferences("ajustes", android.content.Context.MODE_PRIVATE)
        val p = prefs!!
        letters = p.getString("colores_letras", null)?.split(',')?.mapNotNull { it.trim().toIntOrNull() }?.filter { it in 0..6 }?.toSet()
            // Ajuste de versiones anteriores (ninguno, 1, 3 o 7 colores)
            ?: when (p.getString("colores_notas", null)) { "ONE" -> setOf(0); "THREE" -> setOf(0, 2, 4); "SEVEN" -> (0..6).toSet(); else -> emptySet() }
    }

    private fun save() { prefs?.edit()?.putString("colores_letras", letters.sorted().joinToString(","))?.apply() }
    fun toggle(i: Int) { letters = if (i in letters) letters - i else letters + i; save() }
    fun setAll(on: Boolean) { letters = if (on) (0..6).toSet() else emptySet(); save() }

    /** Colores por nombre (Do…Si) para la partitura, o null si no hay ninguno. */
    fun letterHex(l: Set<Int> = letters): List<String?>? =
        if (l.isEmpty()) null else HEX.mapIndexed { i, h -> if (i in l) h else null }

    /** Color de una tecla (MIDI) si es blanca y su nota se pinta. */
    fun keyColor(midi: Int, l: Set<Int> = letters): Color? {
        val i = WHITE_INDEX[((midi % 12) + 12) % 12]
        return if (i >= 0 && i in l) PALETTE[i] else null
    }
}

/**
 * Botón de la barra de arriba: abre un menú con Do, Re, Mi, Fa, Sol, La y Si, cada una con su casilla
 * para que su color aparezca o no. Muestra los colores que están activos.
 */
@Composable
fun NoteColorButton() {
    val l = NoteColors.letters
    var open by remember { mutableStateOf(false) }
    Box {
        Box(Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(14.dp)).clickable { open = true }
            .semantics { contentDescription = "Colores de notas: " + if (l.isEmpty()) "ninguno" else l.sorted().joinToString { LETTER_NAMES[it] } }
            .padding(horizontal = 8.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (l.isEmpty()) repeat(3) {
                        Box(Modifier.size(8.dp).clip(CircleShape).border(1.dp, Color(0xAAFFFFFF), CircleShape))
                    } else for (i in 0..6) if (i in l)
                        Box(Modifier.size(if (l.size > 4) 6.dp else 8.dp).clip(CircleShape).background(NoteColors.PALETTE[i]))
                }
                Text(when (l.size) { 0 -> "Colores"; 1 -> LETTER_NAMES[l.first()]; 7 -> "7 colores"; else -> "${l.size} colores" },
                    color = Color.White, fontSize = 10.sp, lineHeight = 11.sp)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (i in 0..6) DropdownMenuItem(
                text = { Text(LETTER_NAMES[i]) },
                leadingIcon = { Checkbox(checked = i in l, onCheckedChange = null) },
                trailingIcon = { Box(Modifier.size(14.dp).clip(CircleShape).background(NoteColors.PALETTE[i])) },
                onClick = { NoteColors.toggle(i) })
            HorizontalDivider()
            DropdownMenuItem(text = { Text("Todas") }, onClick = { NoteColors.setAll(true) })
            DropdownMenuItem(text = { Text("Ninguna") }, onClick = { NoteColors.setAll(false) })
        }
    }
}
