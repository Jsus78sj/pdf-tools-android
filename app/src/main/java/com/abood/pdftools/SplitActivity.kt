package com.abood.pdftools

import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import com.tom_roush.pdfbox.pdmodel.PDDocument

class SplitActivity : BaseActivity() {
    private var src: Uri? = null
    private var pages = 0
    private lateinit var fileCardHost: FrameLayout
    private lateinit var ranges: EditText
    private lateinit var every: EditText
    private lateinit var chunkPreview: TextView
    private var ranges2: List<Int> = emptyList()
    private var chunk = 1

    private val pick = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            try {
                contentResolver.takePersistableUriPermission(u, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) { }
            src = u
            bg({
                contentResolver.openInputStream(u)!!.use {
                    val d = PDDocument.load(it)
                    val n = d.numberOfPages
                    d.close()
                    n
                }
            }, { n ->
                pages = n
                renderFileCard()
                updateChunkPreview()
            })
        }
    }

    private val saveOne = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { out ->
        if (out != null) extract(out)
    }

    private val pickDir = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) splitToFolder(tree)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        styleSystemBars(R.color.bg_surface, R.color.bg_canvas)

        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c(R.color.bg_canvas))
        }
        val topBar = UiKit.topBar(this, "قص وتقسيم", "استخراج صفحات محددة أو تقسيم تلقائي")
        outer.addView(topBar.root, LinearLayout.LayoutParams(-1, -2))

        val sv = ScrollView(this).apply { isFillViewport = true }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(28))
        }

        // Dynamic File Card Host
        fileCardHost = FrameLayout(this)
        root.addView(fileCardHost, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) })
        renderFileCard()

        // Mode Card 1: Extract Specific Pages
        val card1 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = UiKit.roundedBg(this@SplitActivity, c(R.color.bg_surface), 20, 1, c(R.color.border_subtle))
            elevation = dpf(2)
        }
        val h1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        h1.addView(
            UiKit.iconBadge(this, R.drawable.ic_split, 42, 21, c(R.color.accent_amber_soft), c(R.color.accent_amber), 13),
            LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(12) }
        )
        val h1Col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        h1Col.addView(TextView(this).apply {
            text = "استخراج صفحات في ملف جديد"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(c(R.color.text_primary))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        h1Col.addView(TextView(this).apply {
            text = "مثال: 1-3, 5, 8-10 (يدعم الأرقام العربية)"
            textSize = 12.5f
            setTextColor(c(R.color.text_secondary))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        h1.addView(h1Col, LinearLayout.LayoutParams(0, -2, 1f))
        card1.addView(h1)

        ranges = UiKit.styledInput(this, "أدخل نطاق الصفحات مثل 1-3, 5")
        card1.addView(ranges, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })

        // Quick preset chips
        val presetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, dp(14))
        }
        fun presetChip(label: String, fillProvider: () -> String) {
            val tv = TextView(this).apply {
                text = label
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(c(R.color.text_secondary))
                background = UiKit.rippleBg(
                    this@SplitActivity,
                    c(R.color.bg_surface_alt), c(R.color.ripple_surface), 999
                )
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setOnClickListener {
                    if (src == null) toast("اختر ملفًا أولًا")
                    else ranges.setText(fillProvider())
                }
            }
            presetRow.addView(tv, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
        }
        presetChip("الصفحة الأولى") { "1" }
        presetChip("أول 3 صفحات") { "1-${minOf(3, pages.coerceAtLeast(1))}" }
        presetChip("الأخيرة") { "${pages.coerceAtLeast(1)}" }
        card1.addView(presetRow)

        val btnExtract = UiKit.pillButton(
            this, "استخراج وحفظ", R.drawable.ic_save,
            bgColor = c(R.color.brand_primary),
            textColor = c(R.color.brand_on_primary),
            heightDp = 48
        ) {
            if (src == null) { toast("اختر ملفًا أولًا"); return@pillButton }
            try {
                ranges2 = parseRanges(ranges.text.toString(), pages)
                saveOne.launch(baseName(src!!) + "_extract.pdf")
            } catch (e: Exception) {
                toast(e.message ?: "خطأ في الإدخال")
            }
        }
        card1.addView(btnExtract, LinearLayout.LayoutParams(-1, -2))
        root.addView(card1, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) })

        // Mode Card 2: Split Into Multiple Files
        val card2 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = UiKit.roundedBg(this@SplitActivity, c(R.color.bg_surface), 20, 1, c(R.color.border_subtle))
            elevation = dpf(2)
        }
        val h2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        h2.addView(
            UiKit.iconBadge(this, R.drawable.ic_folder, 42, 21, c(R.color.accent_blue_soft), c(R.color.accent_blue), 13),
            LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(12) }
        )
        val h2Col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        h2Col.addView(TextView(this).apply {
            text = "تقسيم تلقائي إلى عدة ملفات"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(c(R.color.text_primary))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        h2Col.addView(TextView(this).apply {
            text = "كل كم صفحة تريد إنشاء ملف منفصل؟"
            textSize = 12.5f
            setTextColor(c(R.color.text_secondary))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        h2.addView(h2Col, LinearLayout.LayoutParams(0, -2, 1f))
        card2.addView(h2)

        every = UiKit.styledInput(this, "عدد الصفحات في كل ملف (مثال: 2)", InputType.TYPE_CLASS_NUMBER)
        every.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { updateChunkPreview() }
            override fun afterTextChanged(s: Editable?) {}
        })
        card2.addView(every, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })

        chunkPreview = TextView(this).apply {
            textSize = 12.5f
            setTextColor(c(R.color.accent_blue))
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(4), dp(8), dp(4), dp(14))
            visibility = View.GONE
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }
        card2.addView(chunkPreview)

        val btnSplit = UiKit.pillButton(
            this, "تقسيم إلى مجلد", R.drawable.ic_folder,
            bgColor = c(R.color.bg_hero),
            textColor = c(R.color.text_on_hero),
            heightDp = 48
        ) {
            if (src == null) { toast("اختر ملفًا أولًا"); return@pillButton }
            val n = every.text.toString().toIntOrNull()
            if (n == null || n < 1) { toast("أدخل رقمًا صحيحًا"); return@pillButton }
            chunk = n
            toast("اختر المجلد الذي تُحفظ فيه الملفات")
            pickDir.launch(null)
        }
        card2.addView(btnSplit, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        root.addView(card2, LinearLayout.LayoutParams(-1, -2))

        sv.addView(root)
        outer.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(outer)
    }

    private fun renderFileCard() {
        fileCardHost.removeAllViews()
        val u = src
        if (u == null) {
            val empty = UiKit.emptyStateCard(
                this,
                R.drawable.ic_pdf_doc,
                c(R.color.accent_amber_soft),
                c(R.color.accent_amber),
                "اختر ملف PDF للبدء",
                "حدد المستند من جهازك لعرض عدد صفحاته وتقسيمه.",
                "اختيار ملف PDF"
            ) { pick.launch(arrayOf("application/pdf")) }
            fileCardHost.addView(empty, FrameLayout.LayoutParams(-1, -2))
            return
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = UiKit.roundedBg(this@SplitActivity, c(R.color.bg_surface), 20, 1, c(R.color.border_subtle))
            elevation = dpf(2)
        }
        card.addView(
            UiKit.iconBadge(this, R.drawable.ic_pdf_doc, 46, 23, c(R.color.brand_primary_soft), c(R.color.brand_primary), 14),
            LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(12) }
        )
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(this).apply {
            text = nameOf(u)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(c(R.color.text_primary))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        col.addView(
            UiKit.badgePill(this, "$pages صفحة", c(R.color.accent_amber_soft), c(R.color.accent_amber), 12f),
            LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) }
        )
        card.addView(col, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(10) })

        val changeBtn = UiKit.pillButton(
            this, "تغيير",
            bgColor = c(R.color.bg_surface_alt),
            textColor = c(R.color.text_primary),
            rippleColor = c(R.color.ripple_surface),
            heightDp = 38, horizPadDp = 14, textSizeSp = 13f
        ) { pick.launch(arrayOf("application/pdf")) }
        card.addView(changeBtn)
        fileCardHost.addView(card, FrameLayout.LayoutParams(-1, -2))
    }

    private fun updateChunkPreview() {
        val n = every.text.toString().toIntOrNull()
        if (src != null && pages > 0 && n != null && n >= 1) {
            val parts = (pages + n - 1) / n
            chunkPreview.text = "سينتج عن التقسيم $parts ملف PDF داخل المجلد المختار"
            chunkPreview.visibility = View.VISIBLE
        } else {
            chunkPreview.visibility = View.GONE
        }
    }

    private fun extract(out: Uri) {
        val s = src!!
        val idx = ranges2
        bg({
            contentResolver.openInputStream(s)!!.use { ins ->
                val doc = PDDocument.load(ins)
                val nd = PDDocument()
                try {
                    for (i in idx) nd.importPage(doc.getPage(i))
                    contentResolver.openOutputStream(out, "wt")!!.use { nd.save(it) }
                } finally { nd.close(); doc.close() }
            }
        }, { toast("تم الاستخراج (${idx.size} صفحة)") })
    }

    private fun splitToFolder(tree: Uri) {
        val s = src!!
        val n = chunk
        val base = baseName(s)
        bg({
            var count = 0
            contentResolver.openInputStream(s)!!.use { ins ->
                val doc = PDDocument.load(ins)
                try {
                    val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                    var start = 0
                    var part = 1
                    while (start < doc.numberOfPages) {
                        val nd = PDDocument()
                        try {
                            val end = minOf(start + n, doc.numberOfPages)
                            for (i in start until end) nd.importPage(doc.getPage(i))
                            val f = DocumentsContract.createDocument(contentResolver, parent, "application/pdf", "${base}_part$part.pdf")!!
                            contentResolver.openOutputStream(f, "wt")!!.use { nd.save(it) }
                        } finally { nd.close() }
                        start += n
                        part++
                        count++
                    }
                } finally { doc.close() }
            }
            count
        }, { cCount -> toast("تم إنشاء $cCount ملف") })
    }
}
