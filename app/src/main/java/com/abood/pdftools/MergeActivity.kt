package com.abood.pdftools

import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility

class MergeActivity : BaseActivity() {
    private val files = ArrayList<Uri>()
    private lateinit var list: LinearLayout
    private lateinit var topBarRefs: UiKit.TopBarRefs
    private lateinit var mergeBtn: LinearLayout

    private val pick = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        for (u in uris) {
            try {
                contentResolver.takePersistableUriPermission(u, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) { }
            files.add(u)
        }
        refresh()
    }

    private val save = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { out ->
        if (out != null) doMerge(out)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        styleSystemBars(R.color.bg_surface, R.color.bg_surface)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c(R.color.bg_canvas))
        }

        topBarRefs = UiKit.topBar(this, "دمج ملفات", "أضف ملفين على الأقل للدمج")
        root.addView(topBarRefs.root, LinearLayout.LayoutParams(-1, -2))

        val sv = ScrollView(this).apply { isFillViewport = true }
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }
        sv.addView(list)
        root.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))

        // Sticky Bottom Bar
        val bottomWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c(R.color.bg_surface))
        }
        bottomWrap.addView(View(this).apply { setBackgroundColor(c(R.color.border_subtle)) }, LinearLayout.LayoutParams(-1, dp(1)))
        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(14))
        }
        val addBtn = UiKit.pillButton(
            this, "إضافة ملفات", R.drawable.ic_add,
            bgColor = c(R.color.bg_surface_alt),
            textColor = c(R.color.text_primary),
            rippleColor = c(R.color.ripple_surface),
            strokeWidthDp = 1,
            strokeColor = c(R.color.border_strong),
            heightDp = 48, horizPadDp = 16
        ) { pick.launch(arrayOf("application/pdf")) }

        mergeBtn = UiKit.pillButton(
            this, "دمج وحفظ", R.drawable.ic_merge,
            bgColor = c(R.color.brand_primary),
            textColor = c(R.color.brand_on_primary),
            heightDp = 48, horizPadDp = 16
        ) {
            if (files.size < 2) toast("أضف ملفين على الأقل") else save.launch("merged.pdf")
        }

        bottomRow.addView(addBtn, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(10) })
        bottomRow.addView(mergeBtn, LinearLayout.LayoutParams(0, -2, 1.2f))
        bottomWrap.addView(bottomRow)
        root.addView(bottomWrap, LinearLayout.LayoutParams(-1, -2))

        setContentView(root)
        refresh()
    }

    private fun refresh() {
        list.removeAllViews()
        topBarRefs.subtitleView.text = when (files.size) {
            0 -> "أضف ملفين على الأقل للدمج"
            1 -> "ملف واحد محدد — أضف ملفاً آخر"
            2 -> "ملفان جاهزان للدمج"
            else -> "${files.size} ملفات جاهزة للدمج"
        }
        mergeBtn.alpha = if (files.size >= 2) 1f else 0.45f

        if (files.isEmpty()) {
            val empty = UiKit.emptyStateCard(
                this,
                R.drawable.ic_merge,
                c(R.color.accent_blue_soft),
                c(R.color.accent_blue),
                "لم تضف أي ملف PDF بعد",
                "سيتم دمج الملفات بنفس الترتيب الظاهر في القائمة، ويمكنك رفع أو خفض أي ملف بسهولة.",
                "اختيار ملفات PDF"
            ) { pick.launch(arrayOf("application/pdf")) }
            list.addView(empty, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })
            return
        }

        list.addView(UiKit.sectionHeader(this, "ترتيب الدمج (${files.size})"))

        files.forEachIndexed { i, u ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(12), dp(12), dp(12))
                background = UiKit.roundedBg(
                    this@MergeActivity,
                    c(R.color.bg_surface), 18, 1, c(R.color.border_subtle)
                )
                elevation = dpf(1)
            }

            // Order Number Circle
            val num = TextView(this).apply {
                text = "${i + 1}"
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(c(R.color.accent_blue))
                gravity = Gravity.CENTER
                background = UiKit.circleBg(this@MergeActivity, c(R.color.accent_blue_soft))
            }
            card.addView(num, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(12) })

            val nameCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            nameCol.addView(TextView(this).apply {
                text = nameOf(u)
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(c(R.color.text_primary))
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            })
            card.addView(nameCol, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })

            val upBtn = UiKit.iconButton(
                this, R.drawable.ic_arrow_up, 36, 18,
                c(R.color.bg_surface_alt), c(R.color.text_primary),
                radiusDp = 11, contentDesc = "تحريك لأعلى"
            ) {
                if (i > 0) { files.add(i - 1, files.removeAt(i)); refresh() }
            }.apply { alpha = if (i > 0) 1f else 0.35f }

            val downBtn = UiKit.iconButton(
                this, R.drawable.ic_arrow_down, 36, 18,
                c(R.color.bg_surface_alt), c(R.color.text_primary),
                radiusDp = 11, contentDesc = "تحريك لأسفل"
            ) {
                if (i < files.size - 1) { files.add(i + 1, files.removeAt(i)); refresh() }
            }.apply { alpha = if (i < files.size - 1) 1f else 0.35f }

            val rmBtn = UiKit.iconButton(
                this, R.drawable.ic_close, 36, 17,
                c(R.color.accent_red_soft), c(R.color.accent_red),
                radiusDp = 11, contentDesc = "إزالة الملف"
            ) {
                files.removeAt(i); refresh()
            }

            card.addView(upBtn, LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(6) })
            card.addView(downBtn, LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(6) })
            card.addView(rmBtn)

            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        }
    }

    private fun doMerge(out: Uri) {
        val inputs = ArrayList<Uri>(files)
        bg({
            val streams = inputs.map { contentResolver.openInputStream(it)!! }
            try {
                contentResolver.openOutputStream(out, "wt")!!.use { os ->
                    val m = PDFMergerUtility()
                    for (s in streams) m.addSource(s)
                    m.destinationStream = os
                    m.mergeDocuments(MemoryUsageSetting.setupMainMemoryOnly())
                }
            } finally {
                streams.forEach { try { it.close() } catch (_: Exception) { } }
            }
        }, {
            toast("تم الدمج والحفظ بنجاح")
            files.clear()
            refresh()
        })
    }
}
