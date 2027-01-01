package com.blnotes.app.ui.screens
import androidx.compose.animation.core.*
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
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.blnotes.app.NotesViewModel
import com.blnotes.app.html.HtmlCodec
import com.blnotes.app.model.*
import com.blnotes.app.ui.components.*
import com.blnotes.app.ui.theme.*
private fun fontFamilyOf(f: String) = when (f) { "serif" -> FontFamily.Serif; "monospace" -> FontFamily.Monospace; else -> FontFamily.SansSerif }
private fun blockAlignOf(a: String) = when (a) { "center" -> TextAlign.Center; "right" -> TextAlign.End; else -> TextAlign.Start }
private fun applySpanRange(spans: List<TextSpanInfo>, s: Int, e: Int, fn: (TextSpanInfo) -> TextSpanInfo): List<TextSpanInfo> {
    if (s >= e) return spans
    val pts = (listOf(s, e) + spans.flatMap { listOf(it.start, it.end) }).filter { it >= 0 }.distinct().sorted()
    val out = mutableListOf<TextSpanInfo>()
    for (i in 0 until pts.size - 1) {
        val a = pts[i]; val b = pts[i + 1]; if (a >= b) continue
        val base = spans.lastOrNull { it.start <= a && it.end >= b }?.copy(start = a, end = b)
        val res = if (a >= s && b <= e) fn(base ?: TextSpanInfo(a, b)).copy(start = a, end = b) else base
        if (res != null && (res.bold || res.italic || res.underline || res.strike || res.code ||
                res.color != null || res.bgColor != null || res.fontSize != null || res.fontFamily != null)) out.add(res)
    }
    return out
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
private fun buildRichAnnotated(text: String, spans: List<TextSpanInfo>, linkColor: Color, addLinks: Boolean): AnnotatedString = buildAnnotatedString {
    append(text)
    spans.forEach { sp ->
        val s = sp.start.coerceIn(0, text.length); val e = sp.end.coerceIn(s, text.length)
        if (s < e) {
            val dec = when { sp.underline && sp.strike -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
                sp.underline -> TextDecoration.Underline; sp.strike -> TextDecoration.LineThrough; else -> null }
            addStyle(SpanStyle(fontWeight = if (sp.bold) FontWeight.Bold else null, fontStyle = if (sp.italic) FontStyle.Italic else null,
                textDecoration = dec, fontFamily = if (sp.code) FontFamily.Monospace else sp.fontFamily?.let { fontFamilyOf(it) },
                color = sp.color?.let { parseHexColor(it) } ?: Color.Unspecified,
                background = sp.bgColor?.let { parseHexColor(it) } ?: if (sp.code) Color(0x33888888) else Color.Unspecified,
                fontSize = sp.fontSize?.sp ?: TextUnit.Unspecified), s, e)
        }
    }
    if (addLinks) Regex("https?://[^\\s<>\"]+").findAll(text).forEach { m ->
        addLink(LinkAnnotation.Url(m.value, TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))), m.range.first, m.range.last + 1) }
}
@Composable
private fun BarBox(active: Boolean = false, enabled: Boolean = true, onClick: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    val c = LocalBlColors.current
    Box(Modifier.height(34.dp).defaultMinSize(minWidth = 34.dp).clip(RoundedCornerShape(8.dp))
        .background(if (active) c.accent else c.surfaceAlt).border(1.dp, if (active) c.accent else c.border, RoundedCornerShape(8.dp))
        .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 7.dp), contentAlignment = Alignment.Center, content = content)
}
@Composable
private fun BarText(t: String, active: Boolean = false, enabled: Boolean = true, italic: Boolean = false, under: Boolean = false, strike: Boolean = false, onClick: () -> Unit) {
    val c = LocalBlColors.current
    BarBox(active, enabled, onClick) {
        Text(t, color = (if (active) c.accentContrast else c.text).copy(alpha = if (enabled) 1f else 0.35f),
            fontSize = 13.sp, fontWeight = FontWeight.Bold, fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
            textDecoration = when { under -> TextDecoration.Underline; strike -> TextDecoration.LineThrough; else -> TextDecoration.None })
    }
}
@Composable
private fun BarIcon(icon: ImageVector, active: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val c = LocalBlColors.current
    BarBox(active, enabled, onClick) { Icon(icon, null, tint = (if (active) c.accentContrast else c.text).copy(alpha = if (enabled) 1f else 0.35f), modifier = Modifier.size(17.dp)) }
}
@Composable
private fun FormatRow1(vm: NotesViewModel, st: TextSpanInfo, align: String, undoCnt: Int, redoCnt: Int,
    onSpan: ((TextSpanInfo) -> TextSpanInfo) -> Unit, onList: (String) -> Unit, onAlign: (String) -> Unit, onChk: () -> Unit, onTbl: () -> Unit) {
    BarIcon(Icons.AutoMirrored.Filled.Undo, enabled = undoCnt > 0) { vm.undo() }; BarIcon(Icons.AutoMirrored.Filled.Redo, enabled = redoCnt > 0) { vm.redo() }
    BarText("Ж", st.bold) { onSpan { it.copy(bold = !it.bold) } }; BarText("К", st.italic, italic = true) { onSpan { it.copy(italic = !it.italic) } }
    BarText("Ч", st.underline, under = true) { onSpan { it.copy(underline = !it.underline) } }; BarText("З", st.strike, strike = true) { onSpan { it.copy(strike = !it.strike) } }
    BarIcon(Icons.Default.CheckBox) { onChk() }; BarIcon(Icons.AutoMirrored.Filled.FormatListBulleted) { onList("ul") }
    BarText("1.") { onList("ol") }; BarIcon(Icons.Default.TableChart) { onTbl() }; BarText("</>", st.code) { onSpan { it.copy(code = !it.code) } }
    BarIcon(Icons.Default.FormatAlignLeft, align == "left") { onAlign("left") }
    BarIcon(Icons.Default.FormatAlignCenter, align == "center") { onAlign("center") }
    BarIcon(Icons.Default.FormatAlignRight, align == "right") { onAlign("right") }
}
@Composable
private fun FormatRow2(vm: NotesViewModel, meta: NoteMeta, compact: Boolean, txtHex: String, bgHex: String,
    hasMarker: Boolean, onFont: (String) -> Unit, onSize: (Int, Boolean) -> Unit, onQuickCol: (Boolean) -> Unit, onOpenCol: (Boolean) -> Unit) {
    val c = LocalBlColors.current; var fontMenu by remember { mutableStateOf(false) }; var sizeMenu by remember { mutableStateOf(false) }
    Box {
        val fl = when (meta.baseFontFamily) { "serif" -> "Serif"; "monospace" -> "Mono"; else -> if (compact) "Тема" else "По теме" }
        BarBox(onClick = { fontMenu = true }) { Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (compact) fl else "Шрифт: $fl", color = c.text, fontSize = 11.sp)
            if (!compact) Icon(Icons.Default.ArrowDropDown, null, tint = c.textMuted, modifier = Modifier.size(16.dp))
        } }
        DropdownMenu(fontMenu, { fontMenu = false }) {
            listOf("inherit" to "По теме", "sans" to "Sans", "serif" to "Serif", "monospace" to "Mono").forEach { (k, l) ->
                DropdownMenuItem({ Text(l) }, { onFont(k); fontMenu = false }) }
        }
    }
    BarText("A-") { onSize(-2, true) }
    Box {
        BarBox(onClick = { sizeMenu = true }) { Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (compact) "${meta.baseFontSize}" else "${meta.baseFontSize} px", color = c.text, fontSize = 11.sp)
            if (!compact) Icon(Icons.Default.ArrowDropDown, null, tint = c.textMuted, modifier = Modifier.size(16.dp))
        } }
        DropdownMenu(sizeMenu, { sizeMenu = false }) {
            listOf(12, 14, 16, 17, 19, 22, 26, 32, 40).forEach { sz -> DropdownMenuItem({ Text("$sz px") }, { onSize(sz, false); sizeMenu = false }) }
        }
    }
    BarText("A+") { onSize(2, true) }
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        BarBox(onClick = { onQuickCol(false) }) { Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("A", color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Bold); Box(Modifier.width(16.dp).height(2.5.dp).background(parseHexColor(txtHex))) } }
        BarBox(onClick = { onOpenCol(false) }) { Text("▾", color = c.textMuted, fontSize = 11.sp) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        BarBox(active = hasMarker, onClick = { onQuickCol(true) }) { Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Edit, null, tint = if (hasMarker) c.accentContrast else c.text, modifier = Modifier.size(14.dp)); Box(Modifier.width(16.dp).height(2.5.dp).background(parseHexColor(bgHex))) } }
        BarBox(onClick = { onOpenCol(true) }) { Text("▾", color = c.textMuted, fontSize = 11.sp) }
    }
    BarText("Tx") { vm.clearActiveFormatting() }
}
@Composable
private fun FormatBar(
    vertical: Boolean, vm: NotesViewModel, meta: NoteMeta, st: TextSpanInfo, align: String,
    undoCnt: Int, redoCnt: Int, txtHex: String, bgHex: String,
    onSpan: ((TextSpanInfo) -> TextSpanInfo) -> Unit, onList: (String) -> Unit, onAlign: (String) -> Unit,
    onChk: () -> Unit, onTbl: () -> Unit, onFont: (String) -> Unit, onSize: (Int, Boolean) -> Unit, onQuickCol: (Boolean) -> Unit, onOpenCol: (Boolean) -> Unit
) {
    val c = LocalBlColors.current
    Surface(color = c.surface, border = BorderStroke(1.dp, c.border)) {
        if (vertical) Column(Modifier.width(58.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(5.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            FormatRow1(vm, st, align, undoCnt, redoCnt, onSpan, onList, onAlign, onChk, onTbl)
            HorizontalDivider(color = c.border)
            FormatRow2(vm, meta, true, txtHex, bgHex, st.bgColor != null, onFont, onSize, onQuickCol, onOpenCol)
        } else Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                FormatRow1(vm, st, align, undoCnt, redoCnt, onSpan, onList, onAlign, onChk, onTbl)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                FormatRow2(vm, meta, false, txtHex, bgHex, st.bgColor != null, onFont, onSize, onQuickCol, onOpenCol)
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(vm: NotesViewModel, onExportTxt: (String, String) -> Unit, onExportCsv: (String, String) -> Unit,
    onShareText: (String) -> Unit, onPickTableImage: ((String) -> Unit) -> Unit) {
    val c = LocalBlColors.current; val clip = LocalClipboardManager.current; val prefs by vm.uiPrefs.collectAsState()
    val notes by vm.notes.collectAsState(); val folders by vm.folders.collectAsState(); val blocks by vm.activeBlocks.collectAsState()
    val activeId by vm.activeNoteId.collectAsState(); val editMode by vm.activeEditMode.collectAsState()
    val undoCnt by vm.undoCount.collectAsState(); val redoCnt by vm.redoCount.collectAsState()
    val meta = notes.find { it.id == activeId } ?: return
    val bgC = if (meta.bg == "transparent") c.bg else noteSurfaceColor(meta.bg, c)
    val txtC = if (meta.bg == "transparent") c.text else noteTextColor(bgC, c)
    var showFmt by remember { mutableStateOf(true) }; var menuOpen by remember { mutableStateOf(false) }
    var focusedBlockId by remember { mutableStateOf(blocks.firstOrNull()?.id) }; var selRange by remember { mutableStateOf(TextRange.Zero) }
    var pendBid by remember { mutableStateOf<String?>(null) }; var pendSel by remember { mutableStateOf(TextRange.Zero) }
    var typeSt by remember { mutableStateOf(TextSpanInfo(0, 0)) }; var createTblDlg by remember { mutableStateOf(false) }
    var tblSettingsId by remember { mutableStateOf<String?>(null) }; var folderDlgMode by remember { mutableStateOf<String?>(null) }
    var pinDlg by remember { mutableStateOf(false) }; var bgDlg by remember { mutableStateOf(false) }
    var bgCustomCp by remember { mutableStateOf(false) }; var posDlg by remember { mutableStateOf(false) }
    var colorDlgBg by remember { mutableStateOf<Boolean?>(null) }
    var lastTxtHex by remember { mutableStateOf("#EF4444") }; var lastBgHex by remember { mutableStateOf("#FACC15") }
    val applyLiveCol: (Boolean, String?) -> Unit = { isBg, hx ->
        val useS = if (pendSel.length > 0) pendSel else selRange; val bid = pendBid ?: focusedBlockId ?: blocks.filterIsInstance<TextBlock>().firstOrNull()?.id
        if (useS.length > 0) vm.updateBlocks(blocks.map { b -> if (b is TextBlock && b.id == bid) b.copy(spans = applySpanRange(b.spans, useS.min.coerceIn(0, b.text.length), useS.max.coerceIn(0, b.text.length)) { if (isBg) it.copy(bgColor = hx) else it.copy(color = hx) }) else b })
        else typeSt = if (isBg) typeSt.copy(bgColor = hx) else typeSt.copy(color = hx)
    }
    val onQuickCol: (Boolean) -> Unit = { isBg -> pendBid = focusedBlockId; pendSel = selRange
        if (pendSel.length > 0) applyLiveCol(isBg, if (isBg) lastBgHex else lastTxtHex)
        else typeSt = if (isBg) typeSt.copy(bgColor = if (typeSt.bgColor == null) lastBgHex else null) else typeSt.copy(color = if (typeSt.color == null) lastTxtHex else null)
    }
    val applySpan: ((TextSpanInfo) -> TextSpanInfo) -> Unit = { fn ->
        if (selRange.length > 0) { val bid = focusedBlockId ?: blocks.filterIsInstance<TextBlock>().firstOrNull()?.id
            vm.updateBlocks(blocks.map { b -> if (b is TextBlock && b.id == bid) b.copy(spans = applySpanRange(b.spans, selRange.min.coerceIn(0, b.text.length), selRange.max.coerceIn(0, b.text.length), fn)) else b })
        } else typeSt = fn(typeSt)
    }
    Scaffold(containerColor = bgC,
        topBar = { TopAppBar(colors = TopAppBarDefaults.topAppBarColors(containerColor = c.surface),
            navigationIcon = { IconButton({ vm.closeNote() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = c.text) } }, title = {},
            actions = {
                if (editMode) {
                    IconButton({ vm.setEditMode(false) }) { Icon(Icons.Default.Check, null, tint = c.text) }
                    Box(Modifier.size(34.dp).clip(CircleShape).background(if (showFmt) c.accent.copy(alpha = 0.25f) else Color.Transparent).clickable { showFmt = !showFmt }, contentAlignment = Alignment.Center) {
                        Text("Aa", color = if (showFmt) c.accent else c.text, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                } else IconButton({ vm.setEditMode(true) }) { Icon(Icons.Default.Edit, null, tint = c.text) }
                IconButton({ vm.updateActiveMeta { it.copy(pinned = !it.pinned) } }) { Icon(Icons.Default.PushPin, null, tint = if (meta.pinned) c.danger else c.textMuted) }
                IconButton({ vm.updateActiveMeta { it.copy(favorite = !it.favorite) } }) { Icon(if (meta.favorite) Icons.Default.Star else Icons.Default.StarBorder, null, tint = if (meta.favorite) parseHexColor("#F59E0B") else c.textMuted) }
                IconButton({ bgDlg = true }) { Icon(Icons.Default.Palette, null, tint = if (meta.bg != "theme") c.accent else c.textMuted) }
                Box { IconButton({ menuOpen = true }) { Icon(Icons.Default.MoreVert, null, tint = c.text) }
                    DropdownMenu(menuOpen, { menuOpen = false }) {
                        DropdownMenuItem({ Text("Расположение панели...") }, { menuOpen = false; posDlg = true })
                        DropdownMenuItem({ Text("Переместить в папку") }, { menuOpen = false; folderDlgMode = "move" })
                        DropdownMenuItem({ Text("Копировать в папку") }, { menuOpen = false; folderDlgMode = "copy" })
                        DropdownMenuItem({ Text("Сохранить в .txt") }, { menuOpen = false; onExportTxt(meta.previewTitle.ifBlank { "note" }, vm.activePlainText()) })
                        DropdownMenuItem({ Text("Копировать текст") }, { menuOpen = false; clip.setText(AnnotatedString(vm.activePlainText())) })
                        DropdownMenuItem({ Text("Очистить форматирование") }, { menuOpen = false; vm.clearActiveFormatting(); typeSt = TextSpanInfo(0, 0) })
                        DropdownMenuItem({ Text("Защитить паролем...") }, { menuOpen = false; pinDlg = true })
                        DropdownMenuItem({ Text(if (meta.trashedAt == null) "В корзину" else "Восстановить", color = c.danger) },
                            { menuOpen = false; if (meta.trashedAt == null) vm.trashActiveNote() else vm.updateActiveMeta { it.copy(trashedAt = null) } })
                    } }
            }) },
        floatingActionButton = { if (!editMode) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallFloatingActionButton({ onShareText(vm.activePlainText()) }, containerColor = c.surfaceAlt) { Icon(Icons.Default.Share, null, tint = c.text) }
            FloatingActionButton({ vm.setEditMode(true) }, containerColor = c.accent) { Icon(Icons.Default.Edit, null, tint = c.accentContrast) }
        } },
        bottomBar = {
            if (editMode && showFmt && prefs.toolbarPos == "bottom") {
                val curAl = (blocks.find { it.id == focusedBlockId } as? TextBlock)?.align ?: "left"
                FormatBar(false, vm, meta, typeSt, curAl, undoCnt, redoCnt, lastTxtHex, lastBgHex, applySpan,
                    { lt -> val bid = focusedBlockId ?: blocks.filterIsInstance<TextBlock>().firstOrNull()?.id
                        vm.updateBlocks(blocks.map { if (it is TextBlock && it.id == bid) it.copy(listType = if (it.listType == lt) "none" else lt) else it }) },
                    { al -> val bid = focusedBlockId ?: blocks.filterIsInstance<TextBlock>().firstOrNull()?.id
                        vm.updateBlocks(blocks.map { if (it is TextBlock && it.id == bid) it.copy(align = al) else it }) },
                    { vm.updateBlocks(blocks + ChecklistBlock(HtmlCodec.newId(), listOf(CheckItem(HtmlCodec.newId(), "")))) }, { createTblDlg = true },
                    { fk -> if (selRange.length > 0) applySpan { it.copy(fontFamily = if (fk == "inherit") null else fk) } else vm.updateActiveMeta { it.copy(baseFontFamily = fk) } },
                    { v, rel -> if (selRange.length > 0) applySpan { it.copy(fontSize = if (rel) ((it.fontSize ?: meta.baseFontSize) + v).coerceIn(12, 42) else v) }
                        else vm.updateActiveMeta { it.copy(baseFontSize = if (rel) (it.baseFontSize + v).coerceIn(12, 42) else v) } },
                    onQuickCol, { isBg -> pendBid = focusedBlockId; pendSel = selRange; colorDlgBg = if (colorDlgBg == isBg) null else isBg })
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            val fld = folders.find { it.id == meta.folderId }; val curAl = (blocks.find { it.id == focusedBlockId } as? TextBlock)?.align ?: "left"
            val onList: (String) -> Unit = { lt -> val bid = focusedBlockId ?: blocks.filterIsInstance<TextBlock>().firstOrNull()?.id
                vm.updateBlocks(blocks.map { if (it is TextBlock && it.id == bid) it.copy(listType = if (it.listType == lt) "none" else lt) else it }) }
            val onAlign: (String) -> Unit = { al -> val bid = focusedBlockId ?: blocks.filterIsInstance<TextBlock>().firstOrNull()?.id
                vm.updateBlocks(blocks.map { if (it is TextBlock && it.id == bid) it.copy(align = al) else it }) }
            val onFont: (String) -> Unit = { fk -> if (selRange.length > 0) applySpan { it.copy(fontFamily = if (fk == "inherit") null else fk) } else vm.updateActiveMeta { it.copy(baseFontFamily = fk) } }
            val onSize: (Int, Boolean) -> Unit = { v, rel -> if (selRange.length > 0) applySpan { it.copy(fontSize = if (rel) ((it.fontSize ?: meta.baseFontSize) + v).coerceIn(12, 42) else v) } else vm.updateActiveMeta { it.copy(baseFontSize = if (rel) (it.baseFontSize + v).coerceIn(12, 42) else v) } }
            Row(Modifier.fillMaxWidth().background(c.bg.copy(alpha = 0.6f)).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Surface(shape = RoundedCornerShape(16.dp), color = c.surfaceAlt, border = BorderStroke(1.dp, c.border), modifier = Modifier.clickable { folderDlgMode = "move" }) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(parseHexColor(fld?.color ?: "#6B7280"))); Spacer(Modifier.width(6.dp))
                        Text((fld?.name ?: "Без папки").uppercase() + " ▾", color = c.text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text("${vm.activePlainText().length} симв.", color = c.textMuted, fontSize = 11.sp)
            }
            if (editMode && showFmt && prefs.toolbarPos == "top") FormatBar(false, vm, meta, typeSt, curAl, undoCnt, redoCnt, lastTxtHex, lastBgHex, applySpan, onList, onAlign,
                { vm.updateBlocks(blocks + ChecklistBlock(HtmlCodec.newId(), listOf(CheckItem(HtmlCodec.newId(), "")))) }, { createTblDlg = true }, onFont, onSize, onQuickCol, { isBg -> pendBid = focusedBlockId; pendSel = selRange; colorDlgBg = if (colorDlgBg == isBg) null else isBg })
            colorDlgBg?.let { isBg -> Box(Modifier.padding(horizontal = 8.dp)) { InlineColorPanel(if (isBg) "Маркер" else "Цвет текста", if (isBg) lastBgHex else lastTxtHex, { hx -> if (isBg) lastBgHex = hx else lastTxtHex = hx; applyLiveCol(isBg, hx) }, { applyLiveCol(isBg, null); colorDlgBg = null }, { colorDlgBg = null }) } }
            Row(Modifier.weight(1f).fillMaxWidth()) {
                if (editMode && showFmt && prefs.toolbarPos == "left") FormatBar(true, vm, meta, typeSt, curAl, undoCnt, redoCnt, lastTxtHex, lastBgHex, applySpan, onList, onAlign,
                    { vm.updateBlocks(blocks + ChecklistBlock(HtmlCodec.newId(), listOf(CheckItem(HtmlCodec.newId(), "")))) }, { createTblDlg = true }, onFont, onSize, onQuickCol, { isBg -> pendBid = focusedBlockId; pendSel = selRange; colorDlgBg = if (colorDlgBg == isBg) null else isBg })
                LazyColumn(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(blocks, key = { _, b -> b.id }) { idx, blk -> when (blk) {
                        is TextBlock -> {
                            val prefix = when (blk.listType) { "ul" -> "• "; "ol" -> "${(idx downTo 0).takeWhile { (blocks[it] as? TextBlock)?.listType == "ol" }.size}. "; else -> "" }
                            val ts = TextStyle(color = txtC, fontSize = meta.baseFontSize.sp, fontFamily = fontFamilyOf(meta.baseFontFamily), textAlign = blockAlignOf(blk.align))
                            Row(Modifier.fillMaxWidth()) {
                                if (prefix.isNotEmpty()) Text(prefix, style = ts, modifier = Modifier.padding(end = 4.dp))
                                if (!editMode) Text(buildRichAnnotated(blk.text, blk.spans, c.accent, true), style = ts, modifier = Modifier.weight(1f))
                                else {
                                    var lastSent by remember(blk.id) { mutableStateOf(blk.text) }
                                    var tfv by remember(blk.id) { mutableStateOf(TextFieldValue(blk.text, TextRange(blk.text.length))) }
                                    LaunchedEffect(blk.text) {
                                        if (blk.text != lastSent) { lastSent = blk.text
                                            tfv = TextFieldValue(blk.text, TextRange(tfv.selection.start.coerceIn(0, blk.text.length), tfv.selection.end.coerceIn(0, blk.text.length))) }
                                    }
                                    val ann = remember(blk.text, blk.spans, c.accent) { buildRichAnnotated(blk.text, blk.spans, c.accent, false) }
                                    val curTr = rememberInfiniteTransition(label = "ec"); val curA by curTr.animateFloat(1f, 0.1f, infiniteRepeatable(tween(460), RepeatMode.Reverse), label = "eca")
                                    BasicTextField(tfv, { nv ->
                                        focusedBlockId = blk.id; selRange = nv.selection; val oldT = tfv.text; tfv = nv
                                        if (nv.text != oldT) { lastSent = nv.text
                                            var ns = shiftSpans(oldT, nv.text, nv.selection.start, blk.spans); val d = nv.text.length - oldT.length
                                            if (d > 0 && (typeSt.bold || typeSt.italic || typeSt.underline || typeSt.strike || typeSt.code || typeSt.color != null || typeSt.bgColor != null || typeSt.fontSize != null || typeSt.fontFamily != null)) {
                                                ns = applySpanRange(ns, (nv.selection.start - d).coerceIn(0, nv.text.length), nv.selection.start.coerceIn(0, nv.text.length)) { typeSt }
                                            }
                                            vm.updateBlocks(blocks.map { if (it.id == blk.id) blk.copy(text = nv.text, spans = ns) else it })
                                        }
                                    }, textStyle = ts, cursorBrush = SolidColor(c.accent.copy(alpha = curA)),
                                        visualTransformation = VisualTransformation { TransformedText(ann, OffsetMapping.Identity) },
                                        modifier = Modifier.weight(1f).fillMaxWidth().let { if (idx == blocks.lastIndex) it.defaultMinSize(minHeight = 220.dp) else it })
                                }
                            }
                        }
                        is ChecklistBlock -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            blk.items.forEach { item -> Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(item.checked, { ch -> vm.updateBlocks(blocks.map {
                                    if (it.id == blk.id) blk.copy(items = blk.items.map { x -> if (x.id == item.id) x.copy(checked = ch) else x }) else it }) })
                                val ts = TextStyle(color = txtC.copy(alpha = if (item.checked) 0.55f else 1f), fontSize = meta.baseFontSize.sp,
                                    textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None)
                                if (!editMode) Text(item.text, style = ts, modifier = Modifier.weight(1f))
                                else {
                                    BasicTextField(item.text, { nv -> vm.updateBlocks(blocks.map {
                                        if (it.id == blk.id) blk.copy(items = blk.items.map { x -> if (x.id == item.id) x.copy(text = nv) else x }) else it }) },
                                        textStyle = ts, cursorBrush = SolidColor(c.accent), modifier = Modifier.weight(1f))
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
                            onExportCsv = { onExportCsv(blk.data.title, HtmlCodec.tableToCsv(blk.data)) }, onOpenSettings = { tblSettingsId = blk.id })
                    } }
                    if (editMode && blocks.lastOrNull() !is TextBlock) item { TextButton({ vm.updateBlocks(blocks + TextBlock(HtmlCodec.newId(), "")) }) { Text("+ Абзац текста") } }
                }
                if (editMode && showFmt && prefs.toolbarPos == "right") FormatBar(true, vm, meta, typeSt, curAl, undoCnt, redoCnt, lastTxtHex, lastBgHex, applySpan, onList, onAlign,
                    { vm.updateBlocks(blocks + ChecklistBlock(HtmlCodec.newId(), listOf(CheckItem(HtmlCodec.newId(), "")))) }, { createTblDlg = true }, onFont, onSize, onQuickCol, { isBg -> pendBid = focusedBlockId; pendSel = selRange; colorDlgBg = if (colorDlgBg == isBg) null else isBg })
            }
        }
    }
    if (createTblDlg) CreateTableDialog({ createTblDlg = false }) { td -> vm.updateBlocks(blocks + TableBlock(HtmlCodec.newId(), td)); createTblDlg = false }
    tblSettingsId?.let { tid -> (blocks.find { it.id == tid } as? TableBlock)?.let { tb ->
        TableSettingsDialog(tb.data, { onPickTableImage { p -> vm.updateBlocks(blocks.map { if (it.id == tid) tb.copy(data = tb.data.copy(style = tb.data.style.copy(bgImage = p))) else it }) } },
            { nt -> vm.updateBlocks(blocks.map { if (it.id == tid) tb.copy(data = nt) else it }) }, { tblSettingsId = null })
    } }
    if (pinDlg) SetPinDialog("Защита заметки", meta.pinHash.isNotEmpty(),
        { p -> vm.setNotePin(meta.id, p); pinDlg = false }, { vm.setNotePin(meta.id, null); pinDlg = false }, { pinDlg = false })
    folderDlgMode?.let { mode -> FolderPickerDialog(folders, if (mode == "move") "Переместить" else "Копировать",
        { fid -> if (mode == "move") vm.updateActiveMeta { it.copy(folderId = fid) } else vm.copyActiveToFolder(fid); folderDlgMode = null }, { folderDlgMode = null }) }
    if (posDlg) AlertDialog(onDismissRequest = { posDlg = false }, containerColor = c.surface, titleContentColor = c.text,
        title = { Text("Панель инструментов") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("bottom" to "Внизу", "top" to "Вверху", "left" to "Слева", "right" to "Справа").forEach { (k, l) ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (prefs.toolbarPos == k) c.surfaceAlt else Color.Transparent)
                    .clickable { vm.updatePrefs { it.copy(toolbarPos = k) }; posDlg = false }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(prefs.toolbarPos == k, null); Spacer(Modifier.width(8.dp)); Text(l, color = c.text)
                }
            }
        } }, confirmButton = { TextButton({ posDlg = false }) { Text("Закрыть") } })
    if (bgDlg) AlertDialog(onDismissRequest = { bgDlg = false }, containerColor = c.surface, titleContentColor = c.text, title = { Text("Фон заметки") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(meta.bg == "theme", { vm.updateActiveMeta { it.copy(bg = "theme") }; bgDlg = false }, { Text("Адаптивный") })
                FilterChip(meta.bg == "transparent", { vm.updateActiveMeta { it.copy(bg = "transparent") }; bgDlg = false }, { Text("Прозрачный") })
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NoteBgPresets.filter { it.startsWith("#") }.forEach { bgHex ->
                    Box(Modifier.size(30.dp).clip(CircleShape).background(parseHexColor(bgHex)).border(if (meta.bg == bgHex) 2.dp else 1.dp, if (meta.bg == bgHex) c.accent else c.border, CircleShape)
                        .clickable { vm.updateActiveMeta { it.copy(bg = bgHex) }; bgDlg = false })
                }
            }
            OutlinedButton({ bgDlg = false; bgCustomCp = true }, Modifier.fillMaxWidth()) { Text("Свой цвет ползунками (RGBA)") }
        } }, confirmButton = { TextButton({ bgDlg = false }) { Text("Закрыть") } })
    if (bgCustomCp) ColorPickerDialog("Фон заметки", if (meta.bg.startsWith("#")) meta.bg else "#1C222E", true, true,
        { vm.updateActiveMeta { it.copy(bg = "theme") }; bgCustomCp = false }, { hx -> vm.updateActiveMeta { it.copy(bg = hx) }; bgCustomCp = false }, { bgCustomCp = false })

}
