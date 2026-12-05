package com.abood.pdftools

import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.ColorRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.recyclerview.widget.RecyclerView
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

open class BaseActivity : AppCompatActivity() {
    var zoom = 1f
    var zoomChild: FrameLayout? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        applySavedNightMode()
        super.onCreate(savedInstanceState)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        styleSystemBars()
        PDFBoxResourceLoader.init(applicationContext)
    }

    private fun applySavedNightMode() {
        val prefs = getSharedPreferences("pdf_tools_prefs", Context.MODE_PRIVATE)
        val saved = prefs.getInt("night_mode", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        if (AppCompatDelegate.getDefaultNightMode() != saved) {
            AppCompatDelegate.setDefaultNightMode(saved)
        }
    }

    fun isNightMode(): Boolean {
        val uiMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return uiMode == Configuration.UI_MODE_NIGHT_YES
    }

    fun toggleNightMode() {
        val next = if (isNightMode()) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES
        getSharedPreferences("pdf_tools_prefs", Context.MODE_PRIVATE)
            .edit().putInt("night_mode", next).apply()
        AppCompatDelegate.setDefaultNightMode(next)
    }

    fun styleSystemBars(statusBarColorRes: Int = R.color.bg_surface, navBarColorRes: Int = R.color.bg_canvas) {
        val night = isNightMode()
        window.statusBarColor = c(statusBarColorRes)
        window.navigationBarColor = c(navBarColorRes)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !night
        controller.isAppearanceLightNavigationBars = !night
    }

    fun c(@ColorRes id: Int): Int = ContextCompat.getColor(this, id)
    fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    fun dpf(v: Int): Float = v * resources.displayMetrics.density
    fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    fun screenW(): Int = resources.displayMetrics.widthPixels

    fun nameOf(uri: Uri): String {
        try {
            contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && c.moveToFirst()) return c.getString(i)
            }
        } catch (_: Exception) { }
        return uri.lastPathSegment ?: "file.pdf"
    }

    fun baseName(uri: Uri): String = nameOf(uri).removeSuffix(".pdf").removeSuffix(".PDF")

    fun progress(msg: String = "جارٍ التنفيذ..."): Dialog {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(24), dp(22), dp(24), dp(22))
            background = UiKit.roundedBg(this@BaseActivity, c(R.color.bg_surface), 22, 1, c(R.color.border_subtle))
        }
        val pb = ProgressBar(this).apply {
            indeterminateTintList = android.content.res.ColorStateList.valueOf(c(R.color.brand_primary))
        }
        card.addView(pb, LinearLayout.LayoutParams(dp(34), dp(34)))
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
        }
        col.addView(TextView(this).apply {
            text = msg
            textSize = 15.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(c(R.color.text_primary))
        })
        col.addView(TextView(this).apply {
            text = "يرجى الانتظار لحظات..."
            textSize = 12.5f
            setTextColor(c(R.color.text_secondary))
        })
        card.addView(col, LinearLayout.LayoutParams(0, -2, 1f))

        val wrap = FrameLayout(this).apply {
            setPadding(dp(20), dp(12), dp(20), dp(12))
            addView(card, FrameLayout.LayoutParams(-1, -2))
        }
        val d = AlertDialog.Builder(this).setView(wrap).setCancelable(false).create()
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.show()
        return d
    }

    fun <T> bg(work: () -> T, ok: (T) -> Unit) {
        val d = progress()
        Thread(null, {
            try {
                val r = work()
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        d.dismiss()
                        ok(r)
                    }
                }
            } catch (e: Throwable) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        d.dismiss()
                        toast("حدث خطأ: " + (e.message ?: e.javaClass.simpleName))
                    }
                }
            }
        }, "worker", 32L * 1024 * 1024).start()
    }

    fun zoomHost(rv: RecyclerView): HorizontalScrollView {
        val h = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
        }
        val f = FrameLayout(this)
        f.addView(rv, FrameLayout.LayoutParams(-1, -1))
        h.addView(f, ViewGroup.LayoutParams(screenW(), -1))
        zoomChild = f
        return h
    }

    fun applyZoom(rv: RecyclerView) {
        val zc = zoomChild ?: return
        val lp = zc.layoutParams
        lp.width = (screenW() * zoom).toInt()
        zc.layoutParams = lp
        rv.adapter?.notifyDataSetChanged()
    }

    fun pageWidth(): Int = (screenW() * zoom).toInt()
}

class PdfSource(ctx: Context, val uri: Uri) {
    private val pfd: ParcelFileDescriptor = ctx.contentResolver.openFileDescriptor(uri, "r")!!
    private val renderer = PdfRenderer(pfd)
    val count: Int get() = renderer.pageCount
    private val sizes = HashMap<Int, IntArray>()

    @Synchronized
    fun size(i: Int): IntArray {
        return sizes.getOrPut(i) {
            val p = renderer.openPage(i)
            val r = intArrayOf(p.width, p.height)
            p.close()
            r
        }
    }

    @Synchronized
    fun render(i: Int, widthPx: Int): Bitmap {
        val s = size(i)
        val h = (widthPx.toLong() * s[1] / s[0]).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        val p = renderer.openPage(i)
        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        p.close()
        return bmp
    }

    fun close() {
        try {
            renderer.close()
            pfd.close()
        } catch (_: Exception) { }
    }
}

fun parseRanges(text: String, max: Int): List<Int> {
    val out = ArrayList<Int>()
    val clean = text.replace('،', ',').replace(" ", "")
    val sb = StringBuilder()
    for (c in clean) sb.append(if (c in '٠'..'٩') ('0' + (c - '٠')) else c)
    for (part in sb.toString().split(',')) {
        if (part.isEmpty()) continue
        if (part.contains('-')) {
            val ab = part.split('-')
            if (ab.size != 2) throw IllegalArgumentException("نطاق غير صحيح: $part")
            val a = ab[0].toInt()
            val b = ab[1].toInt()
            if (a < 1 || b > max || a > b) throw IllegalArgumentException("نطاق غير صحيح: $part")
            for (i in a..b) out.add(i - 1)
        } else {
            val a = part.toInt()
            if (a < 1 || a > max) throw IllegalArgumentException("رقم صفحة غير صحيح: $part")
            out.add(a - 1)
        }
    }
    if (out.isEmpty()) throw IllegalArgumentException("لم تحدد أي صفحة")
    return out
}
