package com.abood.pdftools

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.util.concurrent.Executors

class Entry(val orig: Int, var rot: Int = 0, var sel: Boolean = false)

class PagesActivity : BaseActivity() {
    private lateinit var src: PdfSource
    private val entries = ArrayList<Entry>()
    private lateinit var rv: RecyclerView
    private lateinit var topBarRefs: UiKit.TopBarRefs
    private val exec = Executors.newSingleThreadExecutor()
    private val thumbs = LruCache<Int, Bitmap>(200)
    private lateinit var uri: Uri

    private val save = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { out ->
        if (out != null) doSave(out)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        styleSystemBars(R.color.bg_surface, R.color.bg_canvas)

        val u = intent.data
        if (u == null) { finish(); return }
        uri = u
        try {
            src = PdfSource(this, uri)
        } catch (_: Throwable) {
            toast("تعذر فتح الملف")
            finish()
            return
        }
        for (i in 0 until src.count) entries.add(Entry(i))

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c(R.color.bg_canvas))
        }

        val btnSave = UiKit.pillButton(
            this, "حفظ", R.drawable.ic_save,
            bgColor = c(R.color.brand_primary),
            textColor = c(R.color.brand_on_primary),
            heightDp = 38, horizPadDp = 14, textSizeSp = 13.5f
        ) {
            if (entries.isEmpty()) toast("لا توجد صفحات")
            else save.launch(baseName(uri) + "_edited.pdf")
        }

        topBarRefs = UiKit.topBar(
            this,
            titleText = "تنظيم الصفحات",
            subtitleText = "اضغط على الصفحات لتحديدها (${entries.size} صفحة)",
            trailing = listOf(btnSave)
        )
        root.addView(topBarRefs.root, LinearLayout.LayoutParams(-1, -2))

        val frame = FrameLayout(this)

        rv = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@PagesActivity, 3)
            clipToPadding = false
            setPadding(dp(10), dp(12), dp(10), dp(104))
        }
        rv.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(p: ViewGroup, t: Int): RecyclerView.ViewHolder {
                val card = FrameLayout(this@PagesActivity)
                val w = (screenW() - dp(20)) / 3 - dp(10)
                val lp = RecyclerView.LayoutParams(w, (w * 1.38f).toInt()).apply {
                    setMargins(dp(5), dp(5), dp(5), dp(5))
                }
                card.layoutParams = lp
                card.elevation = dpf(2)

                val iv = ImageView(this@PagesActivity).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setBackgroundColor(Color.WHITE)
                }
                card.addView(iv, FrameLayout.LayoutParams(-1, -1))

                val overlay = View(this@PagesActivity)
                card.addView(overlay, FrameLayout.LayoutParams(-1, -1))

                val numPill = TextView(this@PagesActivity).apply {
                    textSize = 11.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    setPadding(dp(8), dp(3), dp(8), dp(3))
                    background = UiKit.roundedBg(this@PagesActivity, Color.parseColor("#CC151821"), 999)
                }
                card.addView(numPill, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START).apply {
                    setMargins(dp(6), dp(6), dp(6), dp(6))
                })

                val rotPill = TextView(this@PagesActivity).apply {
                    textSize = 10.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    setPadding(dp(7), dp(2), dp(7), dp(2))
                    background = UiKit.roundedBg(this@PagesActivity, c(R.color.accent_amber), 999)
                    visibility = View.GONE
                }
                card.addView(rotPill, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
                    setMargins(dp(6), dp(6), dp(6), dp(6))
                })

                val checkBadge = FrameLayout(this@PagesActivity).apply {
                    background = UiKit.circleBg(this@PagesActivity, c(R.color.brand_primary), 2, Color.WHITE)
                    val ci = UiKit.iconView(this@PagesActivity, R.drawable.ic_check, 14, Color.WHITE)
                    addView(ci, FrameLayout.LayoutParams(dp(14), dp(14), Gravity.CENTER))
                    visibility = View.GONE
                }
                card.addView(checkBadge, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.TOP or Gravity.END).apply {
                    setMargins(dp(6), dp(6), dp(6), dp(6))
                })

                return object : RecyclerView.ViewHolder(card) {}
            }

            override fun getItemCount() = entries.size

            override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                val card = h.itemView as FrameLayout
                val iv = card.getChildAt(0) as ImageView
                val overlay = card.getChildAt(1)
                val numPill = card.getChildAt(2) as TextView
                val rotPill = card.getChildAt(3) as TextView
                val checkBadge = card.getChildAt(4) as FrameLayout

                val e = entries[pos]
                numPill.text = "${pos + 1}"
                if (e.rot != 0) {
                    rotPill.text = "${e.rot}°"
                    rotPill.visibility = View.VISIBLE
                } else {
                    rotPill.visibility = View.GONE
                }
                checkBadge.visibility = if (e.sel) View.VISIBLE else View.GONE
                overlay.setBackgroundColor(if (e.sel) c(R.color.selection_overlay) else Color.TRANSPARENT)

                val pad = if (e.sel) dp(3) else dp(1)
                card.setPadding(pad, pad, pad, pad)
                card.background = UiKit.roundedBg(
                    this@PagesActivity,
                    if (e.sel) c(R.color.brand_primary) else c(R.color.border_subtle),
                    12
                )

                card.setOnClickListener {
                    val idx = h.adapterPosition
                    if (idx != RecyclerView.NO_POSITION) {
                        entries[idx].sel = !entries[idx].sel
                        notifyItemChanged(idx)
                        updateSelectionSubtitle()
                    }
                }

                fun show(b: Bitmap) {
                    if (e.rot == 0) {
                        iv.setImageBitmap(b)
                    } else {
                        val m = Matrix()
                        m.postRotate(e.rot.toFloat())
                        iv.setImageBitmap(Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true))
                    }
                }
                val cached = thumbs.get(e.orig)
                if (cached != null) {
                    show(cached)
                    return
                }
                iv.setImageBitmap(null)
                val origIndex = e.orig
                exec.submit {
                    try {
                        val b = src.render(origIndex, 320)
                        thumbs.put(origIndex, b)
                        runOnUiThread {
                            val currentIdx = entries.indexOf(e)
                            if (currentIdx >= 0) notifyItemChanged(currentIdx)
                        }
                    } catch (_: Throwable) { }
                }
            }
        }
        frame.addView(rv, FrameLayout.LayoutParams(-1, -1))

        // Floating Obsidian Bottom Action Dock
        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = UiKit.roundedBg(this@PagesActivity, c(R.color.dock_bg), 22, 1, c(R.color.dock_border))
            elevation = dpf(10)
        }
        fun dockAction(label: String, iconRes: Int, tint: Int = c(R.color.dock_text), onClick: () -> Unit) {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(7), dp(10), dp(7))
                background = UiKit.rippleBg(this@PagesActivity, Color.TRANSPARENT, c(R.color.ripple_on_dark), 14)
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
            }
            box.addView(UiKit.iconView(this, iconRes, 20, tint))
            box.addView(TextView(this).apply {
                text = label
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(tint)
                setPadding(0, dp(3), 0, 0)
            })
            dock.addView(box, LinearLayout.LayoutParams(0, -2, 1f))
        }

        dockAction("الكل", R.drawable.ic_select_all) {
            val all = entries.any { !it.sel }
            entries.forEach { it.sel = all }
            rv.adapter?.notifyDataSetChanged()
            updateSelectionSubtitle()
        }
        dockAction("تدوير", R.drawable.ic_rotate) {
            if (entries.none { it.sel }) { toast("حدد صفحات أولًا"); return@dockAction }
            entries.filter { it.sel }.forEach { it.rot = (it.rot + 90) % 360 }
            rv.adapter?.notifyDataSetChanged()
        }
        dockAction("قبل", R.drawable.ic_chevron_next) { move(-1) }
        dockAction("بعد", R.drawable.ic_chevron_prev) { move(1) }
        dockAction("حذف", R.drawable.ic_delete, Color.parseColor("#FF7A70")) { deleteSel() }

        val dlp = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply {
            setMargins(dp(14), 0, dp(14), dp(16))
        }
        frame.addView(dock, dlp)
        root.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        updateSelectionSubtitle()
    }

    private fun updateSelectionSubtitle() {
        val sel = entries.count { it.sel }
        topBarRefs.subtitleView.text = if (sel == 0) {
            "اضغط على الصفحات لتحديدها (${entries.size} صفحة)"
        } else {
            "تم تحديد $sel من ${entries.size} صفحة"
        }
    }

    private fun deleteSel() {
        val n = entries.count { it.sel }
        if (n == 0) { toast("حدد صفحات أولًا"); return }
        UiKit.showStyledDialog(
            this,
            title = "حذف $n صفحة؟",
            subtitle = "لا يتأثر الملف الأصلي؛ سيتم تطبيق الحذف فقط عند حفظ النسخة الجديدة.",
            positiveText = "حذف",
            positiveDanger = true,
            onPositive = { dlg ->
                entries.removeAll { it.sel }
                rv.adapter?.notifyDataSetChanged()
                updateSelectionSubtitle()
                dlg.dismiss()
            }
        )
    }

    private fun move(d: Int) {
        if (entries.none { it.sel }) { toast("حدد صفحات أولًا"); return }
        if (d < 0) {
            for (i in 1 until entries.size) {
                if (entries[i].sel && !entries[i - 1].sel) {
                    val t = entries[i]; entries[i] = entries[i - 1]; entries[i - 1] = t
                }
            }
        } else {
            for (i in entries.size - 2 downTo 0) {
                if (entries[i].sel && !entries[i + 1].sel) {
                    val t = entries[i]; entries[i] = entries[i + 1]; entries[i + 1] = t
                }
            }
        }
        rv.adapter?.notifyDataSetChanged()
    }

    private fun doSave(out: Uri) {
        val list = entries.map { Pair(it.orig, it.rot) }
        bg({
            contentResolver.openInputStream(uri)!!.use { ins ->
                val doc = PDDocument.load(ins)
                val nd = PDDocument()
                try {
                    for ((o, r) in list) {
                        val p = doc.getPage(o)
                        val imp = nd.importPage(p)
                        imp.rotation = ((p.rotation + r) % 360 + 360) % 360
                    }
                    contentResolver.openOutputStream(out, "wt")!!.use { nd.save(it) }
                } finally { nd.close(); doc.close() }
            }
        }, { toast("تم الحفظ بنجاح") })
    }

    override fun onDestroy() {
        super.onDestroy()
        exec.shutdownNow()
        if (::src.isInitialized) src.close()
    }
}
