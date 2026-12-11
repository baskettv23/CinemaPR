package com.cinemapr.dannytv.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cinemapr.dannytv.ui.theme.Cyan
import com.cinemapr.dannytv.ui.theme.NeonGradient
import com.cinemapr.dannytv.ui.theme.Orange
import com.cinemapr.dannytv.ui.theme.Surface1
import com.cinemapr.dannytv.ui.theme.Surface2
import com.cinemapr.dannytv.ui.theme.TextDim

/** Resalta el elemento con foco (control remoto de Android TV). */
@Composable
fun Modifier.tvFocus(shape: Shape = RoundedCornerShape(10.dp), scaleTo: Float = 1.05f): Modifier {
    var focused by remember { mutableStateOf(false) }
    // En el TV no hay zoom: solo el borde cian. El zoom al moverse con el control hacía "temblar" la pantalla.
    val scale by animateFloatAsState(if (focused && !com.cinemapr.dannytv.DannyApp.isTv) scaleTo else 1f, label = "focus")
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .border(3.dp, if (focused) Cyan else Color.Transparent, shape)
        .onFocusChanged { focused = it.isFocused || it.hasFocus }
}

data class Tile(
    val title: String,
    val image: String?,
    val wide: Boolean = false,
    val subtitle: String? = null,
    val progress: Float? = null,
    val onClick: () -> Unit
)

private val tagRegex = Regex("""^\s*\[?([A-Za-z]{2,4})\]?\s*[|:]\s*(.+)$""")

/** "MX | HBO 2" → ("MX", "HBO 2"): el país va en una etiqueta y el nombre se lee completo. */
fun splitTitle(title: String): Pair<String?, String> {
    val m = tagRegex.find(title) ?: return null to title
    return m.groupValues[1].uppercase() to m.groupValues[2].trim()
}

@Composable
private fun TagBadge(tag: String, modifier: Modifier) {
    Text(
        tag, color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Black,
        modifier = modifier.padding(5.dp).background(Orange, RoundedCornerShape(5.dp)).padding(horizontal = 5.dp, vertical = 1.dp)
    )
}

@Composable
private fun CardTitle(name: String, subtitle: String?) {
    Text(
        name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp,
        maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 6.dp)
    )
    subtitle?.let { Text(it, color = TextDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
fun PosterCard(t: Tile, width: Int = 120) {
    val shape = RoundedCornerShape(10.dp)
    val (tag, name) = remember(t.title) { splitTitle(t.title) }
    Column(Modifier.width(width.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .tvFocus(shape)
                .clip(shape)
                .background(Surface2)
                .clickable(onClick = t.onClick)
        ) {
            var loaded by remember(t.image) { mutableStateOf(false) }
            if (!loaded) Placeholder(name)
            if (t.image != null) {
                AsyncImage(
                    t.image, name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    onSuccess = { loaded = true }
                )
            }
            tag?.let { TagBadge(it, Modifier.align(Alignment.TopStart)) }
            t.progress?.let { ProgressStrip(it, Modifier.align(Alignment.BottomCenter)) }
        }
        CardTitle(name, t.subtitle)
    }
}

@Composable
fun WideCard(t: Tile, width: Int = 180) {
    val shape = RoundedCornerShape(10.dp)
    val (tag, name) = remember(t.title) { splitTitle(t.title) }
    Column(Modifier.width(width.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .tvFocus(shape)
                .clip(shape)
                .background(Brush.linearGradient(listOf(Surface2, Surface1)))
                .clickable(onClick = t.onClick),
            contentAlignment = Alignment.Center
        ) {
            var loaded by remember(t.image) { mutableStateOf(false) }
            if (!loaded) Placeholder(name)
            if (t.image != null) {
                // Logos de canales: completos, sin recortar
                AsyncImage(
                    t.image, name, contentScale = ContentScale.Fit,
                    onSuccess = { loaded = true },
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
            tag?.let { TagBadge(it, Modifier.align(Alignment.TopStart)) }
            t.progress?.let { ProgressStrip(it, Modifier.align(Alignment.BottomCenter)) }
        }
        CardTitle(name, t.subtitle)
    }
}

@Composable
private fun Placeholder(title: String) {
    Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
        Text(
            title.take(28), color = TextDim, fontSize = 12.sp, textAlign = TextAlign.Center,
            maxLines = 3, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ProgressStrip(p: Float, modifier: Modifier) {
    Box(modifier.fillMaxWidth().height(4.dp).background(Color.Black.copy(alpha = 0.6f))) {
        Box(Modifier.fillMaxWidth(p).height(4.dp).background(Orange))
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Row(modifier.padding(start = 16.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 4.dp, height = 18.dp).background(NeonGradient, RoundedCornerShape(2.dp)))
        Spacer(Modifier.width(8.dp))
        Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}

@Composable
fun TileRow(title: String, tiles: List<Tile>, onMore: (() -> Unit)? = null) {
    if (tiles.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(title, Modifier.weight(1f))
            if (onMore != null) {
                Text(
                    "Ver todo ›", color = Cyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(top = 14.dp, end = 12.dp)
                        .tvFocus(RoundedCornerShape(8.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onMore)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(tiles) { t -> if (t.wide) WideCard(t) else PosterCard(t) }
        }
    }
}

@Composable
fun NeonButton(text: String, modifier: Modifier = Modifier, secondary: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier
            .tvFocus(shape, 1.05f)
            .clip(shape)
            .then(
                if (secondary) Modifier.background(Surface2).border(1.dp, Cyan, shape)
                else Modifier.background(Brush.horizontalGradient(listOf(Orange, Color(0xFFFF8A1F))))
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (secondary) Cyan else Color.Black, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun NeonField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Uri
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val isTv = remember { com.cinemapr.dannytv.isTelevision(ctx) }
    if (isTv) {
        TvField(value, onChange, label, modifier, password, keyboard)
        return
    }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Cyan,
            unfocusedBorderColor = Surface2,
            focusedLabelColor = Cyan,
            cursorColor = Orange,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White
        ),
        modifier = modifier.fillMaxWidth()
    )
}

/**
 * En el TV, pasar por un campo con el control no abre el teclado: solo se abre al pulsar OK sobre él,
 * en una ventanita con «Listo».
 */
@Composable
private fun TvField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier,
    password: Boolean,
    keyboard: KeyboardType
) {
    var editing by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .fillMaxWidth()
            .tvFocus(shape, 1.02f)
            .clip(shape)
            .background(Surface1)
            .clickable { editing = true }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(label, color = Cyan, fontSize = 12.sp)
        Text(
            when {
                value.isBlank() -> "🔍 Pulsa OK para escribir"
                password -> "•".repeat(value.length.coerceAtMost(16))
                else -> value
            },
            color = if (value.isBlank()) TextDim else Color.White, fontSize = 16.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
    if (editing) {
        val fr = remember { androidx.compose.ui.focus.FocusRequester() }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { editing = false },
            containerColor = Surface1,
            title = { Text(label, color = Orange) },
            text = {
                OutlinedTextField(
                    value = value,
                    onValueChange = onChange,
                    singleLine = true,
                    visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { editing = false }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Cyan, unfocusedBorderColor = Surface2, cursorColor = Orange,
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().focusRequester(fr)
                )
                androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { editing = false }) { Text("Listo", color = Cyan) } },
            dismissButton = {
                if (value.isNotBlank()) androidx.compose.material3.TextButton(onClick = { onChange("") }) { Text("Borrar", color = TextDim) }
            }
        )
    }
}

@Composable
fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .tvFocus(RoundedCornerShape(12.dp), 1.02f)
            .clip(RoundedCornerShape(12.dp))
            .background(Surface1)
            .clickable { onChange(!checked) }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = TextDim, fontSize = 12.sp)
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Orange, checkedThumbColor = Color.White)
        )
    }
}

@Composable
fun MenuRow(title: String, subtitle: String? = null, accent: Color = Orange, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .tvFocus(RoundedCornerShape(12.dp), 1.02f)
            .clip(RoundedCornerShape(12.dp))
            .background(Surface1)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(10.dp).background(accent, RoundedCornerShape(5.dp)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            subtitle?.let { Text(it, color = TextDim, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        Text("›", color = Cyan, fontSize = 22.sp)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier
            .tvFocus(shape, 1.05f)
            .clip(shape)
            .background(if (selected) Orange else Surface2)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            text, color = if (selected) Color.Black else Color.White, fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1
        )
    }
}

@Composable
fun Loading(text: String = "Cargando…", progress: Float? = null) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (progress != null) LinearProgressIndicator(progress = { progress }, color = Orange, trackColor = Surface2, modifier = Modifier.fillMaxWidth())
        else CircularProgressIndicator(color = Orange)
        Spacer(Modifier.height(12.dp))
        Text(text, color = TextDim, textAlign = TextAlign.Center)
    }
}

@Composable
fun Logo(fontSize: Int = 24, byLine: Boolean = true, stacked: Boolean = false) {
    val by: @Composable (Modifier) -> Unit = { m ->
        Text(
            "by DannyMamba",
            color = Color.White.copy(alpha = 0.85f),
            fontFamily = androidx.compose.ui.text.font.FontFamily.Cursive,
            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
            fontWeight = FontWeight.Bold,
            fontSize = (fontSize * if (stacked) 0.5f else 0.6f).sp,
            maxLines = 1,
            modifier = m
        )
    }
    if (stacked) {
        // Teléfono: "by DannyMamba" debajo, para que quepan los botones de arriba
        Column {
            Row {
                Text("CINEMA", color = Orange, fontWeight = FontWeight.Black, fontSize = fontSize.sp, maxLines = 1)
                Text("PR", color = Cyan, fontWeight = FontWeight.Black, fontSize = fontSize.sp, maxLines = 1)
            }
            if (byLine) by(Modifier.padding(start = 2.dp).offset(y = (-4).dp))
        }
    } else {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("CINEMA", color = Orange, fontWeight = FontWeight.Black, fontSize = fontSize.sp)
            Text("PR", color = Cyan, fontWeight = FontWeight.Black, fontSize = fontSize.sp)
            if (byLine) by(Modifier.padding(start = 8.dp, bottom = (fontSize * 0.08f).dp))
        }
    }
}
