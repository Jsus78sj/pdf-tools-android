package com.abood.pdftools

import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import com.googlecode.tesseract.android.TessBaseAPI
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import java.io.File

class OcrActivity : ToolActivity() {
    override val toolTitle = "OCR عربي وإنجليزي"
    override val toolSub = "تحويل الممسوح إلى PDF قابل للبحث والنسخ"
    override val actionLabel = "تعرّف على النص وحفظ"
    private lateinit var pagesIn: EditText
    private var lang = 0

    override fun buildOptions(box: LinearLayout) {
        label(box, "لغة النص")
        chips(box, listOf("عربي + إنجليزي", "عربي", "إنجليزي"), 0) { lang = it }
        label(box, "الصفحات (فارغ = كل الصفحات)")
        pagesIn = input(box, "مثال: 1-3, 5")
        note(box, "يعمل بدون إنترنت. السرعة تعتمد على الجهاز (عدة ثوانٍ لكل صفحة). يضيف طبقة نص غير مرئية فوق الصفحة الأصلية، فيصير البحث والنسخ ممكنًا. بعد التنفيذ يظهر النص المستخرج أسفل الزر ويمكن تحديده ونسخه.")
    }

    override fun onPicked() { resultView.setTextIsSelectable(true) }

    override fun suggestedName() = baseName(src!!) + "_ocr.pdf"

    private fun findFont(): File? {
        val dir = File("/system/fonts")
        val all = dir.listFiles()?.filter { it.name.endsWith(".ttf") && it.name.contains("Arabic", true) } ?: return null
        return all.firstOrNull { it.name.contains("Naskh", true) && !it.name.contains("UI", true) }
            ?: all.firstOrNull { it.name.contains("Regular", true) } ?: all.firstOrNull()
    }

    override fun validate(): String? =
        if (findFont() == null) "لم أجد خطًا عربيًا في الجهاز لبناء طبقة النص" else null

    private fun prepareData(): String {
        val dir = File(filesDir, "tess/tessdata")
        dir.mkdirs()
        for (l in listOf("ara", "eng")) {
            val f = File(dir, "$l.traineddata")
            if (!f.exists() || f.length() < 1000) {
                assets.open("tessdata/$l.traineddata").use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            }
        }
        return File(filesDir, "tess").absolutePath
    }

    override fun work(out: Uri?): String {
        val fontFile = findFont()!!
        val base = prepareData()
        val langs = arrayOf("ara+eng", "ara", "eng")[lang]
        val tess = TessBaseAPI()
        if (!tess.init(base, langs)) throw IllegalStateException("تعذر تشغيل محرك OCR")
        val src0 = PdfSource(this, src!!)
        val doc = openDoc(src!!)
        val all = StringBuilder()
        var wordsTotal = 0
        try {
            val idx = if (pagesIn.text.toString().isBlank()) (0 until src0.count).toList() else parseRanges(pagesIn.text.toString(), src0.count)
            val font = PDType0Font.load(doc, fontFile)
            for (i in idx) {
                val bmp: Bitmap = src0.render(i, 1600)
                tess.setImage(bmp)
                val pageText = tess.getUTF8Text() ?: ""
                all.append("--- صفحة ${i + 1} ---\n").append(pageText.trim()).append("\n\n")
                val page = doc.getPage(i)
                val rot = ((page.rotation % 360) + 360) % 360
                if (rot == 0 && pageText.isNotBlank()) {
                    val box = page.cropBox
                    val cs = PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)
                    try {
                        val it = tess.resultIterator
                        it.begin()
                        do {
                            val w = it.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD)?.trim()
                            val r = it.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                            if (w.isNullOrEmpty() || r == null) continue
                            val fs = (r.height().toFloat() / bmp.height * box.height * 0.85f).coerceIn(4f, 60f)
                            val x = box.lowerLeftX + r.left.toFloat() / bmp.width * box.width
                            val y = box.lowerLeftY + box.height * (1f - r.bottom.toFloat() / bmp.height)
                            try {
                                cs.beginText()
                                cs.setRenderingMode(RenderingMode.NEITHER)
                                cs.setFont(font, fs)
                                cs.newLineAtOffset(x, y)
                                cs.showText(w)
                                cs.endText()
                                wordsTotal++
                            } catch (_: Throwable) { }
                        } while (it.next(TessBaseAPI.PageIteratorLevel.RIL_WORD))
                        it.delete()
                    } finally { cs.close() }
                }
                bmp.recycle()
            }
            contentResolver.openOutputStream(out!!, "wt")!!.use { doc.save(it) }
        } finally {
            tess.recycle(); src0.close(); doc.close()
        }
        val txt = all.toString()
        return "تم التعرف على $wordsTotal كلمة وحفظ الملف.\n\n" + txt.take(4000)
    }
}
