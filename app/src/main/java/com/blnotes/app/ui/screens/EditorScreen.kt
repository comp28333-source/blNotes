package com.blnotes.app.ui.screens
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.blnotes.app.NotesViewModel
import com.blnotes.app.html.HtmlCodec
import com.blnotes.app.model.*
import com.blnotes.app.ui.components.*
import com.blnotes.app.ui.theme.*

private fun fontFamilyOf(f: String) = when (f) { "serif" -> FontFamily.Serif; "monospace" -> FontFamily.Monospace; else -> FontFamily.SansSerif }
private fun blockAlignOf(a: String) = when (a) { "center" -> TextAlign.Center; "right" -> TextAlign.End; else -> TextAlign.Start }
private fun buildRichAnnotated(text: String, spans: List<TextSpanInfo>, linkColor: Color, addLinks: Boolean): AnnotatedString = buildAnnotatedString {
    append(text)
    spans.forEach { sp ->
        val s = sp.start.coerceIn(0, text.length); val e = sp.end.coerceIn(s, text.length)
        if (s < e) {
            val dec = when {
                sp.underline && sp.strike -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
                sp.underline -> TextDecoration.Underline; sp.strike -> TextDecoration.LineThrough; else -> null
            }
            addStyle(SpanStyle(
                fontWeight = if (sp.bold) FontWeight.Bold else null, fontStyle = if (sp.italic) FontStyle.Italic else null,
                textDecoration = dec, fontFamily = if (sp.code) FontFamily.Monospace else sp.fontFamily?.let { fontFamilyOf(it) },
                color = sp.color?.let { parseHexColor(it) } ?: Color.Unspecified,
                background = sp.bgColor?.let { parseHexColor(it) } ?: if (sp.code) Color(0x33888888) else Color.Unspecified,
                fontSize = sp.fontSize?.sp ?: TextUnit.Unspecified
            ), s, e)
        }
    }
    if (addLinks) Regex("https?://[^\\s<>\"]+").findAll(text).forEach { m ->
        addLink(LinkAnnotation.Url(m.value, TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))), m.range.first, m.range.last + 1)
    }
}
private fun shiftSpans(oldText: String, newText: String, selStart: Int, spans: List<TextSpanInfo>): List<TextSpanInfo> {
    val d = newText.length - oldText.length; if (d == 0) return spans
    val pivot = (selStart - d).coerceAtLeast(0)
    return spans.mapNotNull { sp ->
        val ns = if (sp.start >= pivot) (sp.start + d).coerceIn(0, newText.length) else sp.start.coerceIn(0, newText.length)
        val ne = if (sp.end >= pivot) (sp.end + d).coerceIn(0, newText.length) else sp.end.coerceIn(0, newText.length)
        if (ns < ne) sp.copy(start = ns, end = ne) else null
    }
}
@Composable
private fun FmtBtn(lbl: String, active: Boolean = false, onClick: () -> Unit) {
    val c = LocalBlColors.current
    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(if (active) c.accent else c.surfaceAlt)
        .clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 6.dp)) {
        Text(lbl, color = if (active) c.accentContrast else c.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}
@Composable
private fun FormatBar(
    vm: NotesViewModel, meta: NoteMeta, undoCnt: Int, redoCnt: Int,
    onSpan: ((TextSpanInfo) -> TextSpanInfo) -> Unit, onToggleList: (String) -> Unit,
    onAlign: (String) -> Unit, onAddCheck: () -> Unit, onAddTable: () -> Unit, onColorPick: (Boolean) -> Unit
) {
    val c = LocalBlColors.current
    Surface(color = c.surface, tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                FmtBtn("↶", undoCnt > 0) { vm.undo() }; FmtBtn("↷", redoCnt > 0) { vm.redo() }
                FmtBtn("Ж") { onSpan { it.copy(bold = !it.bold) } }; FmtBtn("К") { onSpan { it.copy(italic = !it.italic) } }
                FmtBtn("Ч") { onSpan { it.copy(underline = !it.underline) } }; FmtBtn("З") { onSpan { it.copy(strike = !it.strike) } }
                FmtBtn("</>") { onSpan { it.copy(code = !it.code) } }
                FmtBtn("☑", onClick = onAddCheck); FmtBtn("•") { onToggleList("ul") }; FmtBtn("1.") { onToggleList("ol") }
                FmtBtn("⊞", onClick = onAddTable)
                FmtBtn("◧") { onAlign("left") }; FmtBtn("◫") { onAlign("center") }; FmtBtn("◨") { onAlign("right") }
                FmtBtn("Tx") { vm.clearActiveFormatting() }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                FmtBtn("A-") { vm.updateActiveMeta { it.copy(baseFontSize = (it.baseFontSize - 2).coerceIn(12, 42)) } }
                Text("${meta.baseFontSize}px", color = c.textMuted, fontSize = 11.sp)
                FmtBtn("A+") { vm.updateActiveMeta { it.copy(baseFontSize = (it.baseFontSize + 2).coerceIn(12, 42)) } }
                FmtBtn(when (meta.baseFontFamily) { "serif" -> "Serif"; "monospace" -> "Mono"; else -> "Sans" }) {
                    val nxt = when (meta.baseFontFamily) { "inherit" -> "serif"; "serif" -> "monospace"; else -> "inherit" }
                    vm.updateActiveMeta { it.copy(baseFontFamily = nxt) }
                }
                FmtBtn("Цвет A") { onColorPick(false) }; FmtBtn("Маркер") { onColorPick(true) }
                NoteBgPresets.forEach { bgHex ->
                    val col = if (bgHex == "theme") c.surfaceAlt else parseHexColor(bgHex)
                    Box(Modifier.size(22.dp).clip(CircleShape).background(col)
                        .border(if (meta.bg == bgHex) 2.dp else 1.dp, if (meta.bg == bgHex) c.accent else c.border, CircleShape)
                        .clickable { vm.updateActiveMeta { it.copy(bg = bgHex) } }, contentAlignment = Alignment.Center) { if (bgHex == "theme") Text("T", fontSize = 10.sp, color = c.textMuted) }
                }
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    vm: NotesViewModel, onExportTxt: (String, String) -> Unit, onExportCsv: (String, String) -> Unit,
    onShareText: (String) -> Unit, onPickTableImage: ((String) -> Unit) -> Unit
) {
    val c = LocalBlColors.current; val clip = LocalClipboardManager.current
    val notes by vm.notes.collectAsState(); val folders by vm.folders.collectAsState()
    val blocks by vm.activeBlocks.collectAsState(); val activeId by vm.activeNoteId.collectAsState()
    val editMode by vm.activeEditMode.collectAsState(); val undoCnt by vm.undoCount.collectAsState(); val redoCnt by vm.redoCount.collectAsState()
    val meta = notes.find { it.id == activeId } ?: return
    val bgC = noteSurfaceColor(meta.bg, c); val txtC = noteTextColor(bgC, c)
    var showFmt by remember { mutableStateOf(true) }; var menuOpen by remember { mutableStateOf(false) }
    var focusedBlockId by remember { mutableStateOf(blocks.firstOrNull()?.id) }
    var selRange by remember { mutableStateOf(TextRange.Zero) }
    var createTblDlg by remember { mutableStateOf(false) }; var tblSettingsId by remember { mutableStateOf<String?>(null) }
    var folderDlgMode by remember { mutableStateOf<String?>(null) }; var pinDlg by remember { mutableStateOf(false) }
    var colorDlgBg by remember { mutableStateOf<Boolean?>(null) }
    Scaffold(containerColor = bgC,
        topBar = { TopAppBar(colors = TopAppBarDefaults.topAppBarColors(containerColor = c.surface),
            navigationIcon = { IconButton({ vm.closeNote() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = c.text) } },
            title = { val fn = folders.find { it.id == meta.folderId }?.name ?: "Без папки"
                Column { Text(fn, color = c.text, fontSize = 14.sp, maxLines = 1); Text("${vm.activePlainText().length} симв.", color = c.textMuted, fontSize = 11.sp) } },
            actions = {
                if (editMode) {
                    IconButton({ showFmt = !showFmt }) { Text("Aa", color = if (showFmt) c.accent else c.text, fontWeight = FontWeight.Bold) }
                    IconButton({ vm.setEditMode(false) }) { Icon(Icons.Default.Check, null, tint = c.accent) }
                } else IconButton({ vm.setEditMode(true) }) { Icon(Icons.Default.Edit, null, tint = c.text) }
                IconButton({ vm.updateActiveMeta { it.copy(pinned = !it.pinned) } }) { Icon(Icons.Default.PushPin, null, tint = if (meta.pinned) c.accent else c.textMuted) }
                IconButton({ vm.updateActiveMeta { it.copy(favorite = !it.favorite) } }) { Icon(if (meta.favorite) Icons.Default.Star else Icons.Default.StarBorder, null, tint = if (meta.favorite) parseHexColor("#F59E0B") else c.textMuted) }
                Box { IconButton({ menuOpen = true }) { Icon(Icons.Default.MoreVert, null, tint = c.text) }
                    DropdownMenu(menuOpen, { menuOpen = false }) {
                        DropdownMenuItem({ Text("Переместить в папку") }, { menuOpen = false; folderDlgMode = "move" })
                        DropdownMenuItem({ Text("Копировать в папку") }, { menuOpen = false; folderDlgMode = "copy" })
                        DropdownMenuItem({ Text("Сохранить в .txt") }, { menuOpen = false; onExportTxt(meta.previewTitle.ifBlank { "note" }, vm.activePlainText()) })
                        DropdownMenuItem({ Text("Копировать текст") }, { menuOpen = false; clip.setText(AnnotatedString(vm.activePlainText())) })
                        DropdownMenuItem({ Text("Очистить форматирование") }, { menuOpen = false; vm.clearActiveFormatting() })
                        DropdownMenuItem({ Text("Защитить паролем...") }, { menuOpen = false; pinDlg = true })
                        DropdownMenuItem({ Text(if (meta.trashedAt == null) "В корзину" else "Восстановить", color = c.danger) },
                            { menuOpen = false; if (meta.trashedAt == null) vm.trashActiveNote() else vm.updateActiveMeta { it.copy(trashedAt = null) } })
                    } }
            }) },
        floatingActionButton = { if (!editMode) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallFloatingActionButton({ onShareText(vm.activePlainText()) }, containerColor = c.surfaceAlt) { Icon(Icons.Default.Share, null, tint = c.text) }
            FloatingActionButton({ vm.setEditMode(true) }, containerColor = c.accent) { Icon(Icons.Default.Edit, null, tint = c.accentContrast) }
        } },
        bottomBar = { if (editMode && showFmt) FormatBar(vm, meta, undoCnt, redoCnt,
            onSpan = { fn -> val bid = focusedBlockId ?: blocks.filterIsInstance<TextBlock>().firstOrNull()?.id
                vm.updateBlocks(blocks.map { b -> if (b is TextBlock && b.id == bid) {
                    val s = if (selRange.length > 0) selRange.min else 0; val e = if (selRange.length > 0) selRange.max else b.text.length
                    if (e > s) b.copy(spans = b.spans + fn(TextSpanInfo(s, e))) else b
                } else b }) },
            onToggleList = { lt -> val bid = focusedBlockId ?: blocks.filterIsInstance<TextBlock>().firstOrNull()?.id
                vm.updateBlocks(blocks.map { if (it is TextBlock && it.id == bid) it.copy(listType = if (it.listType == lt) "none" else lt) else it }) },
            onAlign = { al -> val bid = focusedBlockId ?: blocks.filterIsInstance<TextBlock>().firstOrNull()?.id
                vm.updateBlocks(blocks.map { if (it is TextBlock && it.id == bid) it.copy(align = al) else it }) },
            onAddCheck = { vm.updateBlocks(blocks + ChecklistBlock(HtmlCodec.newId(), listOf(CheckItem(HtmlCodec.newId(), "")))) },
            onAddTable = { createTblDlg = true }, onColorPick = { colorDlgBg = it }) }
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(blocks, key = { _, b -> b.id }) { idx, blk -> when (blk) {
                is TextBlock -> {
                    val prefix = when (blk.listType) { "ul" -> "• "; "ol" -> "${(idx downTo 0).takeWhile { (blocks[it] as? TextBlock)?.listType == "ol" }.size}. "; else -> "" }
                    val ts = TextStyle(color = txtC, fontSize = meta.baseFontSize.sp, fontFamily = fontFamilyOf(meta.baseFontFamily), textAlign = blockAlignOf(blk.align))
                    Row(Modifier.fillMaxWidth()) {
                        if (prefix.isNotEmpty()) Text(prefix, style = ts, modifier = Modifier.padding(end = 4.dp))
                        if (!editMode) Text(buildRichAnnotated(blk.text, blk.spans, c.accent, true), style = ts, modifier = Modifier.weight(1f))
                        else {
                            var tfv by remember(blk.id, blk.text, blk.spans) { mutableStateOf(TextFieldValue(buildRichAnnotated(blk.text, blk.spans, c.accent, false), selRange)) }
                            BasicTextField(tfv, { nv ->
                                focusedBlockId = blk.id; selRange = nv.selection
                                val ns = shiftSpans(blk.text, nv.text, nv.selection.start, blk.spans)
                                tfv = nv; vm.updateBlocks(blocks.map { if (it.id == blk.id) blk.copy(text = nv.text, spans = ns) else it })
                            }, textStyle = ts, modifier = Modifier.weight(1f).fillMaxWidth())
                        }
                    }
                }
                is ChecklistBlock -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    blk.items.forEach { item -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(item.checked, { ch -> vm.updateBlocks(blocks.map {
                            if (it.id == blk.id) blk.copy(items = blk.items.map { x -> if (x.id == item.id) x.copy(checked = ch) else x }) else it }) })
                        val dec = if (item.checked) TextDecoration.LineThrough else TextDecoration.None
                        val ts = TextStyle(color = txtC.copy(alpha = if (item.checked) 0.55f else 1f), fontSize = meta.baseFontSize.sp, textDecoration = dec)
                        if (!editMode) Text(item.text, style = ts, modifier = Modifier.weight(1f))
                        else {
                            BasicTextField(item.text, { nv -> vm.updateBlocks(blocks.map {
                                if (it.id == blk.id) blk.copy(items = blk.items.map { x -> if (x.id == item.id) x.copy(text = nv) else x }) else it }) },
                                textStyle = ts, modifier = Modifier.weight(1f))
                            IconButton({ val rem = blk.items.filterNot { it.id == item.id }
                                vm.updateBlocks(if (rem.isEmpty()) blocks.filterNot { it.id == blk.id } else blocks.map { if (it.id == blk.id) blk.copy(items = rem) else it })
                            }, Modifier.size(28.dp)) { Icon(Icons.Default.Close, null, tint = c.textMuted, modifier = Modifier.size(16.dp)) }
                        }
                    } }
                    if (editMode) TextButton({ vm.updateBlocks(blocks.map { if (it.id == blk.id) blk.copy(items = blk.items + CheckItem(HtmlCodec.newId(), "")) else it }) }) { Text("+ Пункт") }
                }
                is TableBlock -> TableWidget(blk.data, editMode,
                    onUpdate = { nt -> vm.updateBlocks(blocks.map { if (it.id == blk.id) blk.copy(data = nt) else it }) },
                    onDelete = { vm.updateBlocks(blocks.filterNot { it.id == blk.id }.ifEmpty { listOf(TextBlock(HtmlCodec.newId(), "")) }) },
                    onExportCsv = { onExportCsv(blk.data.title, HtmlCodec.tableToCsv(blk.data)) },
                    onOpenSettings = { tblSettingsId = blk.id })
            } }
            if (editMode) item { TextButton({ vm.updateBlocks(blocks + TextBlock(HtmlCodec.newId(), "")) }) { Text("+ Абзац текста") } }
        }
    }
    if (createTblDlg) CreateTableDialog({ createTblDlg = false }) { td ->
        vm.updateBlocks(blocks + TableBlock(HtmlCodec.newId(), td)); createTblDlg = false
    }
    tblSettingsId?.let { tid -> (blocks.find { it.id == tid } as? TableBlock)?.let { tb ->
        TableSettingsDialog(tb.data, { onPickTableImage { p -> vm.updateBlocks(blocks.map { if (it.id == tid) tb.copy(data = tb.data.copy(style = tb.data.style.copy(bgImage = p))) else it }) } },
            { nt -> vm.updateBlocks(blocks.map { if (it.id == tid) tb.copy(data = nt) else it }) }, { tblSettingsId = null })
    } }
    if (pinDlg) SetPinDialog("Защита заметки", meta.pinHash.isNotEmpty(),
        { p -> vm.setNotePin(meta.id, p); pinDlg = false }, { vm.setNotePin(meta.id, null); pinDlg = false }, { pinDlg = false })
    folderDlgMode?.let { mode -> FolderPickerDialog(folders, if (mode == "move") "Переместить" else "Копировать",
        { fid -> if (mode == "move") vm.updateActiveMeta { it.copy(folderId = fid) } else vm.copyActiveToFolder(fid); folderDlgMode = null },
        { folderDlgMode = null }) }
    colorDlgBg?.let { isBg ->
        var hex by remember { mutableStateOf(if (isBg) "#F59E0B" else "#EF4444") }
        AlertDialog(onDismissRequest = { colorDlgBg = null }, containerColor = c.surface, titleContentColor = c.text,
            title = { Text(if (isBg) "Цвет маркера" else "Цвет текста") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("#EF4444","#F59E0B","#10B981","#3B82F6","#8B5CF6","#FFFFFF","#000000").forEach { hx ->
                        Box(Modifier.size(26.dp).clip(CircleShape).background(parseHexColor(hx)).border(1.dp, c.border, CircleShape).clickable { hex = hx })
                    }
                }
                OutlinedTextField(hex, { hex = it }, label = { Text("#RRGGBB") }, singleLine = true)
            } },
            confirmButton = { Button({ val bid = focusedBlockId ?: blocks.filterIsInstance<TextBlock>().firstOrNull()?.id
                vm.updateBlocks(blocks.map { b -> if (b is TextBlock && b.id == bid) {
                    val s = if (selRange.length > 0) selRange.min else 0; val e = if (selRange.length > 0) selRange.max else b.text.length
                    if (e > s) b.copy(spans = b.spans + TextSpanInfo(s, e, color = if (!isBg) hex else null, bgColor = if (isBg) hex else null)) else b
                } else b }); colorDlgBg = null }) { Text("Применить") } },
            dismissButton = { TextButton({ colorDlgBg = null }) { Text("Отмена") } })
    }
}
