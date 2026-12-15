package com.pianopro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PScaffold(
    vm: MainViewModel,
    title: String,
    actions: @Composable () -> Unit = {},
    scroll: Boolean = true,
    bottomBar: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        bottomBar = bottomBar,
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (vm.stack.size > 1) IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") }
                },
                actions = {
                    actions()
                    DurationButton()
                    NoteColorButton()
                    if (vm.stack.size > 2) IconButton(onClick = { vm.home() }) { Icon(Icons.Filled.Home, "Inicio") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Navy, titleContentColor = Color.White,
                    navigationIconContentColor = Color.White, actionIconContentColor = Color.White),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { pad ->
        // El metrónomo visual va fijo arriba o abajo (fuera de lo que se desplaza) para que siempre se vea
        Column(Modifier.fillMaxSize().padding(pad)) {
            if (UiPrefs.metroTop) VisualMetroBar()
            val m = Modifier.fillMaxWidth().weight(1f)
            Column(
                modifier = (if (scroll) m.verticalScroll(rememberScrollState()) else m).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
            if (!UiPrefs.metroTop) VisualMetroBar()
        }
    }
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, container: Color = Color.White, content: @Composable ColumnScope.() -> Unit) {
    val colors = CardDefaults.cardColors(containerColor = container)
    val inner: @Composable ColumnScope.() -> Unit = { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content) }
    if (onClick != null) Card(onClick = onClick, modifier = modifier.fillMaxWidth(), colors = colors, elevation = CardDefaults.cardElevation(1.dp), content = inner)
    else Card(modifier = modifier.fillMaxWidth(), colors = colors, elevation = CardDefaults.cardElevation(1.dp), content = inner)
}

@Composable
fun Progress(value: Double, modifier: Modifier = Modifier, color: Color = Gold) {
    LinearProgressIndicator(
        progress = { value.toFloat().coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
        color = color, trackColor = Color(0xFFE6E0D4),
    )
}

@Composable
fun GradeBadge(n: Double?, modifier: Modifier = Modifier) {
    if (n == null) return
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(gradeColor(n)).padding(horizontal = 8.dp, vertical = 2.dp)) {
        Text(fmtGrade(n), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
fun Dot(color: Color) { Box(Modifier.size(10.dp).clip(CircleShape).background(color)) }

@Composable
fun Label(text: String, color: Color = MaterialTheme.colorScheme.secondary) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.Bold)
}

@Composable
fun RowSpaced(content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable fun VSpace(h: Int) = Spacer(Modifier.height(h.dp))
@Composable fun HSpace(w: Int) = Spacer(Modifier.width(w.dp))
