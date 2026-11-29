package com.paco.scanner

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.TextUtils
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File

/**
 * One shared look for every screen: a calm midnight (dark) or warm paper (light) background,
 * sea-glass teal for actions, a touch of gold for the brand, a serif title, thin line icons,
 * and soft rounded cards with hairline borders.
 */
object Style {
    class Palette(
        val dark: Boolean,
        val bg: Int,
        val surface: Int,
        val surfaceHigh: Int,
        val border: Int,
        val text: Int,
        val muted: Int,
        val accent: Int,
        val onAccent: Int,
        val gold: Int,
        val success: Int,
        val danger: Int,
        val heroStart: Int,
        val heroEnd: Int,
    )

    val DARK = Palette(
        dark = true,
        bg = 0xFF0E1624.toInt(),
        surface = 0xFF162233.toInt(),
        surfaceHigh = 0xFF1D2B40.toInt(),
        border = 0xFF26364D.toInt(),
        text = 0xFFEEF2F7.toInt(),
        muted = 0xFF93A1B5.toInt(),
        accent = 0xFF5CC9C0.toInt(),
        onAccent = 0xFF062421.toInt(),
        gold = 0xFFD8B56A.toInt(),
        success = 0xFF6CCB97.toInt(),
        danger = 0xFFE88A8A.toInt(),
        heroStart = 0xFF2F9E96.toInt(),
        heroEnd = 0xFF1B5F73.toInt(),
    )

    val LIGHT = Palette(
        dark = false,
        bg = 0xFFF7F5F0.toInt(),
        surface = 0xFFFFFFFF.toInt(),
        surfaceHigh = 0xFFF1EEE7.toInt(),
        border = 0xFFE5E0D6.toInt(),
        text = 0xFF18212E.toInt(),
        muted = 0xFF6B7483.toInt(),
        accent = 0xFF1F8F88.toInt(),
        onAccent = 0xFFFFFFFF.toInt(),
        gold = 0xFFB08A3E.toInt(),
        success = 0xFF2E9A64.toInt(),
        danger = 0xFFC25151.toInt(),
        heroStart = 0xFF1F8F88.toInt(),
        heroEnd = 0xFF175A6E.toInt(),
    )

    /** Soft colors for folder icons, in order. */
    val folderColors = intArrayOf(0xFF5CC9C0.toInt(), 0xFF8DBF8F.toInt(), 0xFFA99BE0.toInt(), 0xFFE0B36A.toInt())

    // The Appearance choice has always been kept in the home screen's own settings file.
    private const val THEME_PREFS = "HomeActivity"

    fun themeChoice(c: Context) = c.getSharedPreferences(THEME_PREFS, Context.MODE_PRIVATE).getString("theme", "system") ?: "system"
    fun setThemeChoice(c: Context, value: String) =
        c.getSharedPreferences(THEME_PREFS, Context.MODE_PRIVATE).edit().putString("theme", value).apply()

    fun isDark(c: Context) = when (themeChoice(c)) {
        "dark" -> true
        "light" -> false
        else -> (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    fun palette(c: Context) = if (isDark(c)) DARK else LIGHT
    fun themeRes(c: Context) = if (isDark(c)) R.style.Theme_Paco_Dark else R.style.Theme_Paco

    val display: Typeface = Typeface.create("serif", Typeface.BOLD)
    val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val regular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)

    fun dp(c: Context, n: Number) = (n.toFloat() * c.resources.displayMetrics.density).toInt()
    fun withAlpha(color: Int, alpha: Int) = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    /** Colors the window and bars, and lets screens draw under them (padding added with [padForSystemBars]). */
    fun setUpWindow(activity: Activity, p: Palette) {
        val window = activity.window
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setBackgroundDrawable(ColorDrawable(p.bg))
        @Suppress("DEPRECATION")
        run { window.statusBarColor = Color.TRANSPARENT; window.navigationBarColor = p.bg }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !p.dark
            isAppearanceLightNavigationBars = !p.dark
        }
    }

    /** Keeps [view]'s content clear of the status bar, camera cut-out and navigation bar. */
    fun padForSystemBars(view: View, left: Int = 0, top: Int = 0, right: Int = 0, bottom: Int = 0) {
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(left + bars.left, top + bars.top, right + bars.right, bottom + bars.bottom)
            insets
        }
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = ViewCompat.requestApplyInsets(v)
            override fun onViewDetachedFromWindow(v: View) {}
        })
    }

    fun rounded(c: Context, fill: Int, radiusDp: Number, stroke: Int? = null, strokeDp: Number = 1, dashed: Boolean = false) =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(c, radiusDp).toFloat()
            if (stroke != null) {
                if (dashed) setStroke(dp(c, strokeDp), stroke, dp(c, 6).toFloat(), dp(c, 4).toFloat())
                else setStroke(dp(c, strokeDp).coerceAtLeast(1), stroke)
            }
        }

    fun oval(c: Context, fill: Int, stroke: Int? = null, strokeDp: Number = 1.5) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(fill)
        if (stroke != null) setStroke(dp(c, strokeDp), stroke)
    }

    /** Adds the gentle touch ripple on top of [shape]. */
    fun touchable(shape: Drawable, rippleColor: Int): Drawable =
        RippleDrawable(ColorStateList.valueOf(rippleColor), shape, null)

    fun icon(c: Context, res: Int, color: Int): Drawable = c.getDrawable(res)!!.mutate().apply { setTint(color) }

    fun iconView(c: Context, res: Int, color: Int) = ImageView(c).apply {
        setImageDrawable(icon(c, res, color))
        scaleType = ImageView.ScaleType.FIT_CENTER
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun text(c: Context, value: String, sizeSp: Float, color: Int, face: Typeface = regular, spacing: Float = 0f) = TextView(c).apply {
        text = value
        textSize = sizeSp
        setTextColor(color)
        typeface = face
        letterSpacing = spacing
        includeFontPadding = true
    }

    /** A small uppercase label, letter-spaced, for section headings. */
    fun label(c: Context, value: String, color: Int) = text(c, value.uppercase(), 11.5f, color, medium, 0.12f)

    /** An icon centered in a circle or rounded square of the given size. */
    fun iconBadge(c: Context, res: Int, iconColor: Int, background: Drawable, sizeDp: Int, iconDp: Int) = FrameLayout(c).apply {
        this.background = background
        addView(iconView(c, res, iconColor), FrameLayout.LayoutParams(dp(c, iconDp), dp(c, iconDp), Gravity.CENTER))
        layoutParams = LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp))
    }

    enum class Kind { FILLED, INVERSE, OUTLINED, SOFT, DANGER }

    /** A consistent button: optional line icon, medium label, rounded corners, touch ripple. */
    fun button(c: Context, p: Palette, label: String, iconRes: Int?, kind: Kind, heightDp: Int = 52, sizeSp: Float = 15f, onClick: () -> Unit): LinearLayout {
        val (fill, fg, stroke) = when (kind) {
            Kind.FILLED -> Triple(p.accent, p.onAccent, null)
            Kind.INVERSE -> Triple(p.text, p.bg, null)
            Kind.OUTLINED -> Triple(Color.TRANSPARENT, p.text, p.border)
            Kind.SOFT -> Triple(p.surfaceHigh, p.text, null)
            Kind.DANGER -> Triple(withAlpha(p.danger, if (p.dark) 34 else 24), p.danger, null)
        }
        return LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = dp(c, heightDp)
            setPadding(dp(c, 12), 0, dp(c, 12), 0)
            background = touchable(rounded(c, fill, 16, stroke), withAlpha(if (kind == Kind.FILLED || kind == Kind.INVERSE) fg else p.accent, 50))
            isClickable = true
            isFocusable = true
            contentDescription = label
            if (iconRes != null) addView(iconView(c, iconRes, fg), LinearLayout.LayoutParams(dp(c, 19), dp(c, 19)).apply { rightMargin = dp(c, 8) })
            addView(text(c, label, sizeSp, fg, medium).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            setOnClickListener { onClick() }
        }
    }
}

/** Small pictures of each PDF's first page, plus its page count, remembered between redraws. */
object PdfThumbs {
    class Thumb(val bitmap: Bitmap?, val pages: Int)

    private val cache = LruCache<String, Thumb>(40)

    fun get(file: File, widthPx: Int): Thumb {
        val key = "${file.absolutePath}|${file.lastModified()}|$widthPx"
        cache.get(key)?.let { return it }
        val thumb = render(file, widthPx)
        cache.put(key, thumb)
        return thumb
    }

    private fun render(file: File, widthPx: Int): Thumb {
        var fd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        return try {
            fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(fd)
            fd = null // the renderer closes it now
            val count = renderer.pageCount
            if (count == 0) return Thumb(null, 0)
            val page = renderer.openPage(0)
            try {
                val height = (widthPx * page.height.toFloat() / page.width.coerceAtLeast(1)).toInt().coerceIn(1, widthPx * 3)
                val bitmap = Bitmap.createBitmap(widthPx, height, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                Thumb(bitmap, count)
            } finally {
                page.close()
            }
        } catch (e: Exception) {
            Thumb(null, 0)
        } catch (e: OutOfMemoryError) {
            Thumb(null, 0)
        } finally {
            try { renderer?.close() } catch (_: Exception) {}
            try { fd?.close() } catch (_: Exception) {}
        }
    }
}
