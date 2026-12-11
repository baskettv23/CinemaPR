package com.cinemapr.dannytv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.data.Profile
import com.cinemapr.dannytv.ui.UiBus
import com.cinemapr.dannytv.ui.components.Logo
import com.cinemapr.dannytv.ui.components.NeonButton
import com.cinemapr.dannytv.ui.components.NeonField
import com.cinemapr.dannytv.ui.components.ToggleRow
import com.cinemapr.dannytv.ui.components.tvFocus
import com.cinemapr.dannytv.ui.theme.Cyan
import com.cinemapr.dannytv.ui.theme.Orange
import com.cinemapr.dannytv.ui.theme.Surface1
import com.cinemapr.dannytv.ui.theme.TextDim
import java.util.UUID

/** Logos para escoger. */
val AVATARS = listOf(
    "🐍", "🦁", "🐯", "🐼", "🦊", "🐸", "🐵", "🦄", "🐶", "🐱", "🐻", "🐨",
    "🐙", "🦖", "🦈", "🐬", "🦅", "🐺", "🚀", "⚽", "🏀", "⚾", "🥊", "🎮",
    "🎬", "🍿", "🎧", "👑", "🔥", "⭐", "🌴", "🌊", "🇵🇷", "🤖", "👻", "😎"
)

/** Colores de fondo del avatar (degradados). */
val AVATAR_COLORS = listOf(
    Color(0xFFFF6A00) to Color(0xFFFF2E63),
    Color(0xFF00F0FF) to Color(0xFF0066FF),
    Color(0xFF9D4EDD) to Color(0xFFFF4ECD),
    Color(0xFF00E676) to Color(0xFF00897B),
    Color(0xFFFFD23F) to Color(0xFFFF6A00),
    Color(0xFFE53935) to Color(0xFF6A1B9A),
    Color(0xFF1DE9B6) to Color(0xFF2979FF),
    Color(0xFF607D8B) to Color(0xFF263238)
)

@Composable
fun Avatar(p: Profile, size: Dp, modifier: Modifier = Modifier) {
    val (a, b) = AVATAR_COLORS[p.color.mod(AVATAR_COLORS.size)]
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.18f))
            .background(Brush.linearGradient(listOf(a, b))),
        contentAlignment = Alignment.Center
    ) {
        Text(p.avatar, fontSize = (size.value * 0.5f).sp, textAlign = TextAlign.Center)
        if (p.kids) {
            Text(
                "NIÑOS", color = Color.White, fontSize = (size.value * 0.1f).coerceAtLeast(8f).sp, fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = size * 0.05f)
                    .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp)
            )
        }
    }
}

/** «¿Quién está viendo?» estilo Netflix, con administrar perfiles. */
@Composable
fun ProfilesScreen(onDone: () -> Unit) {
    val prefs = DannyApp.prefs
    val repo = DannyApp.repo
    var profiles by remember { mutableStateOf(prefs.profiles) }
    var manage by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Profile?>(null) }
    var askPin by remember { mutableStateOf<Profile?>(null) }

    fun choose(p: Profile) {
        prefs.profileId = p.id
        repo.refreshLibrary()
        repo.touch()
        UiBus.message = "Hola, ${p.name} ${p.avatar}"
        onDone()
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Logo(26)
        Spacer(Modifier.height(24.dp))
        Text(
            if (manage) "Administrar perfiles" else "¿Quién está viendo?",
            color = Color.White, fontWeight = FontWeight.Black, fontSize = 28.sp
        )
        Spacer(Modifier.height(24.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            profiles.forEach { p ->
                ProfileTile(p, selected = p.id == prefs.profileId, manage = manage) {
                    when {
                        manage -> editing = p
                        p.pin.isNotBlank() -> askPin = p
                        else -> choose(p)
                    }
                }
            }
            if (profiles.size < 8) {
                AddTile { editing = Profile(UUID.randomUUID().toString(), "", AVATARS.random(), (0..7).random()) }
            }
        }
        Spacer(Modifier.height(28.dp))
        NeonButton(if (manage) "Listo" else "✏️ Administrar perfiles", secondary = true) { manage = !manage }
        Spacer(Modifier.height(12.dp))
        var ask by remember { mutableStateOf(prefs.askProfile) }
        Box(Modifier.width(420.dp)) {
            ToggleRow("Preguntar al abrir", "Muestra esta pantalla cada vez que abres CinemaPR", ask) {
                ask = it; prefs.askProfile = it
            }
        }
    }

    editing?.let { p ->
        ProfileEditor(
            start = p,
            isNew = profiles.none { it.id == p.id },
            canDelete = p.id != "main",
            onSave = { np ->
                val list = if (profiles.any { it.id == np.id }) profiles.map { if (it.id == np.id) np else it } else profiles + np
                prefs.profiles = list
                profiles = list
                editing = null
                if (np.id == prefs.profileId) repo.touch()
            },
            onDelete = {
                val list = profiles.filterNot { it.id == p.id }
                prefs.profiles = list
                prefs.clearProfileData(p.id)
                if (prefs.profileId == p.id) { prefs.profileId = "main"; repo.refreshLibrary(); repo.touch() }
                profiles = list
                editing = null
            },
            onCancel = { editing = null }
        )
    }

    askPin?.let { p ->
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { askPin = null },
            containerColor = Surface1,
            title = { Text("PIN de ${p.name}", color = Orange) },
            text = { NeonField(pin, { pin = it.filter(Char::isDigit).take(4) }, "PIN de 4 números", password = true, keyboard = KeyboardType.NumberPassword) },
            confirmButton = {
                TextButton(onClick = {
                    if (pin == p.pin) { askPin = null; choose(p) } else UiBus.message = "PIN incorrecto"
                }) { Text("Entrar", color = Cyan) }
            },
            dismissButton = { TextButton(onClick = { askPin = null }) { Text("Cancelar", color = TextDim) } }
        )
    }
}

@Composable
private fun ProfileTile(p: Profile, selected: Boolean, manage: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(130.dp)) {
        Box(
            Modifier
                .tvFocus(RoundedCornerShape(24.dp), 1.06f)
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClick = onClick)
        ) {
            Avatar(p, 124.dp, if (selected) Modifier.border(3.dp, Orange, RoundedCornerShape(22.dp)) else Modifier)
            if (manage) Text(
                "✏️", fontSize = 26.sp,
                modifier = Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(12.dp)).padding(8.dp)
            )
            if (p.pin.isNotBlank()) Text("🔒", fontSize = 16.sp, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Text(
            p.name, color = if (selected) Color.White else TextDim, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@Composable
private fun AddTile(onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(130.dp)) {
        Box(
            Modifier
                .size(124.dp)
                .tvFocus(RoundedCornerShape(24.dp), 1.06f)
                .clip(RoundedCornerShape(24.dp))
                .border(2.dp, TextDim, RoundedCornerShape(22.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) { Text("+", color = Color.White, fontSize = 54.sp) }
        Text("Añadir perfil", color = TextDim, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun ProfileEditor(
    start: Profile,
    isNew: Boolean,
    canDelete: Boolean,
    onSave: (Profile) -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit
) {
    var p by remember(start.id) { mutableStateOf(start) }
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = Surface1,
        title = { Text(if (isNew) "Nuevo perfil" else "Editar perfil", color = Orange) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p, 72.dp)
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f)) {
                        NeonField(p.name, { p = p.copy(name = it.take(16)) }, "Nombre", keyboard = KeyboardType.Text)
                    }
                }
                Text("Escoge tu logo", color = Color.White, fontWeight = FontWeight.Bold)
                AVATARS.chunked(6).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { e ->
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .tvFocus(RoundedCornerShape(10.dp), 1.1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (e == p.avatar) Orange.copy(alpha = 0.35f) else Color.Transparent)
                                    .clickable { p = p.copy(avatar = e) },
                                contentAlignment = Alignment.Center
                            ) { Text(e, fontSize = 24.sp) }
                        }
                    }
                }
                Text("Color", color = Color.White, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AVATAR_COLORS.forEachIndexed { i, (a, b) ->
                        Box(
                            Modifier
                                .size(34.dp)
                                .tvFocus(RoundedCornerShape(17.dp), 1.15f)
                                .clip(RoundedCornerShape(17.dp))
                                .background(Brush.linearGradient(listOf(a, b)))
                                .then(if (p.color == i) Modifier.border(3.dp, Color.White, RoundedCornerShape(17.dp)) else Modifier)
                                .clickable { p = p.copy(color = i) }
                        )
                    }
                }
                ToggleRow("Perfil infantil", "Oculta contenido para adultos y muestra caricaturas y familia", p.kids) {
                    p = p.copy(kids = it)
                }
                NeonField(
                    p.pin, { p = p.copy(pin = it.filter(Char::isDigit).take(4)) },
                    "PIN (opcional, 4 números)", password = true, keyboard = KeyboardType.NumberPassword
                )
                if (canDelete && !isNew) {
                    NeonButton("🗑 Borrar perfil", secondary = true, onClick = onDelete)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (p.name.isBlank()) UiBus.message = "Ponle un nombre" else onSave(p.copy(name = p.name.trim()))
            }) { Text("Guardar", color = Cyan) }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancelar", color = TextDim) } }
    )
}
