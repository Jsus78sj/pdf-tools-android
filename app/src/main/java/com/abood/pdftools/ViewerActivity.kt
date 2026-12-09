package com.abood.pdftools

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.util.concurrent.Executors

class PageAdapter(val act: BaseActivity, val src: PdfSource) : RecyclerView.Adapter<PageAdapter.VH>() {
    class VH(val card: FrameLayout, val iv: ImageView) : RecyclerView.ViewHolder(card)

    var invert = false
    private val exec = Executors.newSingleThreadExecutor()
    private val cache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 6).toInt().coerceAtMost(120 * 1024 * 1024)
    ) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val card = FrameLayout(act).apply {
            setBackgroundColor(Color.WHITE)
            elevation = act.dpf(4)
        }
        val iv = ImageView(act).apply {
            setBackgroundColor(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_XY
        }
        card.addView(iv, FrameLayout.LayoutParams(-1, -1))
        return VH(card, iv)
    }

    override fun getItemCount() = src.count

    override fun onBindViewHolder(h: VH, pos: Int) {
        val marginH = act.dp(12)
        val w = (act.pageWidth() - marginH * 2).coerceAtLeast(100)
        val s = src.size(pos)
        val hh = (w.toLong() * s[1] / s[0]).toInt().coerceAtLeast(1)
        val lp = RecyclerView.LayoutParams(w, hh).apply {
            setMargins(marginH, if (pos == 0) act.dp(12) else 0, marginH, act.dp(12))
        }
        h.card.layoutParams = lp
        h.iv.colorFilter = if (invert) android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(floatArrayOf(
            -1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f))) else null
        val key = "$pos@$w"
        val cached = cache.get(key)
        h.iv.tag = key
        if (cached != null) {
            h.iv.setImageBitmap(cached)
            return
        }
        h.iv.setImageBitmap(null)
        exec.submit {
            try {
                val b = src.render(pos, w)
                cache.put(key, b)
                act.runOnUiThread { if (h.iv.tag == key) h.iv.setImageBitmap(b) }
            } catch (_: Throwable) { }
        }
    }

    fun shutdown() { exec.shutdownNow() }
}

class ViewerActivity : BaseActivity() {
    private lateinit var src: PdfSource
    private lateinit var rv: RecyclerView
    private lateinit var indicator: TextView
    private lateinit var zoomLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        styleSystemBars(R.color.bg_surface, R.color.bg_viewer_desk)

        val uri = intent.data
        if (uri == null) { finish(); return }
        RecentStore.touch(this, uri, nameOf(uri))
        try {
            src = PdfSource(this, uri)
        } catch (_: Throwable) {
            toast("تعذر فتح الملف (قد يكون محميًا بكلمة مرور أو تالفًا)")
            finish()
            return
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c(R.color.bg_viewer_desk))
        }

        // Top Bar
        val btnSearch = UiKit.iconButton(
            this, R.drawable.ic_search, 40, 20,
            c(R.color.bg_surface_alt), c(R.color.text_primary),
            contentDesc = "بحث في الملف"
        ) { search() }
        val btnPages = UiKit.iconButton(
            this, R.drawable.ic_pages, 40, 19,
            c(R.color.accent_teal_soft), c(R.color.accent_teal),
            contentDesc = "تنظيم الصفحات"
        ) { open(PagesActivity::class.java) }
        val btnEdit = UiKit.pillButton(
            this, "تحرير", R.drawable.ic_edit,
            bgColor = c(R.color.brand_primary),
            textColor = c(R.color.brand_on_primary),
            heightDp = 38, horizPadDp = 14, textSizeSp = 13f
        ) { open(EditorActivity::class.java) }

        val btnMore = UiKit.iconButton(
            this, R.drawable.ic_select_all, 40, 20,
            c(R.color.bg_surface_alt), c(R.color.text_primary),
            contentDesc = "المزيد"
        ) { moreMenu() }
        val topBar = UiKit.topBar(
            this,
            titleText = nameOf(uri),
            subtitleText = "${src.count} صفحة",
            trailing = listOf(btnMore, btnSearch, btnPages, btnEdit)
        )
        root.addView(topBar.root, LinearLayout.LayoutParams(-1, -2))

        // Reading Desk + Floating Control Dock
        rv = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@ViewerActivity)
            setBackgroundColor(c(R.color.bg_viewer_desk))
            clipToPadding = false
            setPadding(0, 0, 0, dp(96))
        }
        val adapter = PageAdapter(this, src)
        rv.adapter = adapter

        val frame = FrameLayout(this)
        frame.addView(zoomHost(rv), FrameLayout.LayoutParams(-1, -1))

        // Floating Obsidian Pill Dock
        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = UiKit.roundedBg(
                this@ViewerActivity,
                c(R.color.dock_bg), 999, 1, c(R.color.dock_border)
            )
            elevation = dpf(10)
        }

        val btnZoomOut = UiKit.iconButton(
            this, R.drawable.ic_zoom_out, 38, 19,
            Color.TRANSPARENT, c(R.color.dock_text), c(R.color.ripple_on_dark),
            radiusDp = 999, contentDesc = "تصغير"
        ) {
            zoom = (zoom - 0.5f).coerceAtLeast(1f)
            applyZoom(rv)
            updateZoomLabel()
        }
        zoomLabel = TextView(this).apply {
            text = "100%"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(c(R.color.dock_text))
            setPadding(dp(8), dp(6), dp(8), dp(6))
            gravity = Gravity.CENTER
            background = UiKit.rippleBg(this@ViewerActivity, Color.TRANSPARENT, c(R.color.ripple_on_dark), 999)
            setOnClickListener {
                if (zoom != 1f) {
                    zoom = 1f
                    applyZoom(rv)
                    updateZoomLabel()
                }
            }
        }
        val btnZoomIn = UiKit.iconButton(
            this, R.drawable.ic_zoom_in, 38, 19,
            Color.TRANSPARENT, c(R.color.dock_text), c(R.color.ripple_on_dark),
            radiusDp = 999, contentDesc = "تكبير"
        ) {
            zoom = (zoom + 0.5f).coerceAtMost(3f)
            applyZoom(rv)
            updateZoomLabel()
        }

        val divider = View(this).apply { setBackgroundColor(c(R.color.dock_border)) }

        indicator = TextView(this).apply {
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(c(R.color.dock_text))
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = UiKit.rippleBg(
                this@ViewerActivity,
                c(R.color.dock_item_active),
                c(R.color.ripple_on_dark),
                999
            )
            setOnClickListener { gotoPage() }
        }

        dock.addView(btnZoomOut)
        dock.addView(zoomLabel)
        dock.addView(btnZoomIn)
        dock.addView(divider, LinearLayout.LayoutParams(dp(1), dp(22)).apply {
            marginStart = dp(6); marginEnd = dp(8)
        })
        dock.addView(indicator)

        val dlp = FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(18)
        }
        frame.addView(dock, dlp)
        root.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        val saved = RecentStore.get(this, uri)
        invertPages = getSharedPreferences("pdf_tools_prefs", MODE_PRIVATE).getBoolean("page_invert", false)
        adapter.invert = invertPages
        if (saved != null && saved.lastPage in 1 until src.count) {
            rv.post { (rv.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(saved.lastPage, 0); updateIndicator() }
            toast("تم الرجوع إلى آخر صفحة قرأتها: ${saved.lastPage + 1}")
        }
        updateIndicator()
        updateZoomLabel()
        rv.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(r: RecyclerView, dx: Int, dy: Int) { updateIndicator() }
        })
    }

    private var invertPages = false

    private fun curPage(): Int = (rv.layoutManager as LinearLayoutManager).findFirstVisibleItemPosition().coerceAtLeast(0)

    override fun onPause() {
        super.onPause()
        val u = intent.data
        if (u != null && ::rv.isInitialized) RecentStore.setPage(this, u, curPage())
    }

    private fun jump(p: Int) { (rv.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(p, 0) }

    private fun moreMenu() {
        val uri = intent.data!!
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var dlg: android.app.AlertDialog? = null
        fun item(label: String, onClick: () -> Unit) {
            box.addView(UiKit.pillButton(this, label,
                bgColor = c(R.color.bg_surface_alt), textColor = c(R.color.text_primary),
                rippleColor = c(R.color.ripple_surface), heightDp = 44, textSizeSp = 14f) { dlg?.dismiss(); onClick() },
                LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }
        val cur = curPage()
        val bms = RecentStore.get(this, uri)?.bookmarks ?: emptyList()
        item(if (bms.contains(cur)) "إزالة العلامة من صفحة ${cur + 1}" else "وضع علامة مرجعية على صفحة ${cur + 1}") {
            val added = RecentStore.toggleBookmark(this, uri, cur)
            toast(if (added) "تمت إضافة العلامة" else "تمت إزالة العلامة")
        }
        if (bms.isNotEmpty()) item("العلامات المرجعية (${bms.size})") { showBookmarks() }
        item("نسخ نص الصفحة ${cur + 1}") { copyPageText(cur) }
        item(if (invertPages) "إيقاف القراءة الليلية للصفحات" else "قراءة ليلية للصفحات (ألوان معكوسة)") {
            invertPages = !invertPages
            getSharedPreferences("pdf_tools_prefs", MODE_PRIVATE).edit().putBoolean("page_invert", invertPages).apply()
            (rv.adapter as PageAdapter).invert = invertPages
            rv.adapter?.notifyDataSetChanged()
        }
        dlg = UiKit.showStyledDialog(this, title = "خيارات القراءة", body = box, negativeText = "إغلاق")
    }

    private fun showBookmarks() {
        val uri = intent.data!!
        val bms = RecentStore.get(this, uri)?.bookmarks ?: return
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var dlg: android.app.AlertDialog? = null
        for (b in bms) {
            box.addView(UiKit.pillButton(this, "صفحة ${b + 1}",
                bgColor = c(R.color.brand_primary_soft), textColor = c(R.color.brand_primary),
                rippleColor = c(R.color.ripple_surface), heightDp = 42, textSizeSp = 14f) { dlg?.dismiss(); jump(b) },
                LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }
        dlg = UiKit.showStyledDialog(this, title = "العلامات المرجعية", body = ScrollView(this).apply { addView(box) }, negativeText = "إغلاق")
    }

    private fun copyPageText(p: Int) {
        val uri = intent.data!!
        bg({
            contentResolver.openInputStream(uri)!!.use { ins ->
                val doc = PDDocument.load(ins)
                try {
                    val st = PDFTextStripper()
                    st.startPage = p + 1; st.endPage = p + 1
                    st.getText(doc).trim()
                } finally { doc.close() }
            }
        }, { t ->
            if (t.isEmpty()) {
                toast("لا يوجد نص في هذه الصفحة. إذا كانت ممسوحة ضوئيًا استخدم أداة OCR.")
            } else {
                val tv = TextView(this).apply {
                    text = t
                    textSize = 14f
                    setTextIsSelectable(true)
                    setTextColor(c(R.color.text_primary))
                    setLineSpacing(dpf(3), 1f)
                    textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                }
                val sv = ScrollView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(-1, dp(320))
                    addView(tv)
                }
                UiKit.showStyledDialog(this, title = "نص الصفحة ${p + 1}", subtitle = "يمكنك تحديد جزء منه أو نسخه كله", body = sv,
                    positiveText = "نسخ الكل", onPositive = { d ->
                        val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("pdf", t))
                        toast("تم النسخ")
                        d.dismiss()
                    }, negativeText = "إغلاق")
            }
        })
    }

    private fun open(cls: Class<*>) {
        val i = Intent(this, cls)
        i.data = intent.data
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(i)
    }

    private fun updateIndicator() {
        val p = (rv.layoutManager as LinearLayoutManager).findFirstVisibleItemPosition().coerceAtLeast(0)
        indicator.text = "صفحة ${p + 1} / ${src.count}"
    }

    private fun updateZoomLabel() {
        zoomLabel.text = "${(zoom * 100).toInt()}%"
    }

    private fun gotoPage() {
        val et = UiKit.styledInput(this, "أدخل رقم الصفحة (1 - ${src.count})", InputType.TYPE_CLASS_NUMBER)
        UiKit.showStyledDialog(
            this,
            title = "الانتقال إلى صفحة",
            subtitle = "اختر أي رقم بين 1 و ${src.count}",
            body = et,
            positiveText = "انتقال",
            onPositive = { dlg ->
                val n = et.text.toString().trim().toIntOrNull()
                if (n != null && n in 1..src.count) {
                    (rv.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(n - 1, 0)
                    dlg.dismiss()
                } else {
                    toast("رقم صفحة غير صحيح")
                }
            }
        )
    }

    private fun search() {
        val et = UiKit.styledInput(this, "اكتب الكلمة أو العبارة للبحث...")
        UiKit.showStyledDialog(
            this,
            title = "بحث داخل المستند",
            subtitle = "سيتم فحص النصوص القابلة للقراءة في جميع الصفحات",
            body = et,
            positiveText = "بحث",
            onPositive = { dlg ->
                val q = et.text.toString().trim()
                if (q.isNotEmpty()) {
                    dlg.dismiss()
                    runSearch(q)
                }
            }
        )
    }

    private fun runSearch(q: String) {
        val uri = intent.data!!
        bg({
            val res = ArrayList<Pair<Int, String>>()
            contentResolver.openInputStream(uri)!!.use { ins ->
                val doc = PDDocument.load(ins)
                try {
                    val st = PDFTextStripper()
                    for (p in 1..doc.numberOfPages) {
                        st.startPage = p; st.endPage = p
                        val t = st.getText(doc).replace('\n', ' ')
                        val idx = t.indexOf(q, ignoreCase = true)
                        if (idx >= 0) {
                            val a = (idx - 30).coerceAtLeast(0)
                            val b = (idx + q.length + 45).coerceAtMost(t.length)
                            res.add(Pair(p, t.substring(a, b).trim()))
                        }
                    }
                } finally { doc.close() }
            }
            res
        }, { res ->
            if (res.isEmpty()) {
                toast("لا توجد نتائج. إذا كان الملف صورًا ممسوحة ضوئيًا فلا يمكن البحث فيه.")
            } else {
                val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                val sv = ScrollView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(-1, dp(320))
                    addView(listBox)
                }
                var resultsDialog: android.app.AlertDialog? = null
                for ((pageNum, snippet) in res) {
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(12), dp(10), dp(12), dp(10))
                        background = UiKit.rippleBg(
                            this@ViewerActivity,
                            c(R.color.bg_canvas), c(R.color.ripple_surface),
                            14, 1, c(R.color.border_subtle)
                        )
                        isClickable = true
                        isFocusable = true
                        setOnClickListener {
                            (rv.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(pageNum - 1, 0)
                            resultsDialog?.dismiss()
                        }
                    }
                    row.addView(
                        UiKit.badgePill(this, "صفحة $pageNum", c(R.color.brand_primary_soft), c(R.color.brand_primary), 11.5f),
                        LinearLayout.LayoutParams(-2, -2)
                    )
                    row.addView(TextView(this).apply {
                        text = "...$snippet..."
                        textSize = 13f
                        setTextColor(c(R.color.text_primary))
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(0, dp(6), 0, 0)
                        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                    })
                    listBox.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                }
                resultsDialog = UiKit.showStyledDialog(
                    this,
                    title = "نتائج البحث (${res.size})",
                    subtitle = "اضغط على أي نتيجة للانتقال مباشرة إلى صفحتها",
                    body = sv,
                    negativeText = "إغلاق"
                )
            }
        })
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::rv.isInitialized) (rv.adapter as? PageAdapter)?.shutdown()
        if (::src.isInitialized) src.close()
    }
}
