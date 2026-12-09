package com.abood.pdftools

import android.net.Uri
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDListBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField

class FormActivity : ToolActivity() {
    override val toolTitle = "تعبئة النماذج"
    override val toolSub = "تعبئة حقول PDF التفاعلية وحفظها"
    override val actionLabel = "حفظ النموذج"
    private val views = LinkedHashMap<String, View>()

    override fun buildOptions(box: LinearLayout) {
        note(box, "اختر ملف نموذج PDF يحتوي حقولًا تفاعلية، وستظهر الحقول هنا لتعبئتها.")
    }

    override fun suggestedName() = baseName(src!!) + "_filled.pdf"

    override fun onPicked() {
        opts.removeAllViews()
        views.clear()
        try {
            val doc = openDoc(src!!)
            try {
                val form = doc.documentCatalog.acroForm
                if (form == null) { note(opts, "لا توجد حقول نموذج تفاعلية في هذا الملف. استخدم المحرر لإضافة نص فوق الصفحة."); return }
                var n = 0
                for (f in form.fieldTree) {
                    val name = f.fullyQualifiedName ?: continue
                    val title = f.alternateFieldName?.takeIf { it.isNotBlank() } ?: name
                    when (f) {
                        is PDTextField -> {
                            label(opts, title)
                            views[name] = input(opts, "القيمة", init = f.valueAsString ?: "")
                            n++
                        }
                        is PDCheckBox -> {
                            val cb = CheckBox(this).apply {
                                text = title
                                isChecked = f.isChecked
                                setTextColor(c(R.color.text_primary))
                            }
                            opts.addView(cb)
                            views[name] = cb
                            n++
                        }
                        is PDComboBox, is PDListBox, is PDRadioButton -> {
                            val opt = when (f) { is PDComboBox -> f.options; is PDListBox -> f.options; is PDRadioButton -> f.onValues.toList(); else -> null }
                            label(opts, title + if (!opt.isNullOrEmpty()) "  (" + opt.joinToString(" / ") + ")" else "")
                            views[name] = input(opts, "اكتب إحدى القيم", init = f.valueAsString ?: "")
                            n++
                        }
                        else -> {}
                    }
                }
                if (n == 0) note(opts, "لا توجد حقول قابلة للتعبئة في هذا الملف.")
                setMeta("$n حقل")
            } finally { doc.close() }
        } catch (e: Throwable) {
            note(opts, "تعذر قراءة الملف: " + (e.message ?: ""))
        }
    }

    override fun work(out: Uri?): String {
        val doc = openDoc(src!!)
        var filled = 0
        val failed = ArrayList<String>()
        try {
            val form = doc.documentCatalog.acroForm ?: throw IllegalStateException("لا توجد حقول")
            form.needAppearances = true
            for ((name, v) in views) {
                val f = form.getField(name) ?: continue
                try {
                    when (f) {
                        is PDCheckBox -> { if ((v as CheckBox).isChecked) f.check() else f.unCheck() }
                        else -> { val t = (v as EditText).text.toString(); if (t != (f.valueAsString ?: "")) f.setValue(t) }
                    }
                    filled++
                } catch (_: Throwable) { failed.add(name) }
            }
            contentResolver.openOutputStream(out!!, "wt")!!.use { doc.save(it) }
        } finally { doc.close() }
        return "تم حفظ النموذج." + if (failed.isNotEmpty()) " تعذر تعبئة ${failed.size} حقل (غالبًا نص عربي في حقل بخط غير داعم)." else ""
    }
}
