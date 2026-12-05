package com.abood.pdftools

import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat

object UiKit {

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()
    fun dpf(ctx: Context, v: Int): Float = v * ctx.resources.displayMetrics.density
    fun c(ctx: Context, id: Int): Int = ContextCompat.getColor(ctx, id)

    fun roundedBg(
        ctx: Context,
        fillColor: Int,
        radiusDp: Int,
        strokeWidthDp: Int = 0,
        strokeColor: Int = 0,
        dashWidthDp: Int = 0,
        dashGapDp: Int = 0
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            cornerRadius = dpf(ctx, radiusDp)
            if (strokeWidthDp > 0) {
                if (dashWidthDp > 0) {
                    setStroke(dp(ctx, strokeWidthDp), strokeColor, dpf(ctx, dashWidthDp), dpf(ctx, dashGapDp))
                } else {
                    setStroke(dp(ctx, strokeWidthDp), strokeColor)
                }
            }
        }
    }

    fun circleBg(
        ctx: Context,
        fillColor: Int,
        strokeWidthDp: Int = 0,
        strokeColor: Int = 0
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fillColor)
            if (strokeWidthDp > 0) setStroke(dp(ctx, strokeWidthDp), strokeColor)
        }
    }

    fun rippleBg(
        ctx: Context,
        fillColor: Int,
        rippleColor: Int,
        radiusDp: Int,
        strokeWidthDp: Int = 0,
        strokeColor: Int = 0
    ): Drawable {
        val content = roundedBg(ctx, fillColor, radiusDp, strokeWidthDp, strokeColor)
        val mask = roundedBg(ctx, Color.WHITE, radiusDp)
        return RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask)
    }

    fun iconView(ctx: Context, @DrawableRes resId: Int, sizeDp: Int, tintColor: Int): ImageView {
        return ImageView(ctx).apply {
            setImageResource(resId)
            imageTintList = ColorStateList.valueOf(tintColor)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(ctx, sizeDp), dp(ctx, sizeDp))
        }
    }

    fun iconBadge(
        ctx: Context,
        @DrawableRes resId: Int,
        boxSizeDp: Int,
        iconSizeDp: Int,
        bgColor: Int,
        iconTint: Int,
        radiusDp: Int = 14
    ): FrameLayout {
        return FrameLayout(ctx).apply {
            background = roundedBg(ctx, bgColor, radiusDp)
            val iv = iconView(ctx, resId, iconSizeDp, iconTint)
            addView(iv, FrameLayout.LayoutParams(dp(ctx, iconSizeDp), dp(ctx, iconSizeDp), Gravity.CENTER))
            layoutParams = LinearLayout.LayoutParams(dp(ctx, boxSizeDp), dp(ctx, boxSizeDp))
        }
    }

    fun iconButton(
        ctx: Context,
        @DrawableRes resId: Int,
        sizeDp: Int = 42,
        iconSizeDp: Int = 20,
        bgColor: Int = c(ctx, R.color.bg_surface_alt),
        iconTint: Int = c(ctx, R.color.text_primary),
        rippleColor: Int = c(ctx, R.color.ripple_surface),
        radiusDp: Int = 13,
        strokeWidthDp: Int = 0,
        strokeColor: Int = 0,
        contentDesc: String = "",
        onClick: () -> Unit
    ): FrameLayout {
        return FrameLayout(ctx).apply {
            background = rippleBg(ctx, bgColor, rippleColor, radiusDp, strokeWidthDp, strokeColor)
            isClickable = true
            isFocusable = true
            contentDescription = contentDesc
            val iv = iconView(ctx, resId, iconSizeDp, iconTint)
            addView(iv, FrameLayout.LayoutParams(dp(ctx, iconSizeDp), dp(ctx, iconSizeDp), Gravity.CENTER))
            layoutParams = LinearLayout.LayoutParams(dp(ctx, sizeDp), dp(ctx, sizeDp))
            setOnClickListener { onClick() }
        }
    }

    fun pillButton(
        ctx: Context,
        label: String,
        @DrawableRes iconRes: Int = 0,
        bgColor: Int = c(ctx, R.color.brand_primary),
        textColor: Int = c(ctx, R.color.brand_on_primary),
        rippleColor: Int = c(ctx, R.color.ripple_on_dark),
        strokeWidthDp: Int = 0,
        strokeColor: Int = 0,
        heightDp: Int = 48,
        horizPadDp: Int = 18,
        textSizeSp: Float = 14.5f,
        onClick: () -> Unit
    ): LinearLayout {
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = rippleBg(ctx, bgColor, rippleColor, 999, strokeWidthDp, strokeColor)
            setPadding(dp(ctx, horizPadDp), 0, dp(ctx, horizPadDp), 0)
            minimumHeight = dp(ctx, heightDp)
            isClickable = true
            isFocusable = true
            if (iconRes != 0) {
                val iv = iconView(ctx, iconRes, 18, textColor)
                val ilp = LinearLayout.LayoutParams(dp(ctx, 18), dp(ctx, 18))
                ilp.marginEnd = dp(ctx, 8)
                addView(iv, ilp)
            }
            addView(TextView(ctx).apply {
                text = label
                textSize = textSizeSp
                setTypeface(null, Typeface.BOLD)
                setTextColor(textColor)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            setOnClickListener { onClick() }
        }
    }

    fun badgePill(
        ctx: Context,
        textStr: String,
        bgColor: Int,
        textColor: Int,
        textSizeSp: Float = 12f
    ): TextView {
        return TextView(ctx).apply {
            text = textStr
            textSize = textSizeSp
            setTypeface(null, Typeface.BOLD)
            setTextColor(textColor)
            background = roundedBg(ctx, bgColor, 999)
            setPadding(dp(ctx, 10), dp(ctx, 4), dp(ctx, 10), dp(ctx, 4))
            gravity = Gravity.CENTER
        }
    }

    data class TopBarRefs(val root: LinearLayout, val titleView: TextView, val subtitleView: TextView)

    fun topBar(
        act: BaseActivity,
        titleText: String,
        subtitleText: String? = null,
        showBack: Boolean = true,
        trailing: List<View> = emptyList()
    ): TopBarRefs {
        val wrapper = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c(act, R.color.bg_surface))
        }
        val row = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(act, 14), dp(act, 10), dp(act, 14), dp(act, 10))
            minimumHeight = dp(act, 62)
        }
        if (showBack) {
            val back = iconButton(
                act, R.drawable.ic_back,
                sizeDp = 40, iconSizeDp = 20,
                bgColor = c(act, R.color.bg_surface_alt),
                iconTint = c(act, R.color.text_primary),
                contentDesc = "رجوع"
            ) { act.finish() }
            val blp = LinearLayout.LayoutParams(dp(act, 40), dp(act, 40))
            blp.marginEnd = dp(act, 12)
            row.addView(back, blp)
        }
        val titleCol = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tvTitle = TextView(act).apply {
            text = titleText
            textSize = 17.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(c(act, R.color.text_primary))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }
        val tvSub = TextView(act).apply {
            text = subtitleText ?: ""
            textSize = 12f
            setTextColor(c(act, R.color.text_secondary))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            visibility = if (subtitleText.isNullOrBlank()) View.GONE else View.VISIBLE
        }
        titleCol.addView(tvTitle)
        titleCol.addView(tvSub)
        row.addView(titleCol, LinearLayout.LayoutParams(0, -2, 1f))

        for (v in trailing) {
            val lp = (v.layoutParams as? LinearLayout.LayoutParams) ?: LinearLayout.LayoutParams(-2, -2)
            lp.marginStart = dp(act, 8)
            row.addView(v, lp)
        }
        wrapper.addView(row, LinearLayout.LayoutParams(-1, -2))
        wrapper.addView(View(act).apply {
            setBackgroundColor(c(act, R.color.border_subtle))
        }, LinearLayout.LayoutParams(-1, dp(act, 1)))
        return TopBarRefs(wrapper, tvTitle, tvSub)
    }

    fun sectionHeader(ctx: Context, title: String): TextView {
        return TextView(ctx).apply {
            text = title
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(c(ctx, R.color.text_secondary))
            setPadding(dp(ctx, 4), dp(ctx, 16), dp(ctx, 4), dp(ctx, 10))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }
    }

    fun styledInput(
        ctx: Context,
        hintText: String,
        inputTypeFlags: Int = android.text.InputType.TYPE_CLASS_TEXT,
        minLinesCount: Int = 1
    ): EditText {
        return EditText(ctx).apply {
            hint = hintText
            inputType = inputTypeFlags
            minLines = minLinesCount
            textSize = 15f
            setTextColor(c(ctx, R.color.text_primary))
            setHintTextColor(c(ctx, R.color.text_tertiary))
            background = roundedBg(ctx, c(ctx, R.color.bg_canvas), 14, 1, c(ctx, R.color.border_strong))
            setPadding(dp(ctx, 16), dp(ctx, 13), dp(ctx, 16), dp(ctx, 13))
            gravity = if (minLinesCount > 1) Gravity.TOP or Gravity.START else Gravity.CENTER_VERTICAL or Gravity.START
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }
    }

    fun emptyStateCard(
        ctx: Context,
        @DrawableRes iconRes: Int,
        badgeBg: Int,
        iconTint: Int,
        title: String,
        subtitle: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null
    ): LinearLayout {
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(ctx, 24), dp(ctx, 32), dp(ctx, 24), dp(ctx, 32))
            background = roundedBg(
                ctx,
                c(ctx, R.color.bg_surface),
                22,
                strokeWidthDp = 1,
                strokeColor = c(ctx, R.color.border_strong),
                dashWidthDp = 6,
                dashGapDp = 5
            )
            addView(iconBadge(ctx, iconRes, 60, 28, badgeBg, iconTint, 18))
            addView(TextView(ctx).apply {
                text = title
                textSize = 17f
                setTypeface(null, Typeface.BOLD)
                setTextColor(c(ctx, R.color.text_primary))
                gravity = Gravity.CENTER
                setPadding(0, dp(ctx, 16), 0, dp(ctx, 6))
            })
            addView(TextView(ctx).apply {
                text = subtitle
                textSize = 13.5f
                setTextColor(c(ctx, R.color.text_secondary))
                gravity = Gravity.CENTER
                setLineSpacing(dpf(ctx, 3), 1f)
            })
            if (actionLabel != null && onAction != null) {
                val btn = pillButton(ctx, actionLabel, R.drawable.ic_add, heightDp = 46) { onAction() }
                val blp = LinearLayout.LayoutParams(-2, -2)
                blp.topMargin = dp(ctx, 20)
                addView(btn, blp)
            }
        }
    }

    fun showStyledDialog(
        ctx: Context,
        title: String,
        subtitle: String? = null,
        body: View? = null,
        positiveText: String? = null,
        positiveDanger: Boolean = false,
        onPositive: ((AlertDialog) -> Unit)? = null,
        negativeText: String? = "إلغاء",
        neutralText: String? = null,
        onNeutral: ((AlertDialog) -> Unit)? = null
    ): AlertDialog {
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 22), dp(ctx, 22), dp(ctx, 22), dp(ctx, 18))
            background = roundedBg(ctx, c(ctx, R.color.bg_surface), 24, 1, c(ctx, R.color.border_subtle))
        }
        card.addView(TextView(ctx).apply {
            text = title
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(c(ctx, R.color.text_primary))
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        if (!subtitle.isNullOrBlank()) {
            card.addView(TextView(ctx).apply {
                text = subtitle
                textSize = 13.5f
                setTextColor(c(ctx, R.color.text_secondary))
                setPadding(0, dp(ctx, 6), 0, 0)
                setLineSpacing(dpf(ctx, 2), 1f)
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            })
        }
        if (body != null) {
            val blp = LinearLayout.LayoutParams(-1, -2)
            blp.topMargin = dp(ctx, 16)
            card.addView(body, blp)
        }

        val wrap = FrameLayout(ctx).apply {
            setPadding(dp(ctx, 16), dp(ctx, 16), dp(ctx, 16), dp(ctx, 16))
            addView(card, FrameLayout.LayoutParams(-1, -2))
        }
        val dialog = AlertDialog.Builder(ctx).setView(wrap).create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val actions = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(0, dp(ctx, 20), 0, 0)
        }
        if (neutralText != null && onNeutral != null) {
            val nb = pillButton(
                ctx, neutralText,
                bgColor = c(ctx, R.color.bg_surface_alt),
                textColor = c(ctx, R.color.text_primary),
                rippleColor = c(ctx, R.color.ripple_surface),
                heightDp = 42, horizPadDp = 14, textSizeSp = 13.5f
            ) { onNeutral(dialog) }
            val nlp = LinearLayout.LayoutParams(-2, -2)
            nlp.marginEnd = dp(ctx, 8)
            actions.addView(nb, nlp)
            actions.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        }
        if (negativeText != null) {
            val cancelBtn = pillButton(
                ctx, negativeText,
                bgColor = Color.TRANSPARENT,
                textColor = c(ctx, R.color.text_secondary),
                rippleColor = c(ctx, R.color.ripple_surface),
                heightDp = 42, horizPadDp = 14, textSizeSp = 14f
            ) { dialog.dismiss() }
            val clp = LinearLayout.LayoutParams(-2, -2)
            clp.marginEnd = dp(ctx, 6)
            actions.addView(cancelBtn, clp)
        }
        if (positiveText != null && onPositive != null) {
            val posColor = if (positiveDanger) c(ctx, R.color.accent_red) else c(ctx, R.color.brand_primary)
            val okBtn = pillButton(
                ctx, positiveText,
                bgColor = posColor,
                textColor = c(ctx, R.color.brand_on_primary),
                heightDp = 42, horizPadDp = 20, textSizeSp = 14f
            ) { onPositive(dialog) }
            actions.addView(okBtn, LinearLayout.LayoutParams(-2, -2))
        }
        card.addView(actions, LinearLayout.LayoutParams(-1, -2))
        dialog.show()
        return dialog
    }
}
