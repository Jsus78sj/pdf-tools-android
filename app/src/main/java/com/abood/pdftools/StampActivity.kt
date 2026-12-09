package com.abood.pdftools

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory

/** Watermark, page numbers, and crop margins in one screen. */
class StampActivity : ToolActivity() {
    override val toolTitle = "علامة مائية وترقيم وقص"
    override val toolSub = "أضف علامة مائية أو أرقام صفحات أو قص الهوامش"
    private var mode = 0
    private var pos = 1
    private var fmt = 0
    private lateinit var wmText: EditText
    private lateinit var cropIn: EditText
    private lateinit var wmBox: LinearLayout
    private lateinit var numBox: LinearLayout
    private lateinit var cropBox: LinearLayout

    override fun buildOptions(box: LinearLayout) {
        label(box, "العملية")
        chips(box, listOf("علامة مائية", "ترقيم الصفحات", "قص الهوامش"), 0) { mode = it; show() }
        wmBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        label(wmBox, "نص العلامة المائية")
        wmText = input(wmBox, "مثال: سري", init = "سري")
        numBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        label(numBox, "مكان الرقم")
        chips(numBox, listOf("يسار", "وسط", "يمين"), 1) { pos = it }
        label(numBox, "الشكل")
        chips(numBox, listOf("1", "1 / 10"), 0) { fmt = it }
        cropBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        label(cropBox, "نسبة القص من كل جهة (%)")
        cropIn = input(cropBox, "مثال: 5", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, "5")
        note(cropBox, "يقص نفس النسبة من الجهات الأربع لكل الصفحات. المحتوى لا يُحذف من الملف، يُخفى فقط.")
        box.addView(wmBox); box.addView(numBox); box.addView(cropBox)
        show()
    }

    private fun show() {
        wmBox.visibility = if (mode == 0) View.VISIBLE else View.GONE
        numBox.visibility = if (mode == 1) View.VISIBLE else View.GONE
        cropBox.visibility = if (mode == 2) View.VISIBLE else View.GONE
    }

    override fun validate(): String? {
        if (mode == 0 && wmText.text.isBlank()) return "اكتب نص العلامة"
        if (mode == 2) {
            val v = cropIn.text.toString().toFloatOrNull()
            if (v == null || v <= 0f || v >= 40f) return "أدخل نسبة بين 1 و 39"
        }
        return null
    }

    override fun suggestedName() = baseName(src!!) + arrayOf("_watermark", "_numbered", "_cropped")[mode] + ".pdf"

    private fun watermarkBitmap(text: String): Bitmap {
        val s = 1400
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, 120, 120, 120)
            textAlign = Paint.Align.CENTER
            textSize = 200f
            isFakeBoldText = true
        }
        val w = p.measureText(text)
        if (w > s * 0.95f) p.textSize = p.textSize * s * 0.95f / w
        c.rotate(-45f, s / 2f, s / 2f)
        c.drawText(text, s / 2f, s / 2f - (p.ascent() + p.descent()) / 2f, p)
        return b
    }

    override fun work(out: Uri?): String {
        val doc = openDoc(src!!)
        try {
            val n = doc.numberOfPages
            when (mode) {
                0 -> {
                    val img = LosslessFactory.createFromImage(doc, watermarkBitmap(wmText.text.toString().trim()))
                    for (page in doc.pages) {
                        val b = page.cropBox
                        val side = minOf(b.width, b.height) * 0.9f
                        val cs = PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)
                        cs.drawImage(img, b.lowerLeftX + (b.width - side) / 2, b.lowerLeftY + (b.height - side) / 2, side, side)
                        cs.close()
                    }
                }
                1 -> {
                    var i = 1
                    for (page in doc.pages) {
                        val b = page.cropBox
                        val t = if (fmt == 0) "$i" else "$i / $n"
                        val fs = 10f
                        val tw = PDType1Font.HELVETICA.getStringWidth(t) / 1000f * fs
                        val x = when (pos) { 0 -> b.lowerLeftX + 28f; 1 -> b.lowerLeftX + (b.width - tw) / 2; else -> b.lowerLeftX + b.width - 28f - tw }
                        val cs = PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)
                        cs.setNonStrokingColor(60, 60, 60)
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, fs)
                        cs.newLineAtOffset(x, b.lowerLeftY + 20f)
                        cs.showText(t)
                        cs.endText()
                        cs.close()
                        i++
                    }
                }
                else -> {
                    val k = cropIn.text.toString().toFloat() / 100f
                    for (page in doc.pages) {
                        val b = page.cropBox
                        page.cropBox = PDRectangle(b.lowerLeftX + b.width * k, b.lowerLeftY + b.height * k, b.width * (1 - 2 * k), b.height * (1 - 2 * k))
                    }
                }
            }
            contentResolver.openOutputStream(out!!, "wt")!!.use { doc.save(it) }
            return "تم التنفيذ على $n صفحة وحفظ الملف"
        } finally { doc.close() }
    }
}
