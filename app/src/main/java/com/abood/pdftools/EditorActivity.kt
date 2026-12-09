package com.abood.pdftools

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.net.Uri
import android.os.Bundle
import android.util.LruCache
import android.view.*
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import java.util.concurrent.Executors

class Stroke(val pts: ArrayList<Float>, val color: Int, val width: Float, val alpha: Int)
class TextItem(var text: String, var x: Float, var y: Float, val color: Int, val size: Float)
class ImgItem(val bmp: Bitmap, var x: Float, var y: Float, val w: Float)
class PageAnnots { val items = ArrayList<Any>() }

fun textPaint(it: TextItem, W: Float): Paint {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = it.color
    p.textSize = it.size * W
    return p
}

fun drawAnnots(c: Canvas, items: List<Any>, W: Float, H: Float) {
    for (it in items) {
        when (it) {
            is Stroke -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                p.style = Paint.Style.STROKE
                p.strokeCap = Paint.Cap.ROUND
                p.strokeJoin = Paint.Join.ROUND
                p.color = it.color
                p.alpha = it.alpha
                p.strokeWidth = it.width * W
                val path = Path()
                if (it.pts.size >= 2) {
                    path.moveTo(it.pts[0] * W, it.pts[1] * H)
                    if (it.pts.size == 2) path.lineTo(it.pts[0] * W + 0.1f, it.pts[1] * H)
                    var i = 2
                    while (i < it.pts.size) {
                        path.lineTo(it.pts[i] * W, it.pts[i + 1] * H)
                        i += 2
                    }
                    c.drawPath(path, p)
                }
            }
            is TextItem -> {
                val p = textPaint(it, W)
                val lh = p.fontSpacing
                it.text.split("\n").forEachIndexed { i, line ->
                    c.drawText(line, it.x * W, it.y * H + (i + 1) * lh - p.descent(), p)
                }
            }
            is ImgItem -> {
                val w = it.w * W
                val h = w * it.bmp.height / it.bmp.width
                c.drawBitmap(
                    it.bmp, null,
                    RectF(it.x * W, it.y * H, it.x * W + w, it.y * H + h),
                    Paint(Paint.FILTER_BITMAP_FLAG)
                )
            }
        }
    }
}

const val T_SCROLL = 0
const val T_PEN = 1
const val T_HI = 2
const val T_TEXT = 3
const val T_MOVE = 4
const val T_ERASE = 5

class AnnotView(ctx: Context, val host: EditorActivity) : View(ctx) {
    var annots: PageAnnots? = null
    var pageIndex = 0
    private var cur: Stroke? = null
    private var moving: Any? = null
    private var lx = 0f
    private var ly = 0f

    override fun onDraw(c: Canvas) {
        val a = annots ?: return
        drawAnnots(c, a.items, width.toFloat(), height.toFloat())
    }

    private fun hit(nx: Float, ny: Float): Any? {
        val a = annots ?: return null
        val W = width.toFloat()
        val H = height.toFloat()
        for (i in a.items.indices.reversed()) {
            val it = a.items[i]
            when (it) {
                is TextItem -> {
                    val p = textPaint(it, W)
                    val lines = it.text.split("\n")
                    val w = lines.maxOf { l -> p.measureText(l) } / W
                    val h = lines.size * p.fontSpacing / H
                    if (nx >= it.x - 0.02f && nx <= it.x + w + 0.02f && ny >= it.y - 0.01f && ny <= it.y + h + 0.01f) return it
                }
                is ImgItem -> {
                    val w = it.w
                    val h = it.w * W * it.bmp.height / it.bmp.width / H
                    if (nx >= it.x && nx <= it.x + w && ny >= it.y && ny <= it.y + h) return it
                }
                is Stroke -> {
                    var k = 0
                    val tol = 0.03f
                    while (k < it.pts.size) {
                        if (Math.abs(it.pts[k] - nx) < tol && Math.abs(it.pts[k + 1] - ny) < tol * W / H) return it
                        k += 2
                    }
                }
            }
        }
        return null
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val tool = host.tool
        if (tool == T_SCROLL || annots == null) return false
        val nx = e.x / width
        val ny = e.y / height
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                when (tool) {
                    T_PEN, T_HI -> {
                        val s = if (tool == T_PEN) Stroke(arrayListOf(nx, ny), host.penColor, 0.006f, 255)
                        else Stroke(arrayListOf(nx, ny), host.hiColor, 0.035f, 110)
                        cur = s
                        annots!!.items.add(s)
                    }
                    T_MOVE -> { moving = hit(nx, ny); lx = nx; ly = ny }
                    T_ERASE -> { val h = hit(nx, ny); if (h != null) annots!!.items.remove(h) }
                    T_TEXT -> { host.askText(this, nx, ny) }
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                when (tool) {
                    T_PEN, T_HI -> { cur?.pts?.add(nx); cur?.pts?.add(ny) }
                    T_MOVE -> {
                        val m = moving
                        val dx = nx - lx
                        val dy = ny - ly
                        when (m) {
                            is TextItem -> { m.x += dx; m.y += dy }
                            is ImgItem -> { m.x += dx; m.y += dy }
                            is Stroke -> {
                                var k = 0
                                while (k < m.pts.size) {
                                    m.pts[k] = m.pts[k] + dx
                                    m.pts[k + 1] = m.pts[k + 1] + dy
                                    k += 2
                                }
                            }
                        }
                        lx = nx
                        ly = ny
                    }
                    T_ERASE -> { val h = hit(nx, ny); if (h != null) annots!!.items.remove(h) }
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                cur = null
                moving = null
                return true
            }
        }
        return true
    }
}

class SigView(ctx: Context) : View(ctx) {
    val pts = ArrayList<ArrayList<Float>>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.parseColor("#0D2A8C")
    }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.parseColor("#D8D4C9")
        pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
    }

    fun clear() {
        pts.clear()
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.WHITE)
        val guideY = height * 0.74f
        c.drawLine(width * 0.08f, guideY, width * 0.92f, guideY, guidePaint)
        for (s in pts) {
            val p = Path()
            p.moveTo(s[0], s[1])
            if (s.size == 2) p.lineTo(s[0] + 0.1f, s[1])
            var i = 2
            while (i < s.size) {
                p.lineTo(s[i], s[i + 1])
                i += 2
            }
            c.drawPath(p, paint)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent.requestDisallowInterceptTouchEvent(true)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> pts.add(arrayListOf(e.x, e.y))
            MotionEvent.ACTION_MOVE -> {
                if (pts.isNotEmpty()) {
                    pts.last().add(e.x)
                    pts.last().add(e.y)
                }
            }
        }
        invalidate()
        return true
    }

    fun toBitmap(): Bitmap? {
        if (pts.isEmpty()) return null
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = 0f
        var maxY = 0f
        for (s in pts) {
            var i = 0
            while (i < s.size) {
                minX = minOf(minX, s[i]); maxX = maxOf(maxX, s[i])
                minY = minOf(minY, s[i + 1]); maxY = maxOf(maxY, s[i + 1])
                i += 2
            }
        }
        val pad = 8f
        val w = (maxX - minX + 2 * pad).toInt().coerceAtLeast(10)
        val h = (maxY - minY + 2 * pad).toInt().coerceAtLeast(10)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.translate(-minX + pad, -minY + pad)
        for (s in pts) {
            val p = Path()
            p.moveTo(s[0], s[1])
            if (s.size == 2) p.lineTo(s[0] + 0.1f, s[1])
            var i = 2
            while (i < s.size) {
                p.lineTo(s[i], s[i + 1])
                i += 2
            }
            c.drawPath(p, paint)
        }
        return b
    }
}

class EditorActivity : BaseActivity() {
    private lateinit var src: PdfSource
    private lateinit var uri: Uri
    private lateinit var rv: RecyclerView
    private lateinit var topBarRefs: UiKit.TopBarRefs
    private lateinit var swatchRow: LinearLayout

    val annots = HashMap<Int, PageAnnots>()
    var tool = T_SCROLL
    var penColor = Color.parseColor("#12151E")
    var hiColor = Color.parseColor("#FFE600")
    private val penPalette = intArrayOf(
        Color.parseColor("#12151E"),
        Color.parseColor("#D92D20"),
        Color.parseColor("#2563EB"),
        Color.parseColor("#059669")
    )
    private val hiPalette = intArrayOf(
        Color.parseColor("#FFE600"),
        Color.parseColor("#76FF03"),
        Color.parseColor("#FF80AB"),
        Color.parseColor("#22D3EE")
    )

    private val exec = Executors.newSingleThreadExecutor()
    private val cache = LruCache<String, Bitmap>(8)

    private data class ToolBtnRef(val toolId: Int, val container: LinearLayout, val icon: ImageView, val label: TextView)
    private val toolRefs = ArrayList<ToolBtnRef>()

    private val pickImage = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            try {
                val bmp = contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it) }
                if (bmp == null) toast("تعذر قراءة الصورة") else addImage(scaleDown(bmp, 1200))
            } catch (_: Throwable) {
                toast("تعذر قراءة الصورة")
            }
        }
    }

    private val save = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { out ->
        if (out != null) doSave(out)
    }

    private fun scaleDown(b: Bitmap, max: Int): Bitmap {
        val m = maxOf(b.width, b.height)
        if (m <= max) return b
        val s = max.toFloat() / m
        return Bitmap.createScaledBitmap(b, (b.width * s).toInt(), (b.height * s).toInt(), true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        styleSystemBars(R.color.bg_surface, R.color.bg_viewer_desk)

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

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c(R.color.bg_viewer_desk))
        }

        // Studio Top Bar
        val btnUndo = UiKit.iconButton(
            this, R.drawable.ic_undo, 40, 20,
            c(R.color.bg_surface_alt), c(R.color.text_primary),
            contentDesc = "تراجع"
        ) { undo() }

        val btnSave = UiKit.pillButton(
            this, "حفظ", R.drawable.ic_save,
            bgColor = c(R.color.brand_primary),
            textColor = c(R.color.brand_on_primary),
            heightDp = 38, horizPadDp = 14, textSizeSp = 13.5f
        ) { save.launch(baseName(uri) + "_edited.pdf") }

        topBarRefs = UiKit.topBar(
            this,
            titleText = nameOf(uri),
            subtitleText = "وضع التصفح",
            trailing = listOf(btnUndo, btnSave)
        )
        root.addView(topBarRefs.root, LinearLayout.LayoutParams(-1, -2))

        // Main PDF Canvas
        rv = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@EditorActivity)
            setBackgroundColor(c(R.color.bg_viewer_desk))
            clipToPadding = false
            setPadding(0, 0, 0, dp(156))
        }
        rv.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(p: ViewGroup, t: Int): RecyclerView.ViewHolder {
                val f = FrameLayout(this@EditorActivity).apply {
                    setBackgroundColor(Color.WHITE)
                    elevation = dpf(4)
                }
                val iv = ImageView(this@EditorActivity).apply { scaleType = ImageView.ScaleType.FIT_XY }
                f.addView(iv, FrameLayout.LayoutParams(-1, -1))
                f.addView(AnnotView(this@EditorActivity, this@EditorActivity), FrameLayout.LayoutParams(-1, -1))
                return object : RecyclerView.ViewHolder(f) {}
            }

            override fun getItemCount() = src.count

            override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                val f = h.itemView as FrameLayout
                val marginH = dp(12)
                val w = (pageWidth() - marginH * 2).coerceAtLeast(100)
                val s = src.size(pos)
                val lp = RecyclerView.LayoutParams(w, (w.toLong() * s[1] / s[0]).toInt().coerceAtLeast(1)).apply {
                    setMargins(marginH, if (pos == 0) dp(12) else 0, marginH, dp(12))
                }
                f.layoutParams = lp
                val iv = f.getChildAt(0) as ImageView
                val av = f.getChildAt(1) as AnnotView
                av.pageIndex = pos
                av.annots = annots.getOrPut(pos) { PageAnnots() }
                av.invalidate()
                val key = "$pos@$w"
                iv.tag = key
                val cached = cache.get(key)
                if (cached != null) { iv.setImageBitmap(cached); return }
                iv.setImageBitmap(null)
                exec.submit {
                    try {
                        val b = src.render(pos, w)
                        cache.put(key, b)
                        runOnUiThread { if (iv.tag == key) iv.setImageBitmap(b) }
                    } catch (_: Throwable) { }
                }
            }
        }

        val frame = FrameLayout(this)
        frame.addView(zoomHost(rv), FrameLayout.LayoutParams(-1, -1))

        // Floating 2-Tier Studio Dock
        val dockStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(12), 0, dp(12), dp(14))
        }

        // Tier 1: Live Color Swatches + Insert Image/Signature + Zoom Controls
        val subBarScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val subBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = UiKit.roundedBg(this@EditorActivity, c(R.color.bg_surface), 999, 1, c(R.color.border_subtle))
            elevation = dpf(6)
        }

        swatchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        subBar.addView(swatchRow)

        subBar.addView(View(this).apply {
            setBackgroundColor(c(R.color.border_subtle))
        }, LinearLayout.LayoutParams(dp(1), dp(22)).apply { marginStart = dp(8); marginEnd = dp(8) })

        fun quickChip(label: String, iconRes: Int, onClick: () -> Unit): LinearLayout {
            return UiKit.pillButton(
                this, label, iconRes,
                bgColor = c(R.color.bg_surface_alt),
                textColor = c(R.color.text_primary),
                rippleColor = c(R.color.ripple_surface),
                heightDp = 34, horizPadDp = 12, textSizeSp = 12.5f,
                onClick = onClick
            )
        }

        subBar.addView(quickChip("صورة", R.drawable.ic_image) { pickImage.launch(arrayOf("image/*")) },
            LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
        subBar.addView(quickChip("توقيع", R.drawable.ic_signature) { signature() },
            LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
        subBar.addView(
            UiKit.iconButton(this, R.drawable.ic_zoom_out, 34, 17, c(R.color.bg_surface_alt), c(R.color.text_primary), radiusDp = 999, contentDesc = "تصغير") {
                zoom = (zoom - 0.5f).coerceAtLeast(1f); applyZoom(rv)
            },
            LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(4) }
        )
        subBar.addView(
            UiKit.iconButton(this, R.drawable.ic_zoom_in, 34, 17, c(R.color.bg_surface_alt), c(R.color.text_primary), radiusDp = 999, contentDesc = "تكبير") {
                zoom = (zoom + 0.5f).coerceAtMost(3f); applyZoom(rv)
            }
        )

        subBarScroll.addView(subBar)
        dockStack.addView(subBarScroll, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(8) })

        // Tier 2: Main Obsidian Tool Dock
        val mainDockScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val mainDock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = UiKit.roundedBg(this@EditorActivity, c(R.color.dock_bg), 22, 1, c(R.color.dock_border))
            elevation = dpf(10)
        }

        fun addTool(label: String, iconRes: Int, t: Int) {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(7), dp(12), dp(7))
                minimumWidth = dp(56)
                isClickable = true
                isFocusable = true
                setOnClickListener { selectTool(t) }
            }
            val iv = UiKit.iconView(this, iconRes, 20, c(R.color.dock_text_muted))
            val tv = TextView(this).apply {
                text = label
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(c(R.color.dock_text_muted))
                setPadding(0, dp(3), 0, 0)
            }
            box.addView(iv)
            box.addView(tv)
            toolRefs.add(ToolBtnRef(t, box, iv, tv))
            mainDock.addView(box, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(4) })
        }

        addTool("تصفح", R.drawable.ic_scroll, T_SCROLL)
        addTool("قلم", R.drawable.ic_edit, T_PEN)
        addTool("تظليل", R.drawable.ic_highlighter, T_HI)
        addTool("نص", R.drawable.ic_text, T_TEXT)
        addTool("تحريك", R.drawable.ic_move, T_MOVE)
        addTool("ممحاة", R.drawable.ic_eraser, T_ERASE)

        mainDockScroll.addView(mainDock)
        dockStack.addView(mainDockScroll, LinearLayout.LayoutParams(-2, -2))

        frame.addView(dockStack, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        root.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        selectTool(T_SCROLL, silent = true)
    }

    private fun refreshSwatches() {
        swatchRow.removeAllViews()
        val palette = if (tool == T_HI) hiPalette else penPalette
        val activeColor = if (tool == T_HI) hiColor else penColor
        val ringColor = c(R.color.brand_primary)
        val idleBorder = c(R.color.border_strong)

        for (col in palette) {
            val selected = (col == activeColor)
            val holder = FrameLayout(this).apply {
                background = UiKit.circleBg(
                    this@EditorActivity,
                    Color.TRANSPARENT,
                    strokeWidthDp = if (selected) 2 else 0,
                    strokeColor = ringColor
                )
                setPadding(dp(3), dp(3), dp(3), dp(3))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (tool == T_HI) hiColor = col else penColor = col
                    refreshSwatches()
                }
            }
            val dot = View(this).apply {
                background = UiKit.circleBg(this@EditorActivity, col, 1, idleBorder)
            }
            holder.addView(dot, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
            swatchRow.addView(holder, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(4) })
        }
    }

    private fun selectTool(t: Int, silent: Boolean = false) {
        tool = t
        for (ref in toolRefs) {
            val active = (ref.toolId == t)
            ref.container.background = if (active) {
                UiKit.roundedBg(this, c(R.color.dock_item_active), 16)
            } else {
                UiKit.rippleBg(this, Color.TRANSPARENT, c(R.color.ripple_on_dark), 16)
            }
            val tint = if (active) c(R.color.brand_on_primary) else c(R.color.dock_text_muted)
            ref.icon.imageTintList = ColorStateList.valueOf(tint)
            ref.label.setTextColor(tint)
        }
        topBarRefs.subtitleView.text = when (t) {
            T_SCROLL -> "تصفح • مرّر الصفحات بحرية"
            T_PEN -> "قلم • ارسم على الصفحة بإصبعك"
            T_HI -> "تظليل • مرّر على النص لتظليله"
            T_TEXT -> "نص • اضغط على موضع الكتابة"
            T_MOVE -> "تحريك • اسحب أي عنصر لتغيير موضعه"
            else -> "ممحاة • المس أي عنصر لحذفه"
        }
        refreshSwatches()
        if (!silent && t != T_SCROLL) {
            toast(topBarRefs.subtitleView.text.toString())
        }
    }

    private fun currentPage(): Int =
        (rv.layoutManager as LinearLayoutManager).findFirstVisibleItemPosition().coerceAtLeast(0)

    private fun undo() {
        val lm = rv.layoutManager as LinearLayoutManager
        for (i in lm.findLastVisibleItemPosition() downTo lm.findFirstVisibleItemPosition()) {
            val a = annots[i]
            if (a != null && a.items.isNotEmpty()) {
                a.items.removeAt(a.items.size - 1)
                rv.adapter?.notifyItemChanged(i)
                return
            }
        }
        toast("لا يوجد شيء للتراجع عنه في الصفحة الظاهرة")
    }

    fun askText(v: AnnotView, nx: Float, ny: Float) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val et = UiKit.styledInput(this, "اكتب النص الذي تريد إضافته...", minLinesCount = 2)
        box.addView(et, LinearLayout.LayoutParams(-1, -2))

        val sizes = listOf("صغير" to 0.025f, "متوسط" to 0.04f, "كبير" to 0.06f)
        var selectedIdx = 1
        val segRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, 0)
        }
        val chips = ArrayList<TextView>()
        fun updateChips() {
            chips.forEachIndexed { idx, tv ->
                val active = (idx == selectedIdx)
                tv.background = UiKit.roundedBg(
                    this,
                    if (active) c(R.color.brand_primary) else c(R.color.bg_surface_alt),
                    12
                )
                tv.setTextColor(if (active) c(R.color.brand_on_primary) else c(R.color.text_primary))
            }
        }
        sizes.forEachIndexed { idx, pair ->
            val tv = TextView(this).apply {
                text = pair.first
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(10), dp(12), dp(10))
                setOnClickListener { selectedIdx = idx; updateChips() }
            }
            chips.add(tv)
            segRow.addView(tv, LinearLayout.LayoutParams(0, -2, 1f).apply {
                if (idx < sizes.size - 1) marginEnd = dp(8)
            })
        }
        updateChips()
        box.addView(segRow)

        UiKit.showStyledDialog(
            this,
            title = "إضافة نص",
            subtitle = "سيُضاف النص بلون القلم المحدد حالياً",
            body = box,
            positiveText = "إضافة",
            onPositive = { dlg ->
                val t = et.text.toString()
                if (t.isNotBlank()) {
                    v.annots?.items?.add(TextItem(t, nx, ny, penColor, sizes[selectedIdx].second))
                    v.invalidate()
                    dlg.dismiss()
                } else {
                    toast("اكتب نصًا أولًا")
                }
            }
        )
    }

    private fun addImage(b: Bitmap) {
        val p = currentPage()
        annots.getOrPut(p) { PageAnnots() }.items.add(ImgItem(b, 0.25f, 0.25f, 0.4f))
        rv.adapter?.notifyItemChanged(p)
        selectTool(T_MOVE)
    }

    private fun sigFile() = java.io.File(filesDir, "saved_signature.png")

    private fun signature() {
        val f = sigFile()
        if (f.exists()) {
            val bmp = BitmapFactory.decodeFile(f.absolutePath)
            if (bmp != null) {
                val iv = ImageView(this).apply {
                    setImageBitmap(bmp)
                    adjustViewBounds = true
                    setBackgroundColor(Color.WHITE)
                    setPadding(dp(12), dp(12), dp(12), dp(12))
                }
                UiKit.showStyledDialog(
                    this,
                    title = "التوقيع المحفوظ",
                    subtitle = "استخدم توقيعك المحفوظ أو ارسم توقيعًا جديدًا",
                    body = iv,
                    positiveText = "استخدام المحفوظ",
                    onPositive = { dlg -> dlg.dismiss(); addImage(bmp) },
                    neutralText = "توقيع جديد",
                    onNeutral = { dlg -> dlg.dismiss(); drawSignature() }
                )
                return
            }
        }
        drawSignature()
    }

    private fun drawSignature() {
        val sv = SigView(this)
        val frame = FrameLayout(this).apply {
            background = UiKit.roundedBg(this@EditorActivity, Color.WHITE, 16, 2, c(R.color.border_strong))
            setPadding(dp(3), dp(3), dp(3), dp(3))
            addView(sv, FrameLayout.LayoutParams(-1, dp(220)))
        }
        UiKit.showStyledDialog(
            this,
            title = "رسم التوقيع",
            subtitle = "وقّع بإصبعك داخل المساحة البيضاء ثم اضغط إضافة",
            body = frame,
            positiveText = "إضافة التوقيع",
            onPositive = { dlg ->
                val b = sv.toBitmap()
                if (b == null) {
                    toast("لم ترسم توقيعًا بعد")
                } else {
                    dlg.dismiss()
                    try { sigFile().outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } catch (_: Throwable) { }
                    addImage(b)
                }
            },
            neutralText = "مسح",
            onNeutral = { sv.clear() }
        )
    }

    private fun isLatinText(t: String): Boolean = t.all { it == '\n' || (it.code in 32..126) }

    private fun doSave(out: Uri) {
        val snapshot = HashMap<Int, List<Any>>()
        for ((k, v) in annots) if (v.items.isNotEmpty()) snapshot[k] = ArrayList(v.items)
        if (snapshot.isEmpty()) {
            toast("لا توجد تعديلات لحفظها")
            return
        }
        bg({
            contentResolver.openInputStream(uri)!!.use { ins ->
                val doc = PDDocument.load(ins)
                try {
                    for ((idx, items) in snapshot) {
                        val page = doc.getPage(idx)
                        val box = page.cropBox
                        val rot = ((page.rotation % 360) + 360) % 360
                        // vector path only for unrotated pages; others fall back to an image overlay
                        val vec = ArrayList<Any>()
                        val rest = ArrayList<Any>()
                        for (it in items) {
                            val ok = rot == 0 && (it is Stroke || it is ImgItem || (it is TextItem && isLatinText(it.text)))
                            if (ok) vec.add(it) else rest.add(it)
                        }
                        if (vec.isNotEmpty()) writeVector(doc, page, box, vec)
                        if (rest.isNotEmpty()) writeRaster(doc, page, box, rot, rest)
                    }
                    contentResolver.openOutputStream(out, "wt")!!.use { doc.save(it) }
                } finally { doc.close() }
            }
        }, { toast("تم الحفظ. التعليقات صارت محتوى PDF حقيقي والنص الأصلي بقي قابلًا للتحديد والبحث.") })
    }

    private fun writeRaster(doc: PDDocument, page: com.tom_roush.pdfbox.pdmodel.PDPage, box: com.tom_roush.pdfbox.pdmodel.common.PDRectangle, rot: Int, items: List<Any>) {
        val visW = if (rot == 90 || rot == 270) box.height else box.width
        val visH = if (rot == 90 || rot == 270) box.width else box.height
        val W = 1500f
        val H = W * visH / visW
        var bmp = Bitmap.createBitmap(W.toInt(), H.toInt(), Bitmap.Config.ARGB_8888)
        drawAnnots(Canvas(bmp), items, W, H)
        if (rot != 0) {
            val m = Matrix()
            m.postRotate(((360 - rot) % 360).toFloat())
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        val img = LosslessFactory.createFromImage(doc, bmp)
        val cs = PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)
        cs.drawImage(img, box.lowerLeftX, box.lowerLeftY, box.width, box.height)
        cs.close()
    }

    private fun writeVector(doc: PDDocument, page: com.tom_roush.pdfbox.pdmodel.PDPage, box: com.tom_roush.pdfbox.pdmodel.common.PDRectangle, items: List<Any>) {
        val bw = box.width
        val bh = box.height
        val ox = box.lowerLeftX
        val oy = box.lowerLeftY
        val cs = PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)
        try {
            for (it in items) {
                when (it) {
                    is Stroke -> {
                        if (it.pts.size < 2) continue
                        val gs = com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState()
                        gs.strokingAlphaConstant = it.alpha / 255f
                        cs.saveGraphicsState()
                        cs.setGraphicsStateParameters(gs)
                        cs.setStrokingColor(Color.red(it.color), Color.green(it.color), Color.blue(it.color))
                        cs.setLineWidth(it.width * bw)
                        cs.setLineCapStyle(1)
                        cs.setLineJoinStyle(1)
                        val x0 = ox + it.pts[0] * bw
                        val y0 = oy + (1f - it.pts[1]) * bh
                        cs.moveTo(x0, y0)
                        if (it.pts.size == 2) cs.lineTo(x0 + 0.1f, y0)
                        var i = 2
                        while (i + 1 < it.pts.size) {
                            cs.lineTo(ox + it.pts[i] * bw, oy + (1f - it.pts[i + 1]) * bh)
                            i += 2
                        }
                        cs.stroke()
                        cs.restoreGraphicsState()
                    }
                    is ImgItem -> {
                        val w = it.w * bw
                        val h = w * it.bmp.height / it.bmp.width
                        val img = LosslessFactory.createFromImage(doc, it.bmp)
                        cs.drawImage(img, ox + it.x * bw, oy + (1f - it.y) * bh - h, w, h)
                    }
                    is TextItem -> {
                        val fs = it.size * bw
                        cs.setNonStrokingColor(Color.red(it.color), Color.green(it.color), Color.blue(it.color))
                        it.text.split("\n").forEachIndexed { i, line ->
                            if (line.isEmpty()) return@forEachIndexed
                            cs.beginText()
                            cs.setFont(com.tom_roush.pdfbox.pdmodel.font.PDType1Font.HELVETICA, fs)
                            val baseline = it.y * bh + (i + 1) * 1.17f * fs - 0.21f * fs
                            cs.newLineAtOffset(ox + it.x * bw, oy + bh - baseline)
                            cs.showText(line)
                            cs.endText()
                        }
                    }
                }
            }
        } finally { cs.close() }
    }

    override fun onDestroy() {
        super.onDestroy()
        exec.shutdownNow()
        if (::src.isInitialized) src.close()
    }
}
