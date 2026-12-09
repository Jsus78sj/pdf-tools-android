package com.abood.pdftools

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : BaseActivity() {
    private var recentHost: LinearLayout? = null

    override fun onResume() {
        super.onResume()
        renderRecent()
    }

    private fun renderRecent() {
        val host = recentHost ?: return
        host.removeAllViews()
        val items = RecentStore.list(this).sortedWith(compareByDescending<RecentItem> { it.fav }.thenByDescending { it.time }).take(6)
        if (items.isEmpty()) { host.visibility = View.GONE; return }
        host.visibility = View.VISIBLE
        host.addView(UiKit.sectionHeader(this, "الملفات الأخيرة والمفضلة"))
        for (rec in items) {
            val it = rec
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(10), dp(8), dp(10))
                background = UiKit.rippleBg(this@MainActivity, c(R.color.bg_surface), c(R.color.ripple_surface), 16, 1, c(R.color.border_subtle))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    val i = Intent(this@MainActivity, ViewerActivity::class.java)
                    i.data = android.net.Uri.parse(rec.uri)
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    startActivity(i)
                }
            }
            row.addView(UiKit.iconBadge(this, R.drawable.ic_pdf_doc, 38, 19, c(R.color.brand_primary_soft), c(R.color.brand_primary), 12), LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(12) })
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(this).apply { text = it.name; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(c(R.color.text_primary)); maxLines = 1; ellipsize = TextUtils.TruncateAt.END; textAlignment = View.TEXT_ALIGNMENT_VIEW_START })
            col.addView(TextView(this).apply { text = if (it.lastPage > 0) "آخر صفحة: ${it.lastPage + 1}" else "لم تُقرأ بعد"; textSize = 11.5f; setTextColor(c(R.color.text_secondary)); textAlignment = View.TEXT_ALIGNMENT_VIEW_START })
            row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
            val star = TextView(this).apply {
                text = if (it.fav) "★" else "☆"
                textSize = 22f
                setTextColor(if (it.fav) c(R.color.accent_amber) else c(R.color.text_tertiary))
                setPadding(dp(12), dp(4), dp(12), dp(4))
                setOnClickListener { _ ->
                    RecentStore.toggleFav(this@MainActivity, android.net.Uri.parse(rec.uri))
                    renderRecent()
                }
            }
            row.addView(star)
            host.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }
    }
    private fun it0(r: RecentItem) = r.uri

    private var pendingTarget: Class<*>? = null

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) { }
            val target = pendingTarget ?: ViewerActivity::class.java
            val i = Intent(this, target)
            i.data = uri
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(i)
        }
    }

    private fun pick(target: Class<*>) {
        pendingTarget = target
        picker.launch(arrayOf("application/pdf"))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        styleSystemBars(R.color.bg_canvas, R.color.bg_canvas)

        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            val i = Intent(this, ViewerActivity::class.java)
            i.data = intent.data
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(i)
        }

        if (intent?.action == Intent.ACTION_SEND) {
            @Suppress("DEPRECATION")
            val st = intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)
            if (st != null) {
                val i = Intent(this, ViewerActivity::class.java)
                i.data = st
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(i)
            }
        }

        val sv = ScrollView(this).apply {
            setBackgroundColor(c(R.color.bg_canvas))
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(28))
        }

        // Top Brand Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(6), dp(2), dp(18))
        }
        val brandBadge = UiKit.iconBadge(
            this, R.drawable.ic_pdf_doc,
            boxSizeDp = 46, iconSizeDp = 24,
            bgColor = c(R.color.brand_primary),
            iconTint = c(R.color.brand_on_primary),
            radiusDp = 15
        )
        val bblp = LinearLayout.LayoutParams(dp(46), dp(46))
        bblp.marginEnd = dp(12)
        header.addView(brandBadge, bblp)

        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(TextView(this).apply {
            text = "أدوات PDF"
            textSize = 23f
            setTypeface(null, Typeface.BOLD)
            setTextColor(c(R.color.text_primary))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        titleCol.addView(TextView(this).apply {
            text = "مساحة عمل عصرية لتحرير وإدارة المستندات"
            textSize = 12.5f
            setTextColor(c(R.color.text_secondary))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        header.addView(titleCol, LinearLayout.LayoutParams(0, -2, 1f))

        val themeBtn = UiKit.iconButton(
            this, R.drawable.ic_theme,
            sizeDp = 44, iconSizeDp = 21,
            bgColor = c(R.color.bg_surface),
            iconTint = c(R.color.text_primary),
            radiusDp = 14,
            strokeWidthDp = 1,
            strokeColor = c(R.color.border_subtle),
            contentDesc = "تبديل المظهر الفاتح والداكن"
        ) { toggleNightMode() }
        header.addView(themeBtn)
        root.addView(header)

        // Bold Hero Card — Primary Action: Open & Read
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(22))
            background = UiKit.rippleBg(
                this@MainActivity,
                fillColor = c(R.color.bg_hero),
                rippleColor = c(R.color.ripple_on_dark),
                radiusDp = 24
            )
            elevation = dpf(6)
            isClickable = true
            isFocusable = true
            setOnClickListener { pick(ViewerActivity::class.java) }
        }
        val heroTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        heroTop.addView(
            UiKit.badgePill(
                this,
                "قراءة سريعة • بحث وتكبير",
                c(R.color.bg_hero_accent),
                c(R.color.text_on_hero),
                11.5f
            )
        )
        heroTop.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        heroTop.addView(
            UiKit.iconBadge(
                this, R.drawable.ic_viewer,
                boxSizeDp = 42, iconSizeDp = 22,
                bgColor = c(R.color.bg_hero_accent),
                iconTint = c(R.color.text_on_hero),
                radiusDp = 14
            )
        )
        hero.addView(heroTop, LinearLayout.LayoutParams(-1, -2))

        hero.addView(TextView(this).apply {
            text = "فتح وعرض مستند PDF"
            textSize = 21f
            setTypeface(null, Typeface.BOLD)
            setTextColor(c(R.color.text_on_hero))
            setPadding(0, dp(16), 0, dp(6))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        hero.addView(TextView(this).apply {
            text = "تصفح سلس بوضوح عالٍ مع البحث داخل النصوص، التكبير، والانتقال الفوري للتحرير وتنظيم الصفحات."
            textSize = 13.5f
            setTextColor(c(R.color.text_on_hero_muted))
            setLineSpacing(dpf(3), 1f)
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })

        val heroCtaRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(18), 0, 0)
        }
        val openPillBg = if (isNightMode()) c(R.color.text_on_hero) else c(R.color.brand_primary)
        val openPillText = if (isNightMode()) c(R.color.brand_primary_dark) else c(R.color.brand_on_primary)
        val ctaPill = UiKit.pillButton(
            this, "اختر ملف PDF", R.drawable.ic_pdf_doc,
            bgColor = openPillBg,
            textColor = openPillText,
            heightDp = 44, horizPadDp = 18, textSizeSp = 14f
        ) { pick(ViewerActivity::class.java) }
        heroCtaRow.addView(ctaPill)
        hero.addView(heroCtaRow)
        root.addView(hero, LinearLayout.LayoutParams(-1, -2))

        recentHost = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        root.addView(recentHost, LinearLayout.LayoutParams(-1, -2))

        // Section Label
        root.addView(UiKit.sectionHeader(this, "أدوات الاستوديو"))

        // 2x2 Bento Grid
        fun bentoCard(
            title: String,
            desc: String,
            iconRes: Int,
            accentColor: Int,
            accentSoft: Int,
            onClick: () -> Unit
        ): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(16))
                background = UiKit.rippleBg(
                    this@MainActivity,
                    fillColor = c(R.color.bg_surface),
                    rippleColor = c(R.color.ripple_surface),
                    radiusDp = 20,
                    strokeWidthDp = 1,
                    strokeColor = c(R.color.border_subtle)
                )
                elevation = dpf(2)
                isClickable = true
                isFocusable = true
                minimumHeight = dp(156)
                setOnClickListener { onClick() }

                val topRow = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                topRow.addView(UiKit.iconBadge(this@MainActivity, iconRes, 44, 22, accentSoft, accentColor, 14))
                topRow.addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 1, 1f))
                topRow.addView(UiKit.iconView(this@MainActivity, R.drawable.ic_chevron_end, 18, c(R.color.text_tertiary)))
                addView(topRow, LinearLayout.LayoutParams(-1, -2))

                addView(View(this@MainActivity), LinearLayout.LayoutParams(1, 0, 1f))

                addView(TextView(this@MainActivity).apply {
                    text = title
                    textSize = 15.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(c(R.color.text_primary))
                    setPadding(0, dp(14), 0, dp(4))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                })
                addView(TextView(this@MainActivity).apply {
                    text = desc
                    textSize = 12.5f
                    setTextColor(c(R.color.text_secondary))
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    setLineSpacing(dpf(2), 1f)
                    textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                })
            }
        }

        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val cardEdit = bentoCard(
            "تعليقات وتحرير",
            "قلم، تظليل، نصوص، توقيع وإدراج صور",
            R.drawable.ic_edit,
            c(R.color.accent_red), c(R.color.accent_red_soft)
        ) { pick(EditorActivity::class.java) }
        val cardMerge = bentoCard(
            "دمج ملفات",
            "تجميع عدة ملفات PDF في مستند واحد",
            R.drawable.ic_merge,
            c(R.color.accent_blue), c(R.color.accent_blue_soft)
        ) { startActivity(Intent(this, MergeActivity::class.java)) }

        row1.addView(cardEdit, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
        row1.addView(cardMerge, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) })
        root.addView(row1, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })

        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val cardSplit = bentoCard(
            "قص وتقسيم",
            "استخراج صفحات محددة أو تقسيم تلقائي",
            R.drawable.ic_split,
            c(R.color.accent_amber), c(R.color.accent_amber_soft)
        ) { startActivity(Intent(this, SplitActivity::class.java)) }
        val cardPages = bentoCard(
            "تنظيم الصفحات",
            "تدوير، حذف وإعادة ترتيب الصفحات",
            R.drawable.ic_pages,
            c(R.color.accent_teal), c(R.color.accent_teal_soft)
        ) { pick(PagesActivity::class.java) }

        row2.addView(cardSplit, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
        row2.addView(cardPages, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) })
        root.addView(row2, LinearLayout.LayoutParams(-1, -2))

        // Extra tools list
        root.addView(UiKit.sectionHeader(this, "أدوات إضافية"))
        data class Extra(val title: String, val desc: String, val icon: Int, val fg: Int, val bgc: Int, val cls: Class<*>)
        val extras = listOf(
            Extra("تحويل الملفات", "PDF إلى Word وExcel وPowerPoint ونص، والعكس", R.drawable.ic_merge, c(R.color.accent_blue), c(R.color.accent_blue_soft), ConvertActivity::class.java),
            Extra("ضغط PDF", "تصغير حجم الملف مع عرض الحجم قبل وبعد", R.drawable.ic_pdf_doc, c(R.color.accent_emerald), c(R.color.accent_emerald_soft), CompressActivity::class.java),
            Extra("ماسح المستندات", "تصوير بالكاميرا مع قص تلقائي إلى PDF", R.drawable.ic_image, c(R.color.accent_blue), c(R.color.accent_blue_soft), ScanActivity::class.java),
            Extra("صور إلى PDF", "دمج صورة أو أكثر في ملف PDF", R.drawable.ic_image, c(R.color.accent_amber), c(R.color.accent_amber_soft), ImagesToPdfActivity::class.java),
            Extra("PDF إلى صور", "تحويل الصفحات إلى PNG أو JPG", R.drawable.ic_pages, c(R.color.accent_teal), c(R.color.accent_teal_soft), PdfToImagesActivity::class.java),
            Extra("كلمة سر PDF", "حماية الملف بكلمة سر أو فك الحماية", R.drawable.ic_shield, c(R.color.accent_red), c(R.color.accent_red_soft), PasswordActivity::class.java),
            Extra("OCR عربي", "تحويل الممسوح إلى PDF قابل للبحث والنسخ", R.drawable.ic_search, c(R.color.accent_blue), c(R.color.accent_blue_soft), OcrActivity::class.java),
            Extra("تعبئة النماذج", "تعبئة حقول PDF التفاعلية وحفظها", R.drawable.ic_edit, c(R.color.accent_amber), c(R.color.accent_amber_soft), FormActivity::class.java),
            Extra("علامة مائية وترقيم وقص", "علامة مائية، أرقام صفحات، قص الهوامش", R.drawable.ic_pages, c(R.color.accent_teal), c(R.color.accent_teal_soft), StampActivity::class.java),
            Extra("استخراج الصور", "حفظ الصور داخل PDF كملفات PNG", R.drawable.ic_image, c(R.color.accent_emerald), c(R.color.accent_emerald_soft), ExtractImagesActivity::class.java)
        )
        for (e in extras) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = UiKit.rippleBg(this@MainActivity, c(R.color.bg_surface), c(R.color.ripple_surface), 16, 1, c(R.color.border_subtle))
                isClickable = true
                isFocusable = true
                setOnClickListener { startActivity(Intent(this@MainActivity, e.cls)) }
            }
            row.addView(UiKit.iconBadge(this, e.icon, 40, 20, e.bgc, e.fg, 12), LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(12) })
            val rc = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            rc.addView(TextView(this).apply { text = e.title; textSize = 14.5f; setTypeface(null, Typeface.BOLD); setTextColor(c(R.color.text_primary)); textAlignment = View.TEXT_ALIGNMENT_VIEW_START })
            rc.addView(TextView(this).apply { text = e.desc; textSize = 12f; setTextColor(c(R.color.text_secondary)); textAlignment = View.TEXT_ALIGNMENT_VIEW_START })
            row.addView(rc, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(UiKit.iconView(this, R.drawable.ic_chevron_end, 16, c(R.color.text_tertiary)))
            root.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }

        // Offline Privacy Reassurance Strip
        val privacy = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = UiKit.roundedBg(
                this@MainActivity,
                c(R.color.bg_surface),
                16, 1, c(R.color.border_subtle)
            )
        }
        val shield = UiKit.iconBadge(
            this, R.drawable.ic_shield, 36, 18,
            c(R.color.accent_emerald_soft), c(R.color.accent_emerald), 11
        )
        privacy.addView(shield, LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(12) })
        val pCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pCol.addView(TextView(this).apply {
            text = "معالجة محلية وآمنة"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(c(R.color.text_primary))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        pCol.addView(TextView(this).apply {
            text = "كل الأدوات تعمل على جهازك دون اتصال. الاستثناء الوحيد: التحويل الأونلاين الاختياري، ويظهر لك تنبيه قبل رفع أي ملف."
            textSize = 12f
            setTextColor(c(R.color.text_secondary))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        privacy.addView(pCol, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(privacy, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })

        sv.addView(root)
        setContentView(sv)
    }
}
