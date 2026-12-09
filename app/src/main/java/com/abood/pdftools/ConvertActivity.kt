package com.abood.pdftools

import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.text.Html
import android.text.Layout
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.Xml
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ConvertActivity : ToolActivity() {
    override val toolTitle = "تحويل الملفات"
    override val toolSub = "PDF إلى Word وExcel وPowerPoint ونص، والعكس"
    override val actionLabel = "تحويل وحفظ"
    override val inputMimes = arrayOf("*/*")

    private var mode = 0 // 0 auto, 1 offline, 2 online
    private var ext = ""
    private var target = ""
    private var targets: List<String> = emptyList()
    private lateinit var targetBox: LinearLayout
    private lateinit var warn: TextView

    private val mimes = mapOf(
        "pdf" to "application/pdf", "txt" to "text/plain",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    )

    override fun mimeNow() = mimes[target] ?: "application/octet-stream"

    override fun buildOptions(box: LinearLayout) {
        label(box, "التحويل إلى")
        targetBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(targetBox)
        note(targetBox, "اختر ملفًا أولًا. المدعوم: PDF، DOCX، XLSX، PPTX، TXT، MD، HTML.")
        label(box, "طريقة التحويل")
        chips(box, listOf("تلقائي", "بدون إنترنت", "أونلاين (جودة أعلى)"), 0) { mode = it; updateWarn() }
        warn = TextView(this).apply {
            textSize = 12.5f
            setTextColor(c(R.color.accent_red))
            setLineSpacing(dpf(2), 1f)
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(0, 0, 0, dp(8))
        }
        box.addView(warn)
        updateWarn()
    }

    private fun updateWarn() {
        warn.text = when (mode) {
            0 -> "تلقائي: إذا توفر إنترنت يُرفع الملف إلى خدمة تحويل خارجية (cleverutils.com) للحصول على جودة أعلى، وإذا لم يتوفر أو فشل يتحول بدون إنترنت بجودة أساسية."
            1 -> "بدون إنترنت: الملف لا يغادر جهازك. الجودة أساسية (نص وفقرات بدون تنسيق معقد)."
            else -> "تنبيه: التحويل الأونلاين يرفع ملفك إلى خدمة خارجية (cleverutils.com) وتُحذف النتيجة من سيرفرهم بعد ساعتين. لا ترفع ملفات حساسة."
        }
    }

    private fun targetsFor(e: String): List<String> = when (e) {
        "pdf" -> listOf("txt", "docx", "xlsx", "pptx")
        "txt", "md", "html", "htm", "docx", "xlsx", "pptx" -> listOf("pdf")
        else -> emptyList()
    }

    override fun onPicked() {
        ext = nameOf(src!!).substringAfterLast('.', "").lowercase()
        targets = targetsFor(ext)
        targetBox.removeAllViews()
        if (targets.isEmpty()) {
            target = ""
            note(targetBox, "هذه الصيغة (.$ext) غير مدعومة. المدعوم: PDF، DOCX، XLSX، PPTX، TXT، MD، HTML.")
            return
        }
        target = targets[0]
        chips(targetBox, targets.map { it.uppercase() }, 0) { target = targets[it] }
    }

    override fun validate(): String? = if (targets.isEmpty() || target.isEmpty()) "صيغة الملف غير مدعومة" else null

    override fun suggestedName() = baseNameAny(src!!) + "." + target

    private fun baseNameAny(u: Uri): String = nameOf(u).substringBeforeLast('.', nameOf(u))

    private fun hasNet(): Boolean {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val n = cm.activeNetwork ?: return false
        return cm.getNetworkCapabilities(n)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    override fun onAction() {
        if (src == null) { toast("اختر ملفًا أولًا"); return }
        val err = validate()
        if (err != null) { toast(err); return }
        val mayUpload = mode == 2 || (mode == 0 && hasNet())
        if (mayUpload) {
            UiKit.showStyledDialog(
                this, "رفع الملف للتحويل؟",
                "سيُرفع الملف إلى خدمة تحويل خارجية (cleverutils.com). إذا لا تريد ذلك اختر «بدون إنترنت».",
                positiveText = "رفع وتحويل", onPositive = { d -> d.dismiss(); startSave() }
            )
        } else startSave()
    }

    // ---------------- worker ----------------
    override fun work(out: Uri?): String {
        val o = out!!
        val offlineOk = offlineSupported()
        when (mode) {
            1 -> {
                if (!offlineOk) throw IllegalStateException("هذا التحويل غير متاح بدون إنترنت. اختر «أونلاين» أو «تلقائي».")
                offline(o); return "تم التحويل بدون إنترنت (جودة أساسية)"
            }
            2 -> { online(o); return "تم التحويل أونلاين" }
            else -> {
                if (hasNet()) {
                    try { online(o); return "تم التحويل أونلاين (جودة أعلى)" }
                    catch (e: Throwable) {
                        if (!offlineOk) throw IllegalStateException("فشل التحويل الأونلاين: " + (e.message ?: "") )
                    }
                    offline(o)
                    return "تعذر الأونلاين فتم التحويل بدون إنترنت (جودة أساسية)"
                }
                if (!offlineOk) throw IllegalStateException("هذا التحويل يحتاج إنترنت ولا يوجد اتصال الآن")
                offline(o); return "لا يوجد إنترنت، تم التحويل بدون إنترنت (جودة أساسية)"
            }
        }
    }

    private fun offlineSupported() = !(ext == "pdf" && target == "pptx")

    // ---------------- online ----------------
    private fun online(out: Uri) {
        val boundary = "----pdftools" + System.nanoTime()
        var lastErr = "غير معروف"
        for (attempt in 1..3) {
            val conn = URL("https://cleverutils.com/api/v1/convert").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 20000
            conn.readTimeout = 180000
            conn.setChunkedStreamingMode(0)
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            try {
                conn.outputStream.use { os ->
                    os.write(("--$boundary\r\nContent-Disposition: form-data; name=\"to_format\"\r\n\r\n$target\r\n").toByteArray())
                    os.write(("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"input.$ext\"\r\nContent-Type: application/octet-stream\r\n\r\n").toByteArray())
                    contentResolver.openInputStream(src!!)!!.use { it.copyTo(os) }
                    os.write("\r\n--$boundary--\r\n".toByteArray())
                }
                val code = conn.responseCode
                val body = (if (code < 400) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText() ?: ""
                val js = try { JSONObject(body) } catch (_: Throwable) { null }
                val err = js?.optJSONObject("error")
                if (err != null) {
                    lastErr = err.optString("message", "خطأ")
                    if (err.optString("code") == "RATE_LIMITED") { Thread.sleep(2500); continue }
                    throw IllegalStateException(lastErr)
                }
                val data = js?.optJSONObject("data") ?: throw IllegalStateException("رد غير متوقع من الخدمة")
                var outUrl = data.optJSONObject("output")?.optString("url")
                var status = data.optString("status")
                val self = data.optJSONObject("links")?.optString("self")
                var tries = 0
                while (outUrl.isNullOrEmpty() && status != "failed" && !self.isNullOrEmpty() && tries < 60) {
                    Thread.sleep(2000); tries++
                    val c2 = URL(self).openConnection() as HttpURLConnection
                    val j2 = JSONObject(c2.inputStream.bufferedReader().readText()).optJSONObject("data")
                    status = j2?.optString("status") ?: "failed"
                    outUrl = j2?.optJSONObject("output")?.optString("url")
                }
                if (outUrl.isNullOrEmpty()) throw IllegalStateException("لم تنجح الخدمة في التحويل")
                val dl = URL(outUrl).openConnection() as HttpURLConnection
                dl.connectTimeout = 20000; dl.readTimeout = 180000
                if (dl.responseCode >= 400) throw IllegalStateException("تعذر تنزيل النتيجة")
                contentResolver.openOutputStream(out, "wt")!!.use { o -> dl.inputStream.use { it.copyTo(o) } }
                return
            } finally { conn.disconnect() }
        }
        throw IllegalStateException(lastErr)
    }

    // ---------------- offline ----------------
    private fun offline(out: Uri) {
        if (ext == "pdf") {
            when (target) {
                "txt" -> {
                    val t = pdfPages().joinToString("\n\n")
                    if (t.isBlank()) throw IllegalStateException("لا يوجد نص في الملف. إذا كان ممسوحًا استخدم أداة OCR أولًا.")
                    contentResolver.openOutputStream(out, "wt")!!.use { it.write(t.toByteArray(Charsets.UTF_8)) }
                }
                "docx" -> contentResolver.openOutputStream(out, "wt")!!.use { writeDocx(pdfPages(), it) }
                "xlsx" -> contentResolver.openOutputStream(out, "wt")!!.use { writeXlsx(pdfPages(), it) }
            }
            return
        }
        // to PDF
        val text: CharSequence = when (ext) {
            "txt" -> readAll(src!!).toString(Charsets.UTF_8)
            "md" -> Html.fromHtml(mdToHtml(readAll(src!!).toString(Charsets.UTF_8)), Html.FROM_HTML_MODE_LEGACY)
            "html", "htm" -> Html.fromHtml(readAll(src!!).toString(Charsets.UTF_8), Html.FROM_HTML_MODE_LEGACY)
            "docx" -> docxText()
            "xlsx" -> xlsxText()
            "pptx" -> pptxText()
            else -> throw IllegalStateException("صيغة غير مدعومة")
        }
        if (text.isBlank()) throw IllegalStateException("لا يوجد نص قابل للتحويل في الملف")
        contentResolver.openOutputStream(out, "wt")!!.use { textToPdf(text, it) }
    }

    private fun readAll(u: Uri): ByteArray = contentResolver.openInputStream(u)!!.use { it.readBytes() }

    private fun pdfPages(): List<String> {
        val doc = openDoc(src!!)
        try {
            val st = PDFTextStripper()
            st.sortByPosition = true
            val l = ArrayList<String>()
            for (p in 1..doc.numberOfPages) { st.startPage = p; st.endPage = p; l.add(st.getText(doc).trim()) }
            if (l.all { it.isBlank() }) throw IllegalStateException("لا يوجد نص في الملف. إذا كان ممسوحًا استخدم أداة OCR أولًا.")
            return l
        } finally { doc.close() }
    }

    private fun mdToHtml(md: String): String {
        val sb = StringBuilder()
        for (raw in md.lines()) {
            var l = raw.replace("&", "&amp;").replace("<", "&lt;")
            l = l.replace(Regex("\\*\\*(.+?)\\*\\*"), "<b>$1</b>").replace(Regex("\\*(.+?)\\*"), "<i>$1</i>")
            val h = Regex("^(#{1,6})\\s+(.*)").find(l)
            when {
                h != null -> { val n = h.groupValues[1].length; sb.append("<h$n>${h.groupValues[2]}</h$n>") }
                l.trimStart().startsWith("- ") || l.trimStart().startsWith("* ") -> sb.append("&bull; ${l.trimStart().drop(2)}<br>")
                l.isBlank() -> sb.append("<br>")
                else -> sb.append("$l<br>")
            }
        }
        return sb.toString()
    }

    private fun textToPdf(text: CharSequence, os: OutputStream) {
        val pw = 595; val ph = 842; val m = 40
        val width = pw - 2 * m
        val paint = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f; color = android.graphics.Color.BLACK }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setLineSpacing(2f, 1.1f).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
        val doc = PdfDocument()
        val avail = ph - 2 * m
        var line = 0
        var pn = 1
        while (line < layout.lineCount) {
            val top = layout.getLineTop(line)
            var end = line
            while (end < layout.lineCount && layout.getLineBottom(end) - top <= avail) end++
            if (end == line) end = line + 1
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, pn).create())
            val c = page.canvas
            c.save()
            c.translate(m.toFloat(), (m - top).toFloat())
            c.clipRect(0f, top.toFloat(), width.toFloat(), layout.getLineBottom(end - 1).toFloat())
            layout.draw(c)
            c.restore()
            doc.finishPage(page)
            line = end; pn++
        }
        doc.writeTo(os)
        doc.close()
    }

    private fun zipEntries(u: Uri, accept: (String) -> Boolean): List<Pair<String, ByteArray>> {
        val l = ArrayList<Pair<String, ByteArray>>()
        ZipInputStream(contentResolver.openInputStream(u)!!).use { z ->
            var e: ZipEntry? = z.nextEntry
            while (e != null) {
                if (accept(e.name)) l.add(Pair(e.name, z.readBytes()))
                e = z.nextEntry
            }
        }
        return l
    }

    private fun docxText(): CharSequence {
        val xml = zipEntries(src!!) { it == "word/document.xml" }.firstOrNull()?.second ?: throw IllegalStateException("ملف DOCX غير صالح")
        val sb = SpannableStringBuilder()
        val p = Xml.newPullParser()
        p.setInput(xml.inputStream(), "UTF-8")
        var inT = false
        var heading = false
        var start = 0
        var ev = p.eventType
        while (ev != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            when (ev) {
                org.xmlpull.v1.XmlPullParser.START_TAG -> when (p.name) {
                    "w:p" -> { start = sb.length; heading = false }
                    "w:pStyle" -> { val v = p.getAttributeValue(null, "w:val") ?: ""; if (v.startsWith("Heading") || v == "Title") heading = true }
                    "w:t" -> inT = true
                    "w:tab" -> sb.append("    ")
                    "w:br" -> sb.append("\n")
                }
                org.xmlpull.v1.XmlPullParser.TEXT -> if (inT) sb.append(p.text)
                org.xmlpull.v1.XmlPullParser.END_TAG -> when (p.name) {
                    "w:t" -> inT = false
                    "w:p" -> {
                        if (heading && sb.length > start) {
                            sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                            sb.setSpan(RelativeSizeSpan(1.4f), start, sb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                        sb.append("\n")
                    }
                }
            }
            ev = p.next()
        }
        return sb
    }

    private fun xlsxText(): CharSequence {
        val files = zipEntries(src!!) { it == "xl/sharedStrings.xml" || it.startsWith("xl/worksheets/sheet") }
        val shared = ArrayList<String>()
        files.firstOrNull { it.first == "xl/sharedStrings.xml" }?.let { f ->
            val p = Xml.newPullParser(); p.setInput(f.second.inputStream(), "UTF-8")
            var cur: StringBuilder? = null; var inT = false
            var ev = p.eventType
            while (ev != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    org.xmlpull.v1.XmlPullParser.START_TAG -> { if (p.name == "si") cur = StringBuilder(); if (p.name == "t") inT = true }
                    org.xmlpull.v1.XmlPullParser.TEXT -> if (inT) cur?.append(p.text)
                    org.xmlpull.v1.XmlPullParser.END_TAG -> { if (p.name == "t") inT = false; if (p.name == "si") { shared.add(cur.toString()); cur = null } }
                }
                ev = p.next()
            }
        }
        val sb = StringBuilder()
        var n = 0
        for (f in files.filter { it.first.startsWith("xl/worksheets/sheet") }.sortedBy { it.first.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }) {
            n++
            sb.append("— ورقة $n —\n")
            val p = Xml.newPullParser(); p.setInput(f.second.inputStream(), "UTF-8")
            var type = ""; var inV = false; var inIs = false; val row = ArrayList<String>(); var cell = StringBuilder()
            var ev = p.eventType
            while (ev != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    org.xmlpull.v1.XmlPullParser.START_TAG -> when (p.name) {
                        "row" -> row.clear()
                        "c" -> { type = p.getAttributeValue(null, "t") ?: ""; cell = StringBuilder() }
                        "v" -> inV = true
                        "t" -> inIs = true
                    }
                    org.xmlpull.v1.XmlPullParser.TEXT -> if (inV || inIs) cell.append(p.text)
                    org.xmlpull.v1.XmlPullParser.END_TAG -> when (p.name) {
                        "v" -> inV = false
                        "t" -> inIs = false
                        "c" -> row.add(if (type == "s") shared.getOrElse(cell.toString().toIntOrNull() ?: -1) { "" } else cell.toString())
                        "row" -> { if (row.any { it.isNotBlank() }) sb.append(row.joinToString("  |  ")).append("\n") }
                    }
                }
                ev = p.next()
            }
            sb.append("\n")
        }
        return sb
    }

    private fun pptxText(): CharSequence {
        val files = zipEntries(src!!) { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }
            .sortedBy { it.first.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
        val sb = StringBuilder()
        var n = 0
        for (f in files) {
            n++
            sb.append("— شريحة $n —\n")
            val p = Xml.newPullParser(); p.setInput(f.second.inputStream(), "UTF-8")
            var inT = false
            var ev = p.eventType
            while (ev != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    org.xmlpull.v1.XmlPullParser.START_TAG -> if (p.name == "a:t") inT = true
                    org.xmlpull.v1.XmlPullParser.TEXT -> if (inT) sb.append(p.text)
                    org.xmlpull.v1.XmlPullParser.END_TAG -> { if (p.name == "a:t") inT = false; if (p.name == "a:p") sb.append("\n") }
                }
                ev = p.next()
            }
            sb.append("\n")
        }
        return sb
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").filter { it.code >= 32 || it == '\t' }
    private fun isArabic(s: String) = s.any { it in '\u0600'..'\u06FF' }

    private fun zip(os: OutputStream, parts: List<Pair<String, String>>) {
        ZipOutputStream(os).use { z ->
            for ((n, c) in parts) { z.putNextEntry(ZipEntry(n)); z.write(c.toByteArray(Charsets.UTF_8)); z.closeEntry() }
        }
    }

    private fun writeDocx(pages: List<String>, os: OutputStream) {
        val body = StringBuilder()
        pages.forEachIndexed { i, pg ->
            if (i > 0) body.append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
            for (line in pg.lines()) {
                val t = line.trim()
                if (t.isEmpty()) { body.append("<w:p/>"); continue }
                val ar = isArabic(t)
                body.append("<w:p>")
                if (ar) body.append("<w:pPr><w:bidi/></w:pPr>")
                body.append("<w:r>")
                if (ar) body.append("<w:rPr><w:rtl/></w:rPr>")
                body.append("<w:t xml:space=\"preserve\">${esc(t)}</w:t></w:r></w:p>")
            }
        }
        zip(os, listOf(
            "[Content_Types].xml" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>",
            "_rels/.rels" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>",
            "word/document.xml" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>$body</w:body></w:document>"
        ))
    }

    private fun colName(i: Int): String { var n = i; var s = ""; do { s = ('A' + n % 26) + s; n = n / 26 - 1 } while (n >= 0); return s }

    private fun writeXlsx(pages: List<String>, os: OutputStream) {
        val rows = StringBuilder()
        var r = 0
        for (pg in pages) for (line in pg.lines()) {
            if (line.isBlank()) continue
            r++
            val cells = line.trim().split(Regex("\\s{2,}|\\t"))
            rows.append("<row r=\"$r\">")
            cells.forEachIndexed { ci, v -> rows.append("<c r=\"${colName(ci)}$r\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(v)}</t></is></c>") }
            rows.append("</row>")
        }
        zip(os, listOf(
            "[Content_Types].xml" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/></Types>",
            "_rels/.rels" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>",
            "xl/workbook.xml" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets><sheet name=\"Sheet1\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>",
            "xl/_rels/workbook.xml.rels" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/></Relationships>",
            "xl/worksheets/sheet1.xml" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>$rows</sheetData></worksheet>"
        ))
    }
}
