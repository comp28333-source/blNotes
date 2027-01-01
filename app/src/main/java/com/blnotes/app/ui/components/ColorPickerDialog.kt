package com.blnotes.app.ui.components
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import com.blnotes.app.ui.theme.*

@Composable
fun ColorPickerDialog(
    title: String, initialHex: String, allowAlpha: Boolean = true, allowClear: Boolean = false,
    onClear: (() -> Unit)? = null, onPick: (String) -> Unit, onDismiss: () -> Unit
) {
    val c = LocalBlColors.current
    val init = remember(initialHex) { parseHexColor(initialHex, Color(0xFF4F8EF7)) }
    var r by remember { mutableIntStateOf((init.red * 255).toInt()) }
    var g by remember { mutableIntStateOf((init.green * 255).toInt()) }
    var b by remember { mutableIntStateOf((init.blue * 255).toInt()) }
    var a by remember { mutableIntStateOf(if (allowAlpha) (init.alpha * 255).toInt() else 255) }
    val curColor = Color(r / 255f, g / 255f, b / 255f, a / 255f)
    var hex by remember { mutableStateOf(colorToHex(curColor, allowAlpha)) }
    fun syncHex() { hex = colorToHex(Color(r / 255f, g / 255f, b / 255f, a / 255f), allowAlpha) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.surface, titleContentColor = c.text, title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(8.dp)).background(c.surfaceAlt).border(1.dp, c.border, RoundedCornerShape(8.dp))) {
                Box(Modifier.fillMaxSize().background(curColor))
            }
            Text("R: $r", fontSize = 11.sp, color = Color(0xFFEF4444)); Slider(r.toFloat(), { r = it.toInt(); syncHex() }, valueRange = 0f..255f)
            Text("G: $g", fontSize = 11.sp, color = Color(0xFF10B981)); Slider(g.toFloat(), { g = it.toInt(); syncHex() }, valueRange = 0f..255f)
            Text("B: $b", fontSize = 11.sp, color = Color(0xFF3B82F6)); Slider(b.toFloat(), { b = it.toInt(); syncHex() }, valueRange = 0f..255f)
            if (allowAlpha) {
                Text("Прозрачность: ${(a * 100 / 255)}%", fontSize = 11.sp, color = c.textMuted)
                Slider(a.toFloat(), { a = it.toInt(); syncHex() }, valueRange = 0f..255f)
            }
            OutlinedTextField(hex, { nv -> hex = nv
                if (nv.matches(Regex("#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?"))) {
                    val p = parseHexColor(nv); r = (p.red*255).toInt(); g = (p.green*255).toInt(); b = (p.blue*255).toInt()
                    if (allowAlpha) a = (p.alpha*255).toInt()
                }
            }, label = { Text(if (allowAlpha) "#RRGGBB / #AARRGGBB" else "#RRGGBB") }, singleLine = true)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("#EF4444","#F59E0B","#10B981","#3B82F6","#8B5CF6","#EC4899","#FFFFFF","#000000","#6B7280").forEach { hx ->
                    Box(Modifier.size(26.dp).clip(CircleShape).background(parseHexColor(hx)).border(1.dp, c.border, CircleShape)
                        .clickable { val p = parseHexColor(hx); r=(p.red*255).toInt(); g=(p.green*255).toInt(); b=(p.blue*255).toInt(); a=255; syncHex() })
                }
            }
            if (allowClear && onClear != null) TextButton(onClear) { Text("Сбросить / Без цвета", color = c.danger) }
        } },
        confirmButton = { Button({ onPick(colorToHex(curColor, allowAlpha)) }) { Text("Выбрать") } },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } })
}
@Composable
fun InlineColorPanel(
    title: String, initialHex: String, onLivePick: (String) -> Unit, onClear: () -> Unit, onDone: () -> Unit
) {
    val c = LocalBlColors.current
    val init = remember(initialHex) { parseHexColor(initialHex, Color(0xFFFACC15)) }
    var r by remember { mutableIntStateOf((init.red * 255).toInt()) }
    var g by remember { mutableIntStateOf((init.green * 255).toInt()) }
    var b by remember { mutableIntStateOf((init.blue * 255).toInt()) }
    var a by remember { mutableIntStateOf((init.alpha * 255).toInt()) }
    var sliders by remember { mutableStateOf(false) }
    var hex by remember { mutableStateOf(colorToHex(init, true)) }
    fun emit() { val hx = colorToHex(Color(r/255f, g/255f, b/255f, a/255f), true); hex = hx; onLivePick(hx) }
    Surface(color = c.surfaceAlt, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, c.border), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, color = c.text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                TextButton({ sliders = !sliders }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) { Text(if (sliders) "Скрыть полз." else "RGBA полз.", fontSize = 11.sp) }
                TextButton(onClear, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) { Text("Сброс", color = c.danger, fontSize = 11.sp) }
                Button(onDone, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)) { Text("✓", fontSize = 12.sp) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("#FACC15","#4ADE80","#60A5FA","#F472B6","#EF4444","#A78BFA","#FFFFFF","#000000","#374151").forEach { hx ->
                    Box(Modifier.size(24.dp).clip(CircleShape).background(parseHexColor(hx)).border(1.dp, c.border, CircleShape)
                        .clickable { val p = parseHexColor(hx); r=(p.red*255).toInt(); g=(p.green*255).toInt(); b=(p.blue*255).toInt(); a=255; emit() })
                }
            }
            if (sliders) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("R:$r", fontSize = 10.sp, color = Color(0xFFEF4444), modifier = Modifier.width(36.dp))
                    Slider(r.toFloat(), { r = it.toInt(); emit() }, valueRange = 0f..255f, modifier = Modifier.weight(1f).height(24.dp))
                    Text("G:$g", fontSize = 10.sp, color = Color(0xFF10B981), modifier = Modifier.width(36.dp))
                    Slider(g.toFloat(), { g = it.toInt(); emit() }, valueRange = 0f..255f, modifier = Modifier.weight(1f).height(24.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("B:$b", fontSize = 10.sp, color = Color(0xFF3B82F6), modifier = Modifier.width(36.dp))
                    Slider(b.toFloat(), { b = it.toInt(); emit() }, valueRange = 0f..255f, modifier = Modifier.weight(1f).height(24.dp))
                    Text("A:${a*100/255}%", fontSize = 10.sp, color = c.textMuted, modifier = Modifier.width(36.dp))
                    Slider(a.toFloat(), { a = it.toInt(); emit() }, valueRange = 0f..255f, modifier = Modifier.weight(1f).height(24.dp))
                }
                OutlinedTextField(hex, { nv -> hex = nv
                    if (nv.matches(Regex("#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?"))) {
                        val p = parseHexColor(nv); r=(p.red*255).toInt(); g=(p.green*255).toInt(); b=(p.blue*255).toInt(); a=(p.alpha*255).toInt(); onLivePick(nv.uppercase())
                    }
                }, singleLine = true, label = { Text("#RRGGBB / #AARRGGBB", fontSize = 11.sp) }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
