package com.blnotes.app.ui.components
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.blnotes.app.model.*
import com.blnotes.app.ui.theme.*
import java.io.File

@Composable
private fun rememberBlinkingCursor(col: Color): Brush {
    val tr = rememberInfiniteTransition(label = "cur")
    val a by tr.animateFloat(1f, 0.1f, infiniteRepeatable(tween(460), RepeatMode.Reverse), label = "ca")
    return SolidColor(col.copy(alpha = a))
}
@Composable
fun rememberTableBg(src: String): ImageBitmap? = remember(src) {
    if (src.isBlank()) null else runCatching {
        if (src.startsWith("data:image")) {
            val b = Base64.decode(src.substringAfter(","), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()
        } else File(src).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath)?.asImageBitmap() }
    }.getOrNull()
}
@Composable
fun CreateTableDialog(onDismiss: () -> Unit, onCreate: (TableData) -> Unit) {
    val c = LocalBlColors.current
    var title by remember { mutableStateOf("Таблица") }
    var rows by remember { mutableIntStateOf(3) }; var cols by remember { mutableIntStateOf(3) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.surface, titleContentColor = c.text,
        title = { Text("Создать таблицу") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(title, { title = it }, label = { Text("Название") }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(2 to 2, 3 to 3, 4 to 3, 5 to 4, 6 to 4).forEach { (r, cl) ->
                    FilterChip(rows == r && cols == cl, { rows = r; cols = cl }, { Text("${r}×${cl}") })
                }
            }
            Text("Строки: $rows (1–50)"); Slider(rows.toFloat(), { rows = it.toInt().coerceIn(1, 50) }, valueRange = 1f..50f)
            Text("Столбцы: $cols (1–20)"); Slider(cols.toFloat(), { cols = it.toInt().coerceIn(1, 20) }, valueRange = 1f..20f)
        } },
        confirmButton = { Button({
            onCreate(TableData(title.ifBlank { "Таблица" }, (1..cols).map { "Стб $it" }, List(rows) { List(cols) { "" } }, List(cols) { 110 }))
        }) { Text("Создать") } },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } }
    )
}
@Composable
private fun TblChip(txt: String, active: Boolean = false, onClick: () -> Unit) {
    val c = LocalBlColors.current
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(if (active) c.accent else c.surfaceAlt).clickable(onClick = onClick)
        .padding(horizontal = 7.dp, vertical = 4.dp)) { Text(txt, color = if (active) c.accentContrast else c.text, fontSize = 11.sp, fontWeight = FontWeight.Medium) }
}
private fun stepDeleteTable(d: TableData, hi: Pair<Int, Int>?, setHi: (Pair<Int, Int>?) -> Unit,
    onUpdate: (TableData) -> Unit, onDelete: () -> Unit) {
    for (r in d.rows.lastIndex downTo 0) for (c in d.headers.lastIndex downTo 0) {
        if (d.rows[r][c].isNotEmpty()) {
            if (hi != r to c) { setHi(r to c); return }
            setHi(null); val nr = d.rows.mapIndexed { ri, row -> if (ri == r) row.mapIndexed { ci, v -> if (ci == c) "" else v } else row }
            onUpdate(d.copy(rows = nr)); return
        }
    }
    setHi(null)
    if (d.rows.size > 1) { onUpdate(d.copy(rows = d.rows.dropLast(1))); return }
    if (d.headers.size > 1 && d.headers.last().isEmpty()) {
        onUpdate(d.copy(headers = d.headers.dropLast(1), rows = d.rows.map { it.dropLast(1) }, colWidths = d.colWidths.dropLast(1))); return
    }
    for (c in d.headers.lastIndex downTo 0) if (d.headers[c].isNotEmpty()) {
        onUpdate(d.copy(headers = d.headers.mapIndexed { i, v -> if (i == c) "" else v })); return
    }
    onDelete()
}
private fun textAlignOf(a: String) = when (a) { "center" -> TextAlign.Center; "right" -> TextAlign.End; else -> TextAlign.Start }
@Composable
fun TableWidget(data: TableData, editable: Boolean, onUpdate: (TableData) -> Unit,
    onDelete: () -> Unit, onExportCsv: () -> Unit, onOpenSettings: () -> Unit) {
    val c = LocalBlColors.current; var hiCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }; var focCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }; var multiMode by remember { mutableStateOf(false) }
    var selCells by remember { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }; var cellDlg by remember { mutableStateOf<Set<Pair<Int, Int>>?>(null) }
    val st = data.style; val tc = st.colors
    val cardBg = (if (st.useMenuColors) c.surface else parseHexColor(tc.card)).copy(alpha = st.cardOpacity / 100f)
    val outerBg = (if (st.useMenuColors) c.bg else parseHexColor(tc.bg)).copy(alpha = st.bgOpacity / 100f)
    val borderC = if (st.useMenuColors) c.border else parseHexColor(tc.border)
    val bgImg = rememberTableBg(st.bgImage); val shape = RoundedCornerShape(st.radius.dp)
    Surface(shape = shape, color = outerBg, shadowElevation = if (st.volume == "raised") st.depth.dp else 0.dp,
        border = BorderStroke(st.borderWidth.dp, borderC), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Box {
            if (bgImg != null) Image(bgImg, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize().clip(shape), alpha = st.bgOpacity / 100f)
            Column(Modifier.background(cardBg).padding(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${data.title} (${data.rows.size}×${data.headers.size})", color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    if (editable) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TblChip("+Стр") { if (data.rows.size < 50) onUpdate(data.copy(rows = data.rows + listOf(List(data.headers.size) { "" }))) }
                        TblChip("-Стр") { if (data.rows.size > 1) onUpdate(data.copy(rows = data.rows.dropLast(1))) }
                        TblChip("+Стб") { if (data.headers.size < 20) onUpdate(data.copy(headers = data.headers + "Стб ${data.headers.size + 1}",
                            rows = data.rows.map { it + "" }, colWidths = data.colWidths + 110)) }
                        TblChip("-Стб") { if (data.headers.size > 1) onUpdate(data.copy(headers = data.headers.dropLast(1),
                            rows = data.rows.map { it.dropLast(1) }, colWidths = data.colWidths.dropLast(1))) }
                    }
                }
                if (editable) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TblChip("CSV", onClick = onExportCsv); TblChip("⌫ Яч.") { stepDeleteTable(data, hiCell, { hiCell = it }, onUpdate, onDelete) }
                    TblChip(if (multiMode) "✓ Выдел. (${selCells.size})" else "☑ Выдел.", multiMode) {
                        multiMode = !multiMode; if (!multiMode) selCells = emptySet() else focCell?.let { selCells = setOf(it) }
                    }
                    val tgtCnt = if (multiMode && selCells.isNotEmpty()) selCells.size else 1
                    TblChip("🎨 ($tgtCnt)") { cellDlg = if (multiMode && selCells.isNotEmpty()) selCells else setOf(focCell ?: (0 to 0)) }
                    TblChip("⚙", onClick = onOpenSettings); TblChip("🗑", onClick = onDelete)
                }
                if (editable && multiMode) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TblChip("Диапазон") { if (selCells.size >= 2) {
                        val r1 = selCells.minOf { it.first }; val r2 = selCells.maxOf { it.first }
                        val c1 = selCells.minOf { it.second }; val c2 = selCells.maxOf { it.second }
                        selCells = (r1..r2).flatMap { rr -> (c1..c2).map { cc -> rr to cc } }.toSet()
                    } }
                    TblChip("Все") { selCells = (-1 until data.rows.size).flatMap { rr -> data.headers.indices.map { cc -> rr to cc } }.toSet() }
                    TblChip("Очист.") { if (selCells.isNotEmpty()) onUpdate(data.copy(
                        headers = data.headers.mapIndexed { ci, v -> if ((-1 to ci) in selCells) "" else v },
                        rows = data.rows.mapIndexed { ri, rr -> rr.mapIndexed { ci, v -> if ((ri to ci) in selCells) "" else v } })) }
                    TblChip("Сброс") { selCells = emptySet() }
                }
                val curBrush = rememberBlinkingCursor(c.accent)
                Column(Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState())) {
                    val hBg = (if (st.useMenuColors) c.surfaceAlt else parseHexColor(tc.headBg)).copy(alpha = st.cellsOpacity / 100f)
                    val hTxt = if (st.useMenuColors) c.text else parseHexColor(tc.headText)
                    Row { data.headers.forEachIndexed { ci, h ->
                        val w = data.colWidths.getOrElse(ci) { 110 }.dp; val cs = data.cellStyles["-1,$ci"]
                        val fBg = cs?.bg?.let { parseHexColor(it) } ?: hBg; val fTxt = cs?.text?.let { parseHexColor(it) } ?: hTxt
                        val isSel = multiMode && (-1 to ci) in selCells; val isFoc = editable && !multiMode && focCell == (-1 to ci)
                        Box(Modifier.width(w).background(fBg).then(if (isSel) Modifier.background(c.accent.copy(0.22f)) else Modifier)
                            .border(if (isSel || isFoc) 2.dp else 0.5.dp, if (isSel || isFoc) c.accent else borderC)
                            .clickable(enabled = editable && multiMode) { val p = -1 to ci; selCells = if (p in selCells) selCells - p else selCells + p }.padding(st.pad.dp)) {
                            BasicTextField(if (st.headCaps) h.uppercase() else h, { nv -> if (editable) onUpdate(data.copy(headers = data.headers.mapIndexed { i, v -> if (i == ci) nv else v })) },
                                enabled = !multiMode, readOnly = !editable, cursorBrush = curBrush, textStyle = TextStyle(color = fTxt, fontSize = (cs?.fontSize ?: st.headFontSize).sp,
                                    fontWeight = if (cs?.bold ?: st.headBold) FontWeight.Bold else FontWeight.Normal,
                                    fontStyle = if (cs?.italic == true) FontStyle.Italic else FontStyle.Normal, textAlign = textAlignOf(cs?.align ?: st.headAlign)),
                                modifier = Modifier.fillMaxWidth().padding(end = 6.dp).onFocusChanged { if (it.isFocused) focCell = -1 to ci })
                            if (editable && !multiMode) Box(Modifier.align(Alignment.CenterEnd).width(8.dp).height(22.dp)
                                .pointerInput(ci) { detectHorizontalDragGestures { _, dx ->
                                    val nw = data.colWidths.toMutableList(); while (nw.size <= ci) nw.add(110)
                                    nw[ci] = (nw[ci] + (dx / density).toInt()).coerceIn(60, 420); onUpdate(data.copy(colWidths = nw))
                                } }.background(borderC.copy(alpha = 0.5f)))
                        }
                    } }
                    data.rows.forEachIndexed { ri, row ->
                        Row { row.forEachIndexed { ci, cell ->
                            val w = data.colWidths.getOrElse(ci) { 110 }.dp; val isCol1 = ci == 0 && st.col1Styled
                            val cBg = when { isCol1 -> if (st.useMenuColors) c.surfaceAlt else parseHexColor(tc.col1Bg)
                                st.zebra && ri % 2 == 1 -> if (st.useMenuColors) c.surfaceAlt.copy(alpha = 0.5f) else parseHexColor(tc.cellAlt)
                                else -> if (st.useMenuColors) c.surface else parseHexColor(tc.cellBg) }.copy(alpha = st.cellsOpacity / 100f)
                            val cTxt = if (isCol1) (if (st.useMenuColors) c.text else parseHexColor(tc.col1Text)) else (if (st.useMenuColors) c.text else parseHexColor(tc.cellText))
                            val cs = data.cellStyles["$ri,$ci"]; val isHi = hiCell == ri to ci
                            val isSel = multiMode && (ri to ci) in selCells; val isFoc = editable && !multiMode && focCell == ri to ci
                            val fBg = cs?.bg?.let { parseHexColor(it) } ?: cBg; val fTxt = cs?.text?.let { parseHexColor(it) } ?: cTxt
                            val bdr = when { isHi -> c.danger; isSel || isFoc -> c.accent; else -> borderC }; val bw = if (isHi || isSel || isFoc) 2.dp else 0.5.dp
                            Box(Modifier.width(w).background(fBg).then(if (isSel) Modifier.background(c.accent.copy(0.22f)) else Modifier).border(bw, bdr)
                                .clickable(enabled = editable && multiMode) { val p = ri to ci; selCells = if (p in selCells) selCells - p else selCells + p }.padding(st.pad.dp)) {
                                BasicTextField(if (isCol1 && st.col1Caps) cell.uppercase() else cell, { nv -> if (editable) { hiCell = null
                                    onUpdate(data.copy(rows = data.rows.mapIndexed { r2, rr -> if (r2 == ri) rr.mapIndexed { c2, vv -> if (c2 == ci) nv else vv } else rr }))
                                } }, enabled = !multiMode, readOnly = !editable, cursorBrush = curBrush, textStyle = TextStyle(color = fTxt,
                                    fontSize = (cs?.fontSize ?: if (isCol1) st.col1FontSize else st.cellFontSize).sp,
                                    fontWeight = if (cs?.bold == true || (cs?.bold == null && isCol1 && st.col1Bold)) FontWeight.Bold else FontWeight.Normal,
                                    fontStyle = if (cs?.italic == true) FontStyle.Italic else FontStyle.Normal,
                                    textAlign = textAlignOf(cs?.align ?: if (isCol1) st.col1Align else st.align)),
                                    modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) focCell = ri to ci })
                            }
                        } }
                    }
                }
            }
        }
    }
    cellDlg?.let { targets ->
        val firstKey = targets.first().let { "${it.first},${it.second}" }
        val sample = data.cellStyles[firstKey] ?: CellStyle(); var cpMode by remember { mutableStateOf<String?>(null) }
        val ttl = if (targets.size > 1) "Выделено ячеек: ${targets.size}" else targets.first().let { if (it.first == -1) "Шапка, стб ${it.second+1}" else "Ячейка [${it.first+1}, ${it.second+1}]" }
        fun updAll(fn: (CellStyle) -> CellStyle) {
            val m = data.cellStyles.toMutableMap(); targets.forEach { (r, col) -> val k = "$r,$col"; m[k] = fn(m[k] ?: CellStyle()) }
            onUpdate(data.copy(cellStyles = m))
        }
        AlertDialog(onDismissRequest = { cellDlg = null }, containerColor = c.surface, titleContentColor = c.text, title = { Text(ttl) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton({ cpMode = "bg" }, Modifier.weight(1f)) { Text("Заливка", fontSize = 12.sp) }
                    OutlinedButton({ cpMode = "txt" }, Modifier.weight(1f)) { Text("Цвет текста", fontSize = 12.sp) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(sample.bold == true, { updAll { it.copy(bold = !(sample.bold == true)) } }, { Text("Ж") })
                    FilterChip(sample.italic == true, { updAll { it.copy(italic = !(sample.italic == true)) } }, { Text("К") })
                    listOf("left" to "Л", "center" to "Ц", "right" to "П").forEach { (a, l) ->
                        FilterChip(sample.align == a, { updAll { it.copy(align = a) } }, { Text(l) }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Шрифт: ${sample.fontSize ?: st.cellFontSize}px", color = c.text, modifier = Modifier.weight(1f), fontSize = 12.sp)
                    OutlinedButton({ updAll { it.copy(fontSize = ((it.fontSize ?: st.cellFontSize) - 1).coerceIn(9, 28)) } }) { Text("-") }
                    OutlinedButton({ updAll { it.copy(fontSize = ((it.fontSize ?: st.cellFontSize) + 1).coerceIn(9, 28)) } }) { Text("+") }
                }
                if (targets.size == 1) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val (r0, c0) = targets.first()
                    OutlinedButton({ val m = data.cellStyles.toMutableMap(); data.headers.indices.forEach { m["$r0,$it"] = sample }; onUpdate(data.copy(cellStyles = m)) }, Modifier.weight(1f)) { Text("Вся строка", fontSize = 11.sp) }
                    OutlinedButton({ val m = data.cellStyles.toMutableMap(); (-1 until data.rows.size).forEach { m["$it,$c0"] = sample }; onUpdate(data.copy(cellStyles = m)) }, Modifier.weight(1f)) { Text("Весь столбец", fontSize = 11.sp) }
                }
                TextButton({ val keys = targets.map { "${it.first},${it.second}" }.toSet(); onUpdate(data.copy(cellStyles = data.cellStyles - keys)); cellDlg = null }) { Text("Сбросить стиль", color = c.danger) }
            } }, confirmButton = { TextButton({ cellDlg = null }) { Text("Готово") } })
        cpMode?.let { md -> ColorPickerDialog(if (md == "bg") "Заливка ($ttl)" else "Текст ($ttl)", (if (md == "bg") sample.bg else sample.text) ?: "#222936", true, true,
            { updAll { if (md == "bg") it.copy(bg = null) else it.copy(text = null) }; cpMode = null },
            { hx -> updAll { if (md == "bg") it.copy(bg = hx) else it.copy(text = hx) }; cpMode = null }, { cpMode = null }) }
    }
}
