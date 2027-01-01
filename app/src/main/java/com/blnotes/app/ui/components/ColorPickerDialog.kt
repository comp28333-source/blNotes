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
