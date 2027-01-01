package com.blnotes.app.ui.components
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.*
import com.blnotes.app.model.*
import com.blnotes.app.ui.theme.*

@Composable
fun TableSettingsDialog(data: TableData, onPickImage: () -> Unit, onUpdate: (TableData) -> Unit, onDismiss: () -> Unit) {
    val c = LocalBlColors.current; var tab by remember { mutableIntStateOf(0) }; var cpIdx by remember { mutableStateOf<Int?>(null) }; val st = data.style
    fun updSt(f: (TableStyle) -> TableStyle) = onUpdate(data.copy(style = f(data.style)))
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.surface, titleContentColor = c.text,
        title = { Text("Настройки: ${data.title}", maxLines = 1) },
        text = { Column(Modifier.heightIn(max = 420.dp)) {
            TabRow(selectedTabIndex = tab, containerColor = c.surface, contentColor = c.accent) {
                listOf("Макет", "Текст", "Цвета").forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t, fontSize = 12.sp) }) }
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (tab == 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("flat" to "Плоск.", "raised" to "Выпукл.", "sunken" to "Впукл.").forEach { (v, l) ->
                            FilterChip(st.volume == v, { updSt { it.copy(volume = v) } }, { Text(l, fontSize = 11.sp) })
                        }
                    }
                    Text("Глубина: ${st.depth}"); Slider(st.depth.toFloat(), { v -> updSt { it.copy(depth = v.toInt()) } }, valueRange = 0f..12f)
                    Text("Скругление: ${st.radius}"); Slider(st.radius.toFloat(), { v -> updSt { it.copy(radius = v.toInt()) } }, valueRange = 0f..20f)
                    Text("Отступ: ${st.pad}"); Slider(st.pad.toFloat(), { v -> updSt { it.copy(pad = v.toInt()) } }, valueRange = 4f..18f)
                    Text("Толщина границ: ${st.borderWidth}px"); Slider(st.borderWidth.toFloat(), { v -> updSt { it.copy(borderWidth = v.toInt()) } }, valueRange = 0f..6f)
                    Text("Карточка: ${st.cardOpacity}%"); Slider(st.cardOpacity.toFloat(), { v -> updSt { it.copy(cardOpacity = v.toInt()) } }, valueRange = 0f..100f)
                    Text("Клетки: ${st.cellsOpacity}%"); Slider(st.cellsOpacity.toFloat(), { v -> updSt { it.copy(cellsOpacity = v.toInt()) } }, valueRange = 10f..100f)
                    Text("Фон: ${st.bgOpacity}%"); Slider(st.bgOpacity.toFloat(), { v -> updSt { it.copy(bgOpacity = v.toInt()) } }, valueRange = 0f..100f)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onPickImage) { Text("Фото фона") }
                        if (st.bgImage.isNotEmpty()) TextButton({ updSt { it.copy(bgImage = "") } }) { Text("Убрать") }
                    }
                }
                if (tab == 1) {
                    Text("Верхняя строка (${st.headFontSize}px)", color = c.accent, fontSize = 12.sp)
                    Slider(st.headFontSize.toFloat(), { v -> updSt { it.copy(headFontSize = v.toInt()) } }, valueRange = 10f..24f)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("left" to "Л", "center" to "Ц", "right" to "П").forEach { (a, l) ->
                            FilterChip(st.headAlign == a, { updSt { it.copy(headAlign = a) } }, { Text(l) })
                        }
                        FilterChip(st.headBold, { updSt { it.copy(headBold = !it.headBold) } }, { Text("Ж") })
                        FilterChip(st.headCaps, { updSt { it.copy(headCaps = !it.headCaps) } }, { Text("CAPS") })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Первый столбец", color = c.accent, modifier = Modifier.weight(1f), fontSize = 12.sp)
                        Switch(st.col1Styled, { v -> updSt { it.copy(col1Styled = v) } })
                    }
                    if (st.col1Styled) {
                        Slider(st.col1FontSize.toFloat(), { v -> updSt { it.copy(col1FontSize = v.toInt()) } }, valueRange = 10f..22f)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("left" to "Л", "center" to "Ц", "right" to "П").forEach { (a, l) ->
                                FilterChip(st.col1Align == a, { updSt { it.copy(col1Align = a) } }, { Text(l) })
                            }
                            FilterChip(st.col1Bold, { updSt { it.copy(col1Bold = !it.col1Bold) } }, { Text("Ж") })
                            FilterChip(st.col1Caps, { updSt { it.copy(col1Caps = !it.col1Caps) } }, { Text("CAPS") })
                        }
                    }
                    Text("Клетки (${st.cellFontSize}px)", color = c.accent, fontSize = 12.sp)
                    Slider(st.cellFontSize.toFloat(), { v -> updSt { it.copy(cellFontSize = v.toInt()) } }, valueRange = 10f..22f)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("left" to "Л", "center" to "Ц", "right" to "П").forEach { (a, l) ->
                            FilterChip(st.align == a, { updSt { it.copy(align = a) } }, { Text(l) })
                        }
                        FilterChip(st.zebra, { updSt { it.copy(zebra = !it.zebra) } }, { Text("Зебра") })
                    }
                }
                if (tab == 2) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Цвета темы меню", modifier = Modifier.weight(1f), color = c.text)
                        Switch(st.useMenuColors, { v -> updSt { it.copy(useMenuColors = v) } })
                    }
                    listOf(9 to "Цвет границ", 7 to "Цвет текста ячеек", 6 to "Заливка ячеек", 8 to "Заливка зебры",
                        2 to "Фон шапки", 3 to "Текст шапки", 4 to "Фон 1 стб", 5 to "Текст 1 стб", 1 to "Карточка", 0 to "Фон блока").forEach { (idx, lbl) ->
                        val hex = tcGet(st.colors, idx)
                        Row(Modifier.fillMaxWidth().clickable { cpIdx = idx }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)).background(parseHexColor(hex)).border(1.dp, c.border, RoundedCornerShape(6.dp)))
                            Text(lbl, modifier = Modifier.weight(1f), fontSize = 13.sp, color = c.text)
                            Text(hex, fontSize = 11.sp, color = c.textMuted)
                        }
                    }
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ onUpdate(data.copy(rows = data.rows.map { r -> r.map { "" } })) }) { Text("Очистить") }
                    OutlinedButton({ updSt { TableStyle() } }) { Text("Сброс") }
                }
            }
        } },
        confirmButton = { Button(onDismiss) { Text("Готово") } }
    )
    cpIdx?.let { idx -> ColorPickerDialog("Цвет таблицы", tcGet(st.colors, idx), true, false, null, { hx -> updSt { it.copy(useMenuColors = false, colors = tcSet(it.colors, idx, hx)) }; cpIdx = null }, { cpIdx = null }) }
}
private fun tcGet(x: TableColors, i: Int) = listOf(x.bg,x.card,x.headBg,x.headText,x.col1Bg,x.col1Text,x.cellBg,x.cellText,x.cellAlt,x.border)[i]
private fun tcSet(x: TableColors, i: Int, v: String) = when (i) {
    0 -> x.copy(bg = v); 1 -> x.copy(card = v); 2 -> x.copy(headBg = v); 3 -> x.copy(headText = v); 4 -> x.copy(col1Bg = v)
    5 -> x.copy(col1Text = v); 6 -> x.copy(cellBg = v); 7 -> x.copy(cellText = v); 8 -> x.copy(cellAlt = v); else -> x.copy(border = v)
}
