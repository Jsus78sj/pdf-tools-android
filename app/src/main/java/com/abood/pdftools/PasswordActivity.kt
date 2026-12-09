package com.abood.pdftools

import android.net.Uri
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy

class PasswordActivity : ToolActivity() {
    override val toolTitle = "كلمة سر PDF"
    override val toolSub = "حماية الملف بكلمة سر أو فك الحماية"
    override val actionLabel = "تنفيذ وحفظ"
    private var mode = 0
    private lateinit var pw: EditText
    private lateinit var pw2: EditText
    private lateinit var hint: android.widget.TextView
    private val pwType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD

    override fun buildOptions(box: LinearLayout) {
        label(box, "العملية")
        chips(box, listOf("حماية بكلمة سر", "فك الحماية"), 0) {
            mode = it
            pw2.visibility = if (it == 0) android.view.View.VISIBLE else android.view.View.GONE
            hint.text = if (it == 0) "بدون كلمة السر لا يمكن فتح الملف. احتفظ بها، لا يمكن استرجاعها." else "أدخل كلمة السر الحالية. يُحفظ نسخة جديدة بدون حماية."
        }
        pw = input(box, "كلمة السر", pwType)
        pw2 = input(box, "أعد كتابة كلمة السر", pwType)
        hint = android.widget.TextView(this)
        note(box, "")
        hint = box.getChildAt(box.childCount - 1) as android.widget.TextView
        hint.text = "بدون كلمة السر لا يمكن فتح الملف. احتفظ بها، لا يمكن استرجاعها."
    }

    override fun validate(): String? {
        val p = pw.text.toString()
        if (p.isEmpty()) return "أدخل كلمة السر"
        if (mode == 0 && p != pw2.text.toString()) return "كلمتا السر غير متطابقتين"
        return null
    }

    override fun suggestedName() = baseName(src!!) + if (mode == 0) "_protected.pdf" else "_unlocked.pdf"

    override fun work(out: Uri?): String {
        val p = pw.text.toString()
        if (mode == 0) {
            val doc = try { openDoc(src!!) } catch (e: Exception) { throw IllegalStateException("الملف محمي أصلًا. استخدم فك الحماية أولًا.") }
            try {
                val ap = AccessPermission()
                val policy = StandardProtectionPolicy(p, p, ap)
                policy.encryptionKeyLength = 128
                doc.protect(policy)
                contentResolver.openOutputStream(out!!, "wt")!!.use { doc.save(it) }
            } finally { doc.close() }
            return "تمت حماية الملف بكلمة سر"
        } else {
            val doc = try { openDoc(src!!, p) } catch (e: Exception) { throw IllegalStateException("كلمة السر غير صحيحة أو الملف غير محمي") }
            try {
                doc.isAllSecurityToBeRemoved = true
                contentResolver.openOutputStream(out!!, "wt")!!.use { doc.save(it) }
            } finally { doc.close() }
            return "تم فك الحماية وحفظ نسخة بدون كلمة سر"
        }
    }
}
