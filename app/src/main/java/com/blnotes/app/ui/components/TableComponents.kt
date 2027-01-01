package com.blnotes.app.ui.components
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.blnotes.app.model.*
import com.blnotes.app.ui.theme.*
import java.io.File
import kotlin.math.*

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
private fun TblChip(txt: String, onClick: () -> Unit) {
    val c = LocalBlColors.current
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(c.surfaceAlt).clickable(onClick = onClick)
        .padding(horizontal = 7.dp, vertical = 4.dp)) { Text(txt, color = c.text, fontSize = 11.sp, fontWeight = FontWeight.Medium) }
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
private data class RectSel(val r1: Int, val r2: Int, val c1: Int, val c2: Int) {
    fun contains(r: Int, c: Int) = r in r1..r2 && c in c1..c2
    fun cells() = (r1..r2).flatMap { r -> (c1..c2).map { c -> r to c } }
    fun count() = (r2 - r1 + 1) * (c2 - c1 + 1)
}
@Composable
fun TableWidget(data: TableData, editable: Boolean, onUpdate: (TableData) -> Unit,
    onDelete: () -> Unit, onExportCsv: () -> Unit, onOpenSettings: () -> Unit) {
    val c = LocalBlColors.current; val dens = LocalDensity.current.density; var hiCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var sel by remember { mutableStateOf(RectSel(0, 0, 0, 0)) }; var anchor by remember { mutableStateOf(0 to 0) }
    var cpMode by remember { mutableStateOf<String?>(null) }; var boxOrigin by remember { mutableStateOf(Offset.Zero) }
    val rowBounds = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }; val colBounds = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val st = data.style; val tc = st.colors; val bgImg = rememberTableBg(st.bgImage); val shape = RoundedCornerShape(st.radius.dp)
    val cardBg = (if (st.useMenuColors) c.surface else parseHexColor(tc.card)).copy(alpha = st.cardOpacity / 100f)
    val outerBg = (if (st.useMenuColors) c.bg else parseHexColor(tc.bg)).copy(alpha = st.bgOpacity / 100f)
    val borderC = if (st.useMenuColors) c.border else parseHexColor(tc.border)
    fun updSel(fn: (CellStyle) -> CellStyle) { val m = data.cellStyles.toMutableMap(); sel.cells().forEach { (r, cl) -> val k = "$r,$cl"; m[k] = fn(m[k] ?: CellStyle()) }; onUpdate(data.copy(cellStyles = m)) }
    val sample = data.cellStyles["${sel.r1},${sel.c1}"] ?: CellStyle()
    Surface(shape = shape, color = outerBg, shadowElevation = if (st.volume == "raised") st.depth.dp else 0.dp,
        border = BorderStroke(st.borderWidth.dp, borderC), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Box { if (bgImg != null) Image(bgImg, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize().clip(shape), alpha = st.bgOpacity / 100f)
            Column(Modifier.background(cardBg).padding(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${data.title} (${data.rows.size}×${data.headers.size}) • выд. ${sel.count()}", color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    if (editable) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TblChip("+Стр") { if (data.rows.size < 50) onUpdate(data.copy(rows = data.rows + listOf(List(data.headers.size) { "" }))) }
                        TblChip("-Стр") { if (data.rows.size > 1) onUpdate(data.copy(rows = data.rows.dropLast(1))) }
                        TblChip("+Стб") { if (data.headers.size < 20) onUpdate(data.copy(headers = data.headers + "Стб ${data.headers.size + 1}", rows = data.rows.map { it + "" }, colWidths = data.colWidths + 110)) }
                        TblChip("-Стб") { if (data.headers.size > 1) onUpdate(data.copy(headers = data.headers.dropLast(1), rows = data.rows.map { it.dropLast(1) }, colWidths = data.colWidths.dropLast(1))) }
                    }
                }
                if (editable) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TblChip("🎨 Зал.") { cpMode = if (cpMode == "bg") null else "bg" }; TblChip("A Текст") { cpMode = if (cpMode == "txt") null else "txt" }
                    TblChip("Ж") { updSel { it.copy(bold = !(sample.bold == true)) } }; TblChip("К") { updSel { it.copy(italic = !(sample.italic == true)) } }
                    TblChip("Л") { updSel { it.copy(align = "left") } }; TblChip("Ц") { updSel { it.copy(align = "center") } }; TblChip("П") { updSel { it.copy(align = "right") } }
                    TblChip("A-") { updSel { it.copy(fontSize = ((it.fontSize ?: st.cellFontSize) - 1).coerceIn(9, 28)) } }; TblChip("A+") { updSel { it.copy(fontSize = ((it.fontSize ?: st.cellFontSize) + 1).coerceIn(9, 28)) } }
                    TblChip("Стб") { sel = RectSel(-1, data.rows.lastIndex, sel.c1, sel.c2) }
                    TblChip("Очист.") { val cs = sel.cells().toSet(); onUpdate(data.copy(headers = data.headers.mapIndexed { ci, v -> if ((-1 to ci) in cs) "" else v }, rows = data.rows.mapIndexed { ri, rr -> rr.mapIndexed { ci, v -> if ((ri to ci) in cs) "" else v } })) }
                    TblChip("CSV", onExportCsv); TblChip("⌫ Яч.") { stepDeleteTable(data, hiCell, { hiCell = it }, onUpdate, onDelete) }; TblChip("⚙", onOpenSettings); TblChip("🗑", onDelete)
                }
                val curBrush = rememberBlinkingCursor(c.accent)
                Box(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState())) {
                    Box(Modifier.onGloballyPositioned { boxOrigin = it.positionInRoot() }) {
                        Column {
                            val hBg = (if (st.useMenuColors) c.surfaceAlt else parseHexColor(tc.headBg)).copy(alpha = st.cellsOpacity / 100f)
                            val hTxt = if (st.useMenuColors) c.text else parseHexColor(tc.headText)
                            Row(Modifier.onGloballyPositioned { val p = it.positionInRoot() - boxOrigin; rowBounds[-1] = p.y to (p.y + it.size.height) }) {
                                Box(Modifier.width(24.dp).background(c.surfaceAlt).border(0.5.dp, borderC)
                                    .clickable(enabled = editable) { anchor = -1 to 0; sel = RectSel(-1, -1, 0, data.headers.lastIndex) }.padding(vertical = st.pad.dp), Alignment.Center) {
                                    Text("Ш", color = c.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                                data.headers.forEachIndexed { ci, h ->
                                    val w = data.colWidths.getOrElse(ci) { 110 }.dp; val cs = data.cellStyles["-1,$ci"]
                                    val fBg = cs?.bg?.let { parseHexColor(it) } ?: hBg; val fTxt = cs?.text?.let { parseHexColor(it) } ?: hTxt
                                    val inSel = editable && sel.contains(-1, ci)
                                    Box(Modifier.width(w).onGloballyPositioned { val p = it.positionInRoot() - boxOrigin; colBounds[ci] = p.x to (p.x + it.size.width) }
                                        .background(fBg).then(if (inSel) Modifier.background(c.accent.copy(0.16f)) else Modifier).border(0.5.dp, borderC).padding(st.pad.dp)) {
                                        BasicTextField(if (st.headCaps) h.uppercase() else h, { nv -> if (editable) onUpdate(data.copy(headers = data.headers.mapIndexed { i, v -> if (i == ci) nv else v })) },
                                            readOnly = !editable, cursorBrush = curBrush, textStyle = TextStyle(color = fTxt, fontSize = (cs?.fontSize ?: st.headFontSize).sp,
                                                fontWeight = if (cs?.bold ?: st.headBold) FontWeight.Bold else FontWeight.Normal,
                                                fontStyle = if (cs?.italic == true) FontStyle.Italic else FontStyle.Normal, textAlign = textAlignOf(cs?.align ?: st.headAlign)),
                                            modifier = Modifier.fillMaxWidth().padding(end = 6.dp).onFocusChanged { if (it.isFocused) { anchor = -1 to ci; sel = RectSel(-1, -1, ci, ci) } })
                                        if (editable) Box(Modifier.align(Alignment.CenterEnd).width(8.dp).height(22.dp)
                                            .pointerInput(ci) { detectHorizontalDragGestures { _, dx -> val nw = data.colWidths.toMutableList(); while (nw.size <= ci) nw.add(110)
                                                nw[ci] = (nw[ci] + (dx / density).toInt()).coerceIn(60, 420); onUpdate(data.copy(colWidths = nw)) } }.background(borderC.copy(alpha = 0.5f)))
                                    }
                                }
                            }
                            data.rows.forEachIndexed { ri, row ->
                                Row(Modifier.onGloballyPositioned { val p = it.positionInRoot() - boxOrigin; rowBounds[ri] = p.y to (p.y + it.size.height) }) {
                                    Box(Modifier.width(24.dp).background(c.surfaceAlt).border(0.5.dp, borderC)
                                        .clickable(enabled = editable) { anchor = ri to 0; sel = RectSel(ri, ri, 0, data.headers.lastIndex) }.padding(vertical = st.pad.dp), Alignment.Center) {
                                        Text("${ri + 1}", color = c.textMuted, fontSize = 10.sp)
                                    }
                                    row.forEachIndexed { ci, cell ->
                                        val w = data.colWidths.getOrElse(ci) { 110 }.dp; val isCol1 = ci == 0 && st.col1Styled
                                        val cBg = when { isCol1 -> if (st.useMenuColors) c.surfaceAlt else parseHexColor(tc.col1Bg)
                                            st.zebra && ri % 2 == 1 -> if (st.useMenuColors) c.surfaceAlt.copy(alpha = 0.5f) else parseHexColor(tc.cellAlt)
                                            else -> if (st.useMenuColors) c.surface else parseHexColor(tc.cellBg) }.copy(alpha = st.cellsOpacity / 100f)
                                        val cTxt = if (isCol1) (if (st.useMenuColors) c.text else parseHexColor(tc.col1Text)) else (if (st.useMenuColors) c.text else parseHexColor(tc.cellText))
                                        val cs = data.cellStyles["$ri,$ci"]; val isHi = hiCell == ri to ci; val inSel = editable && sel.contains(ri, ci)
                                        val fBg = cs?.bg?.let { parseHexColor(it) } ?: cBg; val fTxt = cs?.text?.let { parseHexColor(it) } ?: cTxt
                                        Box(Modifier.width(w).background(fBg).then(if (inSel) Modifier.background(c.accent.copy(0.16f)) else Modifier)
                                            .border(if (isHi) 2.dp else 0.5.dp, if (isHi) c.danger else borderC).padding(st.pad.dp)) {
                                            BasicTextField(if (isCol1 && st.col1Caps) cell.uppercase() else cell, { nv -> if (editable) { hiCell = null
                                                onUpdate(data.copy(rows = data.rows.mapIndexed { r2, rr -> if (r2 == ri) rr.mapIndexed { c2, vv -> if (c2 == ci) nv else vv } else rr }))
                                            } }, readOnly = !editable, cursorBrush = curBrush, textStyle = TextStyle(color = fTxt,
                                                fontSize = (cs?.fontSize ?: if (isCol1) st.col1FontSize else st.cellFontSize).sp,
                                                fontWeight = if (cs?.bold == true || (cs?.bold == null && isCol1 && st.col1Bold)) FontWeight.Bold else FontWeight.Normal,
                                                fontStyle = if (cs?.italic == true) FontStyle.Italic else FontStyle.Normal,
                                                textAlign = textAlignOf(cs?.align ?: if (isCol1) st.col1Align else st.align)),
                                                modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) { anchor = ri to ci; sel = RectSel(ri, ri, ci, ci) } })
                                        }
                                    }
                                }
                            }
                        }
                        val rb1 = rowBounds[sel.r1]; val rb2 = rowBounds[sel.r2]; val cb1 = colBounds[sel.c1]; val cb2 = colBounds[sel.c2]
                        if (editable && rb1 != null && rb2 != null && cb1 != null && cb2 != null) {
                            val lx = cb1.first; val ty = rb1.first; val rx = cb2.second; val by = rb2.second
                            Box(Modifier.offset { IntOffset(lx.toInt(), ty.toInt()) }.size(((rx - lx) / dens).dp, ((by - ty) / dens).dp).border(2.dp, c.accent))
                            var sx by remember { mutableFloatStateOf(0f) }; var sy by remember { mutableFloatStateOf(0f) }
                            var ax by remember { mutableFloatStateOf(0f) }; var ay by remember { mutableFloatStateOf(0f) }
                            Box(Modifier.offset { IntOffset((rx - 9f * dens).toInt(), (by - 9f * dens).toInt()) }.size(18.dp)
                                .clip(CircleShape).background(c.accent).border(2.dp, Color.White, CircleShape)
                                .pointerInput(anchor) { detectDragGestures(
                                    onDragStart = { sx = rx - 4f; sy = by - 4f; ax = 0f; ay = 0f },
                                    onDrag = { _, d -> ax += d.x; ay += d.y
                                        val px = sx + ax; val py = sy + ay
                                        val tr = rowBounds.entries.minByOrNull { (_, v) -> if (py in v.first..v.second) 0f else min(abs(py-v.first), abs(py-v.second)) }?.key ?: sel.r2
                                        val tc = colBounds.entries.minByOrNull { (_, v) -> if (px in v.first..v.second) 0f else min(abs(px-v.first), abs(px-v.second)) }?.key ?: sel.c2
                                        sel = RectSel(min(anchor.first, tr), max(anchor.first, tr), min(anchor.second, tc), max(anchor.second, tc))
                                    }) })
                        }
                    }
                }
                cpMode?.let { md -> InlineColorPanel(if (md == "bg") "Заливка (${sel.count()})" else "Текст (${sel.count()})",
                    (if (md == "bg") sample.bg else sample.text) ?: "#2563EB",
                    { hx -> updSel { if (md == "bg") it.copy(bg = hx) else it.copy(text = hx) } },
                    { updSel { if (md == "bg") it.copy(bg = null) else it.copy(text = null) }; cpMode = null },
                    { cpMode = null }) }
            }
        }
    }
}
