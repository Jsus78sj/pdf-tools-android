package com.abood.pdftools

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult

class ScanActivity : BaseActivity() {
    private var scanned: Uri? = null
    private lateinit var status: TextView
    private lateinit var saveBtn: View

    private val scanLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode == RESULT_OK) {
            val res = GmsDocumentScanningResult.fromActivityResultIntent(r.data)
            val pdf = res?.pdf
            if (pdf != null) {
                scanned = pdf.uri
                status.text = "تم المسح: ${pdf.pageCount} صفحة. احفظ الملف."
                saveBtn.visibility = View.VISIBLE
                saveLauncher.launch("scan_${System.currentTimeMillis() / 1000}.pdf")
            }
        }
    }

    private val saveLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { out ->
        val s = scanned
        if (out != null && s != null) {
            bg({
                contentResolver.openInputStream(s)!!.use { i -> contentResolver.openOutputStream(out, "wt")!!.use { o -> i.copyTo(o) } }
            }, {
                toast("تم حفظ الملف الممسوح")
                val v = Intent(this, ViewerActivity::class.java)
                v.data = out
                v.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(v)
            })
        }
    }

    private fun startScan() {
        val opts = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(30)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(opts).getStartScanIntent(this)
            .addOnSuccessListener { sender -> scanLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
            .addOnFailureListener { e ->
                status.text = "الماسح يحتاج خدمات Google Play على الجهاز وتحديثها. (${e.message ?: "غير متاح"})"
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        styleSystemBars(R.color.bg_surface, R.color.bg_canvas)
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c(R.color.bg_canvas))
        }
        outer.addView(UiKit.topBar(this, "ماسح المستندات", "تصوير بالكاميرا مع قص تلقائي وتحسين").root, LinearLayout.LayoutParams(-1, -2))
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(40), dp(24), dp(24))
        }
        box.addView(UiKit.iconBadge(this, R.drawable.ic_image, 72, 36, c(R.color.accent_blue_soft), c(R.color.accent_blue), 22),
            LinearLayout.LayoutParams(dp(72), dp(72)))
        box.addView(TextView(this).apply {
            text = "صوّر أوراقك وحوّلها إلى PDF"
            textSize = 18f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(c(R.color.text_primary))
            setPadding(0, dp(18), 0, dp(6))
        })
        status = TextView(this).apply {
            text = "يكتشف حواف الورقة ويقصها تلقائيًا، ويسمح بتصوير عدة صفحات أو استيرادها من المعرض."
            textSize = 13.5f
            gravity = Gravity.CENTER
            setTextColor(c(R.color.text_secondary))
            setLineSpacing(dpf(3), 1f)
        }
        box.addView(status)
        saveBtn = UiKit.pillButton(this, "بدء المسح", R.drawable.ic_image, heightDp = 50, horizPadDp = 28) { startScan() }
        box.addView(saveBtn, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(24) })
        outer.addView(box, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(outer)
    }
}
