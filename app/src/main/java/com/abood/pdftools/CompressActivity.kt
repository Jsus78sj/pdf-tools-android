package com.abood.pdftools

import android.graphics.Bitmap
import android.net.Uri
import android.widget.LinearLayout
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.File

class CompressActivity : ToolActivity() {
    override val toolTitle = "ضغط PDF"
    override val toolSub = "تقليل حجم الملف مع عرض الحجم قبل وبعد"
    override val actionLabel = "ضغط وحفظ"
    private var level = 1
    private val quality = intArrayOf(80, 60, 40)
    private val maxDim = intArrayOf(2200, 1600, 1100)

    override fun buildOptions(box: LinearLayout) {
        label(box, "مستوى الضغط")
        chips(box, listOf("خفيف", "متوسط", "قوي"), 1) { level = it }
        note(box, "يعيد ضغط الصور داخل الملف. النص يبقى كما هو. كلما زاد الضغط قلّت جودة الصور. إذا ما صغر الملف ما يتم الحفظ.")
    }

    override fun suggestedName() = baseName(src!!) + "_compressed.pdf"

    override fun work(out: Uri?): String {
        val s = src!!
        val before = sizeOf(s)
        val tmp = File(cacheDir, "compress_tmp.pdf")
        val doc = openDoc(s)
        var changed = 0
        try {
            val done = HashSet<Any>()
            for (page in doc.pages) {
                val res = page.resources ?: continue
                for (name in res.xObjectNames.toList()) {
                    val x = try { res.getXObject(name) } catch (_: Throwable) { null }
                    if (x !is PDImageXObject) continue
                    if (x.isStencil || x.width * x.height < 40000) continue
                    if (x.softMask != null) continue
                    if (!done.add(x.cosObject)) continue
                    try {
                        var bmp = x.image
                        val m = maxOf(bmp.width, bmp.height)
                        if (m > maxDim[level]) {
                            val k = maxDim[level].toFloat() / m
                            val sc = Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1), true)
                            bmp.recycle()
                            bmp = sc
                        }
                        val jpg = JPEGFactory.createFromImage(doc, bmp, quality[level] / 100f)
                        res.put(name, jpg)
                        bmp.recycle()
                        changed++
                    } catch (_: Throwable) { }
                }
            }
            doc.save(tmp)
        } finally { doc.close() }
        val after = tmp.length()
        if (before in 1..after) {
            tmp.delete()
            return "الملف ما صغر (${fmtSize(before)}). غالبًا فيه صور قليلة أو مضغوط أصلًا، لذلك لم يتم الحفظ."
        }
        tmp.inputStream().use { i -> contentResolver.openOutputStream(out!!, "wt")!!.use { o -> i.copyTo(o) } }
        tmp.delete()
        val pct = if (before > 0) 100 - (after * 100 / before) else 0
        return "تم الضغط: ${fmtSize(before)} ← ${fmtSize(after)} (توفير $pct%، $changed صورة)"
    }
}
