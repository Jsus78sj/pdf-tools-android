package com.abood.pdftools

import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject

class ExtractImagesActivity : ToolActivity() {
    override val toolTitle = "استخراج الصور"
    override val toolSub = "حفظ الصور الموجودة داخل PDF كملفات PNG"
    override val actionLabel = "اختيار المجلد واستخراج"
    override val needsSave = false
    private var tree: Uri? = null

    private val pickDir = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { t ->
        if (t != null) {
            tree = t
            bg({ work(t) }, { m -> resultView.text = m; resultView.visibility = View.VISIBLE; toast(m) })
        }
    }

    override fun onAction() {
        if (src == null) { toast("اختر ملفًا أولًا"); return }
        pickDir.launch(null)
    }

    override fun work(out: Uri?): String {
        val t = out!!
        val doc = openDoc(src!!)
        var n = 0
        try {
            val parent = DocumentsContract.buildDocumentUriUsingTree(t, DocumentsContract.getTreeDocumentId(t))
            val base = baseName(src!!)
            val seen = HashSet<Any>()
            var pageNo = 0
            for (page in doc.pages) {
                pageNo++
                val res = page.resources ?: continue
                for (name in res.xObjectNames.toList()) {
                    val x = try { res.getXObject(name) } catch (_: Throwable) { null }
                    if (x !is PDImageXObject) continue
                    if (x.width < 50 || x.height < 50) continue
                    if (!seen.add(x.cosObject)) continue
                    try {
                        val bmp = x.image
                        n++
                        val f = DocumentsContract.createDocument(contentResolver, parent, "image/png", "${base}_p${pageNo}_img$n.png")!!
                        contentResolver.openOutputStream(f, "wt")!!.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        bmp.recycle()
                    } catch (_: Throwable) { }
                }
            }
        } finally { doc.close() }
        return if (n == 0) "لم أجد صورًا داخل الملف (قد تكون الصفحات رسومًا أو نصًا فقط)" else "تم استخراج $n صورة"
    }
}
