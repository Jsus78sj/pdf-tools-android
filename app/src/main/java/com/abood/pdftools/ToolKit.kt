package com.abood.pdftools

import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import com.tom_roush.pdfbox.pdmodel.PDDocument

fun fmtSize(b: Long): String = when {
    b >= 1024L * 1024 -> String.format(java.util.Locale.US, "%.2f MB", b / 1048576.0)
    b >= 1024 -> String.format(java.util.Locale.US, "%.0f KB", b / 1024.0)
    else -> "$b B"
}

/** Common screen: pick a file, set options, run, save. Subclasses fill in the details. */
abstract class ToolActivity : BaseActivity() {
    abstract val toolTitle: String
    abstract val toolSub: String
    open val actionLabel = "تنفيذ وحفظ"
    open val outMime = "application/pdf"
    open val inputMimes: Array<String> = arrayOf("application/pdf")
    open val multiInput = false
    open val needsSave = true

    var src: Uri? = null
    var srcs: List<Uri> = emptyList()
    lateinit var fileName: TextView
    lateinit var fileMeta: TextView
    lateinit var opts: LinearLayout
    lateinit var resultView: TextView
    private lateinit var saver: ActivityResultLauncher<String>
    private lateinit var picker1: ActivityResultLauncher<Array<String>>
    private lateinit var pickerN: ActivityResultLauncher<Array<String>>

    open fun buildOptions(box: LinearLayout) {}
    open fun onPicked() {}
    open fun suggestedName(): String = baseName(src!!) + "_out.pdf"
    open fun validate(): String? = null
    /** Runs on a worker thread. Returns the message shown to the user. */
    abstract fun work(out: Uri?): String

    fun sizeOf(u: Uri): Long {
        try {
            contentResolver.query(u, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.SIZE)
                if (i >= 0 && c.moveToFirst()) return c.getLong(i)
            }
        } catch (_: Exception) { }
        return -1
    }

    fun openDoc(u: Uri, password: String = ""): PDDocument =
        contentResolver.openInputStream(u)!!.use { PDDocument.load(it, password) }

    fun persist(u: Uri) {
        try { contentResolver.takePersistableUriPermission(u, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
    }

    private fun picked(list: List<Uri>) {
        if (list.isEmpty()) return
        list.forEach { persist(it) }
        srcs = list
        src = list[0]
        fileName.text = if (list.size == 1) nameOf(list[0]) else "${list.size} ملفات"
        val total = list.sumOf { maxOf(sizeOf(it), 0L) }
        fileMeta.text = "الحجم: " + fmtSize(total)
        fileMeta.visibility = View.VISIBLE
        resultView.visibility = View.GONE
        onPicked()
    }

    fun setMeta(s: String) { fileMeta.text = s; fileMeta.visibility = View.VISIBLE }

    fun chips(box: LinearLayout, labels: List<String>, selected: Int, onSel: (Int) -> Unit) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val views = ArrayList<TextView>()
        fun paint(sel: Int) {
            views.forEachIndexed { i, tv ->
                val on = i == sel
                tv.setTextColor(if (on) c(R.color.brand_on_primary) else c(R.color.text_secondary))
                tv.background = UiKit.roundedBg(this, if (on) c(R.color.brand_primary) else c(R.color.bg_surface_alt), 999)
            }
        }
        labels.forEachIndexed { i, l ->
            val tv = TextView(this).apply {
                text = l
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(14), dp(8), dp(14), dp(8))
                setOnClickListener { paint(i); onSel(i) }
            }
            views.add(tv)
            row.addView(tv, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
        }
        paint(selected)
        val hs = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }
        box.addView(hs, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
    }

    fun label(box: LinearLayout, text: String) {
        box.addView(TextView(this).apply {
            this.text = text
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(c(R.color.text_secondary))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(0, dp(6), 0, dp(6))
        })
    }

    fun input(box: LinearLayout, hint: String, type: Int = InputType.TYPE_CLASS_TEXT, init: String = ""): EditText {
        val e = UiKit.styledInput(this, hint, type)
        if (init.isNotEmpty()) e.setText(init)
        box.addView(e, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        return e
    }

    fun note(box: LinearLayout, text: String) {
        box.addView(TextView(this).apply {
            this.text = text
            textSize = 12.5f
            setTextColor(c(R.color.text_secondary))
            setLineSpacing(dpf(2), 1f)
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
    }

    fun launchPick() { if (multiInput) pickerN.launch(inputMimes) else picker1.launch(inputMimes) }

    open fun mimeNow(): String = outMime
    fun startSave() { if (needsSave) saver.launch(suggestedName()) else run(null) }

    open fun onAction() {
        if (src == null) { toast("اختر ملفًا أولًا"); return }
        val err = validate()
        if (err != null) { toast(err); return }
        startSave()
    }

    private fun run(out: Uri?) {
        bg({ work(out) }, { msg ->
            resultView.text = msg
            resultView.visibility = View.VISIBLE
            toast(msg)
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        styleSystemBars(R.color.bg_surface, R.color.bg_canvas)
        saver = registerForActivityResult(object : ActivityResultContracts.CreateDocument(outMime) {
            override fun createIntent(context: android.content.Context, input: String): android.content.Intent =
                super.createIntent(context, input).setType(mimeNow())
        }) { out -> if (out != null) run(out) }
        picker1 = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) picked(listOf(u)) }
        pickerN = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { l -> picked(l) }

        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c(R.color.bg_canvas))
        }
        outer.addView(UiKit.topBar(this, toolTitle, toolSub).root, LinearLayout.LayoutParams(-1, -2))
        val sv = ScrollView(this).apply { isFillViewport = true }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(28))
        }

        val fileCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = UiKit.roundedBg(this@ToolActivity, c(R.color.bg_surface), 20, 1, c(R.color.border_subtle))
            elevation = dpf(2)
        }
        fileCard.addView(
            UiKit.iconBadge(this, R.drawable.ic_pdf_doc, 46, 23, c(R.color.brand_primary_soft), c(R.color.brand_primary), 14),
            LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(12) }
        )
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fileName = TextView(this).apply {
            text = if (multiInput) "لم تختر ملفات بعد" else "لم تختر ملفًا بعد"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(c(R.color.text_primary))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }
        fileMeta = TextView(this).apply {
            textSize = 12.5f
            setTextColor(c(R.color.text_secondary))
            visibility = View.GONE
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }
        col.addView(fileName)
        col.addView(fileMeta)
        fileCard.addView(col, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(10) })
        fileCard.addView(UiKit.pillButton(
            this, "اختيار",
            bgColor = c(R.color.bg_surface_alt),
            textColor = c(R.color.text_primary),
            rippleColor = c(R.color.ripple_surface),
            heightDp = 38, horizPadDp = 14, textSizeSp = 13f
        ) { launchPick() })
        root.addView(fileCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) })

        opts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(10))
            background = UiKit.roundedBg(this@ToolActivity, c(R.color.bg_surface), 20, 1, c(R.color.border_subtle))
        }
        buildOptions(opts)
        if (opts.childCount > 0) root.addView(opts, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) })

        root.addView(UiKit.pillButton(
            this, actionLabel, R.drawable.ic_save,
            bgColor = c(R.color.brand_primary),
            textColor = c(R.color.brand_on_primary),
            heightDp = 50
        ) { onAction() }, LinearLayout.LayoutParams(-1, -2))

        resultView = TextView(this).apply {
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(c(R.color.accent_emerald))
            setLineSpacing(dpf(3), 1f)
            visibility = View.GONE
            setPadding(dp(4), dp(16), dp(4), 0)
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }
        root.addView(resultView)
        sv.addView(root)
        outer.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(outer)
    }
}
