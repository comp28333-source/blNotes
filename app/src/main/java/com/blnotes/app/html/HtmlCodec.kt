package com.blnotes.app.html
import com.blnotes.app.model.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

object HtmlCodec {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; isLenient = true; coerceInputValues = true }
    fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(12)
    fun escHtml(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")
    fun unescHtml(s: String): String = s.replace("&nbsp;", " ").replace("&lt;", "<")
        .replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
        .replace("&#x27;", "'").replace("&amp;", "&")
    private fun cssColorToHex(raw: String?): String? {
        val v = raw?.trim()?.lowercase() ?: return null
        if (v.startsWith("#") && (v.length == 4 || v.length == 7 || v.length == 9)) {
            if (v.length == 4) return "#${v[1]}${v[1]}${v[2]}${v[2]}${v[3]}${v[3]}".uppercase()
            return v.uppercase()
        }
        if (v.startsWith("rgb")) {
            val n = Regex("[\\d.]+").findAll(v).mapNotNull { it.value.toFloatOrNull() }.toList()
            if (n.size >= 4) { val a = if (n[3] <= 1f) (n[3] * 255).toInt() else n[3].toInt(); return "#%02X%02X%02X%02X".format(a.coerceIn(0,255), n[0].toInt().coerceIn(0,255), n[1].toInt().coerceIn(0,255), n[2].toInt().coerceIn(0,255)) }
            if (n.size >= 3) return "#%02X%02X%02X".format(n[0].toInt().coerceIn(0,255), n[1].toInt().coerceIn(0,255), n[2].toInt().coerceIn(0,255))
        }
        return null
    }
    private data class StyleFrame(
        val tag: String, val start: Int, val bold: Boolean = false, val italic: Boolean = false,
        val underline: Boolean = false, val strike: Boolean = false, val code: Boolean = false,
        val color: String? = null, val bgColor: String? = null,
        val fontSize: Int? = null, val fontFamily: String? = null
    )
    private fun parseStyleAttr(attr: String): Map<String, String> {
        val m = Regex("style\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')", RegexOption.IGNORE_CASE).find(attr)
        val css = m?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() } ?: return emptyMap()
        val out = mutableMapOf<String, String>()
        css.split(";").forEach { p ->
            val i = p.indexOf(':')
            if (i > 0) out[p.substring(0, i).trim().lowercase()] = p.substring(i + 1).trim()
        }
        return out
    }
    private fun frameFor(tag: String, body: String, start: Int): StyleFrame {
        val st = parseStyleAttr(body)
        val fs = st["font-size"]?.replace("px", "")?.trim()?.toFloatOrNull()?.toInt()
        val ff = st["font-family"]?.trim('"', '\'', ' ')?.takeIf { it.isNotEmpty() }
        val fc = Regex("color\\s*=\\s*[\"']?([^\"'\\s>]+)", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)
        return StyleFrame(
            tag, start, bold = tag == "b" || tag == "strong" || st["font-weight"] == "bold" || st["font-weight"] == "700",
            italic = tag == "i" || tag == "em" || st["font-style"] == "italic",
            underline = tag == "u" || (st["text-decoration"]?.contains("underline") == true),
            strike = tag == "s" || tag == "strike" || tag == "del" || (st["text-decoration"]?.contains("line-through") == true),
            code = tag == "code", color = cssColorToHex(st["color"] ?: fc),
            bgColor = cssColorToHex(st["background-color"] ?: st["background"]), fontSize = fs, fontFamily = ff
        )
    }
    private fun pushSpan(f: StyleFrame, end: Int, spans: MutableList<TextSpanInfo>) {
        if (end <= f.start) return
        if (f.bold || f.italic || f.underline || f.strike || f.code ||
            f.color != null || f.bgColor != null || f.fontSize != null || f.fontFamily != null) {
            spans.add(TextSpanInfo(f.start, end, f.bold, f.italic, f.underline, f.strike,
                f.code, f.color, f.bgColor, f.fontSize, f.fontFamily))
        }
    }
    fun parseInline(rawHtml: String): Pair<String, List<TextSpanInfo>> {
        val raw = rawHtml.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        val sb = StringBuilder(); val stack = mutableListOf<StyleFrame>(); val spans = mutableListOf<TextSpanInfo>()
        var i = 0
        while (i < raw.length) {
            if (raw[i] == '<') {
                val end = raw.indexOf('>', i)
                if (end != -1) {
                    val body = raw.substring(i + 1, end).trim()
                    val name = body.split(Regex("\\s+"), 2)[0].lowercase().trimEnd('/')
                    if (body.startsWith("/")) {
                        val idx = stack.indexOfLast { it.tag == name.removePrefix("/") }
                        if (idx >= 0) pushSpan(stack.removeAt(idx), sb.length, spans)
                    } else if (!body.endsWith("/") && name != "br" && name != "input") stack.add(frameFor(name, body, sb.length))
                    i = end + 1; continue
                }
            }
            if (raw[i] == '&') {
                val semi = raw.indexOf(';', i)
                if (semi in (i + 1)..(i + 8)) { sb.append(unescHtml(raw.substring(i, semi + 1))); i = semi + 1; continue }
            }
            sb.append(raw[i]); i++
        }
        while (stack.isNotEmpty()) pushSpan(stack.removeAt(stack.lastIndex), sb.length, spans)
        return sb.toString() to spans
    }
    private fun findClosingTag(html: String, from: Int, tag: String): Int {
        val re = Regex("<(/?)$tag\\b[^>]*>", RegexOption.IGNORE_CASE)
        var depth = 1; var pos = from
        while (pos < html.length) {
            val m = re.find(html, pos) ?: return -1
            if (m.groupValues[1] == "/") { depth--; if (depth == 0) return m.range.first } else depth++
            pos = m.range.last + 1
        }
        return -1
    }
    private fun addPlainChunks(chunk: String, blocks: MutableList<NoteBlock>, align: String = "left") {
        val cleaned = chunk.replace(Regex("</?(p|div|span)[^>]*>", RegexOption.IGNORE_CASE), "")
        val (txt, spans) = parseInline(cleaned)
        if (txt.isNotEmpty() || blocks.isEmpty()) blocks.add(TextBlock(newId(), txt, spans, align))
    }
    private fun parseTableAttr(attrs: String): TableData {
        val m = Regex("data-tbl\\s*=\\s*(?:'([^']*)'|\"([^\"]*)\")", RegexOption.IGNORE_CASE).find(attrs)
        val raw = m?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.let(::unescHtml) ?: return TableData()
        return runCatching { json.decodeFromString<TableData>(raw) }.getOrDefault(TableData())
    }
    private fun parseCheckItem(inner: String): CheckItem {
        val checked = Regex("<input[^>]*checked", RegexOption.IGNORE_CASE).containsMatchIn(inner)
        val spanRe = Regex("<span[^>]*class=[\"'][^\"']*chk-text[^\"']*[\"'][^>]*>([\\s\\S]*?)</span>", RegexOption.IGNORE_CASE)
        val rawText = spanRe.find(inner)?.groupValues?.get(1) ?: inner.replace(Regex("<[^>]+>"), "")
        return CheckItem(newId(), parseInline(rawText).first.trim(), checked)
    }
    private fun appendListItems(inner: String, lt: String, blocks: MutableList<NoteBlock>) {
        Regex("<li[^>]*>([\\s\\S]*?)</li>", RegexOption.IGNORE_CASE).findAll(inner).forEach { li ->
            val (t, sp) = parseInline(li.groupValues[1]); blocks.add(TextBlock(newId(), t, sp, "left", lt))
        }
    }
    fun parseBlocks(html: String): List<NoteBlock> {
        if (html.isBlank()) return listOf(TextBlock(newId(), ""))
        val blocks = mutableListOf<NoteBlock>(); val checks = mutableListOf<CheckItem>()
        fun flush() { if (checks.isNotEmpty()) { blocks.add(ChecklistBlock(newId(), checks.toList())); checks.clear() } }
        val tagRe = Regex("<(div|ul|ol|p)\\b([^>]*)>", RegexOption.IGNORE_CASE); var pos = 0
        while (pos < html.length) {
            val m = tagRe.find(html, pos)
            if (m == null) { val t = html.substring(pos); if (t.isNotBlank()) { flush(); addPlainChunks(t, blocks) }; break }
            if (m.range.first > pos) { val p = html.substring(pos, m.range.first); if (p.isNotBlank()) { flush(); addPlainChunks(p, blocks) } }
            val tag = m.groupValues[1].lowercase(); val attrs = m.groupValues[2]
            val cIdx = findClosingTag(html, m.range.last + 1, tag)
            val inner = if (cIdx >= 0) html.substring(m.range.last + 1, cIdx) else html.substring(m.range.last + 1)
            val next = if (cIdx >= 0) html.indexOf('>', cIdx) + 1 else html.length
            if (!attrs.contains("note-table-wrap") && !attrs.contains("chk-item") &&
                (inner.contains("note-table-wrap") || inner.contains("chk-item"))) { pos = m.range.last + 1; continue }
            when {
                attrs.contains("note-table-wrap") -> { flush(); blocks.add(TableBlock(newId(), parseTableAttr(attrs))) }
                attrs.contains("chk-item") -> checks.add(parseCheckItem(inner))
                tag == "ul" || tag == "ol" -> { flush(); appendListItems(inner, tag, blocks) }
                else -> { flush(); addPlainChunks(inner, blocks, parseStyleAttr(attrs)["text-align"] ?: "left") }
            }
            pos = next
        }
        flush(); return blocks.ifEmpty { listOf(TextBlock(newId(), "")) }
    }
    fun inlineToHtml(text: String, spans: List<TextSpanInfo>): String {
        if (text.isEmpty()) return "<br>"
        if (spans.isEmpty()) return escHtml(text).replace("\n", "<br>")
        val pts = (listOf(0, text.length) + spans.flatMap {
            listOf(it.start.coerceIn(0, text.length), it.end.coerceIn(0, text.length))
        }).distinct().sorted()
        val sb = StringBuilder()
        for (k in 0 until pts.size - 1) {
            val a = pts[k]; val b = pts[k + 1]; if (a == b) continue
            val active = spans.filter { it.start <= a && it.end >= b }
            var chunk = escHtml(text.substring(a, b)).replace("\n", "<br>")
            val css = buildList {
                active.lastOrNull { it.color != null }?.color?.let { add("color:$it") }
                active.lastOrNull { it.bgColor != null }?.bgColor?.let { add("background-color:$it") }
                active.lastOrNull { it.fontSize != null }?.fontSize?.let { add("font-size:${it}px") }
                active.lastOrNull { it.fontFamily != null }?.fontFamily?.let { add("font-family:$it") }
            }
            if (css.isNotEmpty()) chunk = "<span style=\"${css.joinToString(";")}\">$chunk</span>"
            if (active.any { it.code }) chunk = "<code>$chunk</code>"
            if (active.any { it.strike }) chunk = "<s>$chunk</s>"
            if (active.any { it.underline }) chunk = "<u>$chunk</u>"
            if (active.any { it.italic }) chunk = "<i>$chunk</i>"
            if (active.any { it.bold }) chunk = "<b>$chunk</b>"
            sb.append(chunk)
        }
        return sb.toString()
    }
    fun blocksToHtml(blocks: List<NoteBlock>): String {
        val sb = StringBuilder(); var i = 0
        while (i < blocks.size) {
            when (val b = blocks[i]) {
                is TextBlock -> if (b.listType == "ul" || b.listType == "ol") {
                    val lt = b.listType; sb.append("<$lt>")
                    while (i < blocks.size && (blocks[i] as? TextBlock)?.listType == lt) {
                        val tb = blocks[i] as TextBlock
                        sb.append("<li>${inlineToHtml(tb.text, tb.spans)}</li>"); i++
                    }
                    sb.append("</$lt>"); continue
                } else {
                    val st = if (b.align != "left") " style=\"text-align:${b.align}\"" else ""
                    sb.append("<p$st>${inlineToHtml(b.text, b.spans)}</p>")
                }
                is ChecklistBlock -> b.items.forEach { item ->
                    val chk = if (item.checked) " checked" else ""
                    sb.append("<div class=\"chk-item\"><input type=\"checkbox\" class=\"chk-box\"$chk><span class=\"chk-text\">${escHtml(item.text)}</span></div>")
                }
                is TableBlock -> sb.append("<div class=\"note-table-wrap\" contenteditable=\"false\" data-tbl='${escHtml(json.encodeToString(b.data))}'></div>")
            }
            i++
        }
        return sb.toString()
    }
    data class PreviewSummary(
        val title: String, val body: String, val checkDone: Int, val checkTotal: Int,
        val tableBadges: List<String>, val charCount: Int, val searchText: String
    )
    fun blocksToPlainText(blocks: List<NoteBlock>): String = blocks.joinToString("\n") { b ->
        when (b) {
            is TextBlock -> b.text
            is ChecklistBlock -> b.items.joinToString("\n") { (if (it.checked) "[x] " else "[ ] ") + it.text }
            is TableBlock -> "${b.data.title}\n" + b.data.headers.joinToString(" | ") + "\n" + b.data.rows.joinToString("\n") { it.joinToString(" | ") }
        }
    }.trim()
    fun extractPreview(html: String): PreviewSummary {
        val blocks = parseBlocks(html); val lines = mutableListOf<String>()
        var done = 0; var total = 0; val badges = mutableListOf<String>(); var chars = 0; val search = StringBuilder()
        for (b in blocks) when (b) {
            is TextBlock -> { chars += b.text.length; search.append(b.text).append('\n')
                b.text.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { lines.add(it) } }
            is ChecklistBlock -> b.items.forEach { total++; if (it.checked) done++; chars += it.text.length
                search.append(it.text).append('\n'); if (it.text.isNotBlank()) lines.add(it.text.trim()) }
            is TableBlock -> { badges.add("${b.data.rows.size}×${b.data.headers.size}")
                search.append(b.data.title).append(' ').append(b.data.headers.joinToString(" ")).append(' ')
                b.data.rows.forEach { search.append(it.joinToString(" ")).append(' ') }
                if (lines.isEmpty()) lines.add("⊞ ${b.data.title}") }
        }
        return PreviewSummary(lines.firstOrNull() ?: "Без названия", lines.getOrNull(1) ?: "",
            done, total, badges, chars, search.toString().lowercase())
    }
    fun tableToCsv(d: TableData): String = (listOf(d.headers) + d.rows).joinToString("\n") { r ->
        r.joinToString(",") { c -> "\"${c.replace("\"", "\"\"")}\"" }
    }
}
