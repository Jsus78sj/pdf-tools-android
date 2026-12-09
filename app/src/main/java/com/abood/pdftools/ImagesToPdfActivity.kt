package com.abood.pdftools

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.widget.LinearLayout
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory

fun loadBitmapOriented(ctx: android.content.Context, u: Uri, maxSide: Int): Bitmap? {
    val bo = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, bo) }
    var sample = 1
    while (maxOf(bo.outWidth, bo.outHeight) / sample > maxSide * 2) sample *= 2
    val o = BitmapFactory.Options().apply { inSampleSize = sample }
    var bmp = ctx.contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, o) } ?: return null
    try {
        val ori = ctx.contentResolver.openInputStream(u)!!.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
        val deg = when (ori) { ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f; ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f }
        if (deg != 0f) {
            val m = Matrix(); m.postRotate(deg)
            val r = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            bmp.recycle(); bmp = r
        }
    } catch (_: Throwable) { }
    val m = maxOf(bmp.width, bmp.height)
    if (m > maxSide) {
        val k = maxSide.toFloat() / m
        val r = Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1), true)
        bmp.recycle(); bmp = r
    }
    return bmp
}

class ImagesToPdfActivity : ToolActivity() {
    override val toolTitle = "صور إلى PDF"
    override val toolSub = "تحويل صورة أو عدة صور إلى ملف PDF واحد"
    override val actionLabel = "إنشاء PDF"
    override val inputMimes = arrayOf("image/*")
    override val multiInput = true
    private var fit = 0
    private var q = 1

    override fun buildOptions(box: LinearLayout) {
        label(box, "حجم الصفحة")
        chips(box, listOf("مثل الصورة", "A4 عمودي"), 0) { fit = it }
        label(box, "الجودة")
        chips(box, listOf("عالية", "متوسطة", "صغيرة الحجم"), 1) { q = it }
        note(box, "الصفحات بنفس ترتيب اختيارك للصور.")
    }

    override fun suggestedName() = "images_${System.currentTimeMillis() / 1000}.pdf"

    override fun work(out: Uri?): String {
        val maxSide = intArrayOf(3000, 2200, 1500)[q]
        val jq = floatArrayOf(0.92f, 0.78f, 0.6f)[q]
        val doc = PDDocument()
        var n = 0
        try {
            for (u in srcs) {
                val bmp = loadBitmapOriented(this, u, maxSide) ?: continue
                val img = JPEGFactory.createFromImage(doc, bmp, jq)
                val page: PDPage
                var x = 0f; var y = 0f; var w: Float; var h: Float
                if (fit == 0) {
                    w = bmp.width * 0.5f; h = bmp.height * 0.5f
                    page = PDPage(PDRectangle(w, h))
                } else {
                    page = PDPage(PDRectangle.A4)
                    val pw = PDRectangle.A4.width; val ph = PDRectangle.A4.height
                    val k = minOf(pw / bmp.width, ph / bmp.height)
                    w = bmp.width * k; h = bmp.height * k
                    x = (pw - w) / 2; y = (ph - h) / 2
                }
                doc.addPage(page)
                val cs = PDPageContentStream(doc, page)
                cs.drawImage(img, x, y, w, h)
                cs.close()
                bmp.recycle()
                n++
            }
            if (n == 0) throw IllegalStateException("تعذر قراءة الصور")
            contentResolver.openOutputStream(out!!, "wt")!!.use { doc.save(it) }
        } finally { doc.close() }
        return "تم إنشاء PDF من $n صورة"
    }
}
