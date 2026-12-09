package com.abood.pdftools

import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.EditText
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts

class PdfToImagesActivity : ToolActivity() {
    override val toolTitle = "PDF إلى صور"
    override val toolSub = "تحويل الصفحات إلى صور PNG أو JPG"
    override val actionLabel = "اختيار المجلد وتحويل"
    override val needsSave = false
    private var fmt = 0
    private var res = 1
    private lateinit var pagesIn: EditText
    private var tree: Uri? = null
    private var pageCount = 0

    private val pickDir = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { t ->
        if (t != null) { tree = t; startWork() }
    }

    override fun buildOptions(box: LinearLayout) {
        label(box, "الصيغة")
        chips(box, listOf("PNG", "JPG"), 0) { fmt = it }
        label(box, "الدقة")
        chips(box, listOf("عادية", "عالية", "عالية جدًا"), 1) { res = it }
        label(box, "الصفحات (اتركها فارغة لكل الصفحات)")
        pagesIn = input(box, "مثال: 1-3, 5")
    }

    override fun onPicked() {
        try {
            val s = PdfSource(this, src!!)
            pageCount = s.count
            s.close()
            setMeta("$pageCount صفحة")
        } catch (e: Throwable) { toast("تعذر فتح الملف") }
    }

    override fun onAction() {
        if (src == null) { toast("اختر ملفًا أولًا"); return }
        pickDir.launch(null)
    }

    private fun startWork() {
        bg({ work(tree) }, { msg -> resultView.text = msg; resultView.visibility = android.view.View.VISIBLE; toast(msg) })
    }

    override fun work(out: Uri?): String {
        val t = out!!
        val s = PdfSource(this, src!!)
        try {
            val idx = if (pagesIn.text.toString().isBlank()) (0 until s.count).toList() else parseRanges(pagesIn.text.toString(), s.count)
            val width = intArrayOf(1080, 1654, 2480)[res]
            val parent = DocumentsContract.buildDocumentUriUsingTree(t, DocumentsContract.getTreeDocumentId(t))
            val base = baseName(src!!)
            val ext = if (fmt == 0) "png" else "jpg"
            for (i in idx) {
                val bmp = s.render(i, width)
                val f = DocumentsContract.createDocument(contentResolver, parent, if (fmt == 0) "image/png" else "image/jpeg", "${base}_p${i + 1}.$ext")!!
                contentResolver.openOutputStream(f, "wt")!!.use {
                    if (fmt == 0) bmp.compress(Bitmap.CompressFormat.PNG, 100, it) else bmp.compress(Bitmap.CompressFormat.JPEG, 92, it)
                }
                bmp.recycle()
            }
            return "تم حفظ ${idx.size} صورة في المجلد"
        } finally { s.close() }
    }
}
