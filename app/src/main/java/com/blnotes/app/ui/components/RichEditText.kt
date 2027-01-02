package com.blnotes.app.ui.components
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.*
import android.text.style.*
import android.util.TypedValue
import android.view.*
import androidx.appcompat.widget.AppCompatEditText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import com.blnotes.app.model.TextSpanInfo
import com.blnotes.app.ui.theme.parseHexColor

fun shiftSpansSafe(oldT: String, newT: String, selStart: Int, spans: List<TextSpanInfo>): List<TextSpanInfo> {
    val d = newT.length - oldT.length; if (d == 0) return spans
    val p = (selStart - d).coerceAtLeast(0)
    return spans.mapNotNull { sp ->
        val ns = if (sp.start >= p) (sp.start + d).coerceIn(0, newT.length) else sp.start.coerceIn(0, newT.length)
        val ne = if (sp.end >= p) (sp.end + d).coerceIn(0, newT.length) else sp.end.coerceIn(0, newT.length)
        if (ns < ne) sp.copy(start = ns, end = ne) else null
    }
}
fun applySpanSafe(spans: List<TextSpanInfo>, s: Int, e: Int, fn: (TextSpanInfo) -> TextSpanInfo): List<TextSpanInfo> {
    if (s >= e) return spans
    val pts = (listOf(s, e) + spans.flatMap { listOf(it.start, it.end) }).filter { it >= 0 }.distinct().sorted()
    val out = mutableListOf<TextSpanInfo>()
    for (i in 0 until pts.size - 1) {
        val a = pts[i]; val b = pts[i + 1]; if (a >= b) continue
        val base = spans.lastOrNull { it.start <= a && it.end >= b }?.copy(start = a, end = b)
        val r = if (a >= s && b <= e) fn(base ?: TextSpanInfo(a, b)).copy(start = a, end = b) else base
        if (r != null && (r.bold||r.italic||r.underline||r.strike||r.code||r.color!=null||r.bgColor!=null||r.fontSize!=null||r.fontFamily!=null)) out.add(r)
    }
    return out
}
class RichEditText(ctx: Context) : AppCompatEditText(ctx) {
    var suppress = false; var lastText = ""; var lastSpans: List<TextSpanInfo> = emptyList()
    var curTypeSt = TextSpanInfo(0, 0); var onEdit: (String, List<TextSpanInfo>) -> Unit = { _, _ -> }
    var onFocusSel: (Int, Int) -> Unit = { _, _ -> }; private val applied = mutableListOf<Any>()
    init {
        background = null; setPadding(0, 0, 0, 0); includeFontPadding = false
        setOnFocusChangeListener { _, f -> if (f) onFocusSel(selectionStart.coerceAtLeast(0), selectionEnd.coerceAtLeast(0)) }
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (suppress || s == null) return; val nt = s.toString(); if (nt == lastText) return
                val prev = lastText; val sel = selectionStart.coerceIn(0, nt.length)
                var ns = shiftSpansSafe(prev, nt, sel, lastSpans); val d = nt.length - prev.length; val t = curTypeSt
                if (d > 0 && (t.bold||t.italic||t.underline||t.strike||t.code||t.color!=null||t.bgColor!=null||t.fontSize!=null||t.fontFamily!=null)) {
                    ns = applySpanSafe(ns, (sel - d).coerceIn(0, nt.length), sel) { t }
                }
                lastText = nt; lastSpans = ns; suppress = true; applySpans(s, ns); suppress = false; onEdit(nt, ns)
            }
        })
    }
    override fun onSelectionChanged(selStart: Int, selEnd: Int) { super.onSelectionChanged(selStart, selEnd); if (!suppress && hasFocus()) onFocusSel(selStart, selEnd) }
    fun setCursorCol(argb: Int) { if (Build.VERSION.SDK_INT >= 29) textCursorDrawable = GradientDrawable().apply {
        setSize((2.5f * resources.displayMetrics.density).toInt().coerceAtLeast(4), 0); setColor(argb) } }
    private fun applySpans(e: Editable, spans: List<TextSpanInfo>) {
        applied.forEach { e.removeSpan(it) }; applied.clear()
        spans.forEach { sp -> val s = sp.start.coerceIn(0, e.length); val end = sp.end.coerceIn(s, e.length); if (s >= end) return@forEach
            fun add(o: Any) { e.setSpan(o, s, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE); applied.add(o) }
            if (sp.bold && sp.italic) add(StyleSpan(Typeface.BOLD_ITALIC)) else if (sp.bold) add(StyleSpan(Typeface.BOLD)) else if (sp.italic) add(StyleSpan(Typeface.ITALIC))
            if (sp.underline) add(UnderlineSpan()); if (sp.strike) add(StrikethroughSpan())
            if (sp.code) { add(TypefaceSpan("monospace")); add(BackgroundColorSpan(0x33888888)) }
            sp.color?.let { add(ForegroundColorSpan(parseHexColor(it).toArgb())) }
            sp.bgColor?.let { add(BackgroundColorSpan(parseHexColor(it).toArgb())) }
            sp.fontSize?.let { add(AbsoluteSizeSpan(it, true)) }
            sp.fontFamily?.let { add(TypefaceSpan(when (it) { "serif" -> "serif"; "monospace" -> "monospace"; else -> "sans-serif" })) }
        }
    }
    fun syncFromModel(txt: String, spans: List<TextSpanInfo>) {
        if (txt != lastText) {
            suppress = true; val oldSel = selectionStart.coerceIn(0, txt.length)
            lastText = txt; lastSpans = spans; setText(txt); text?.let { applySpans(it, spans) }
            setSelection(oldSel.coerceIn(0, txt.length)); suppress = false
        } else if (spans != lastSpans) {
            suppress = true; lastSpans = spans; text?.let { applySpans(it, spans) }; suppress = false
        }
    }
}
@Composable
fun RichTextEditorBlock(
    txt: String, spans: List<TextSpanInfo>, align: String, txtColor: Color, cursorColor: Color,
    baseSize: Int, baseFont: String, typeSt: TextSpanInfo, isLast: Boolean,
    onFocusSel: (Int, Int) -> Unit, onChanged: (String, List<TextSpanInfo>) -> Unit, modifier: Modifier = Modifier
) {
    val dens = LocalDensity.current.density
    AndroidView(factory = { RichEditText(it).apply { layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT) } },
        update = { et ->
            et.setTextSize(TypedValue.COMPLEX_UNIT_SP, baseSize.toFloat())
            et.typeface = when (baseFont) { "serif" -> Typeface.SERIF; "monospace" -> Typeface.MONOSPACE; else -> Typeface.SANS_SERIF }
            et.gravity = Gravity.TOP or when (align) { "center" -> Gravity.CENTER_HORIZONTAL; "right" -> Gravity.END; else -> Gravity.START }
            et.minHeight = if (isLast) (220 * dens).toInt() else 0
            et.setTextColor(txtColor.toArgb()); et.highlightColor = 0x554F8EF7
            et.setCursorCol(cursorColor.toArgb()); et.curTypeSt = typeSt; et.onFocusSel = onFocusSel; et.onEdit = onChanged
            et.syncFromModel(txt, spans)
        }, modifier = modifier)
}
