package com.tw1st.iz_time

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.Base64
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * Loads and normalizes every app icon into an EXACT 96x96 rounded-square ARGB_8888 Bitmap.
 * This completely eliminates the widget bug where certain adaptive/vector icons rendered
 * larger or differently scaled than others.
 */
object AppIconHelper {
    private const val NORMALIZED_SIZE = 96
    private const val CORNER_RADIUS = 20f

    private val bitmapCache = LruCache<String, Bitmap>(80)
    private val base64Cache = LruCache<String, String>(80)
    private val nameToPackageMap = ConcurrentHashMap<String, String>()
    @Volatile
    private var packagesIndexed = false

    private fun indexPackagesIfNeeded(context: Context) {
        if (packagesIndexed) return
        try {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val infos = pm.queryIntentActivities(intent, 0)
            for (info in infos) {
                val label = info.loadLabel(pm).toString()
                val pkg = info.activityInfo.packageName
                nameToPackageMap[label.lowercase()] = pkg
                nameToPackageMap[pkg] = pkg
            }
            packagesIndexed = true
        } catch (_: Exception) {
        }
    }

    fun getNormalizedIconBitmap(context: Context, packageName: String, appName: String): Bitmap {
        val cacheKey = if (packageName.isNotBlank()) packageName else appName
        synchronized(bitmapCache) {
            bitmapCache.get(cacheKey)?.let { return it }
        }

        val pm = context.packageManager
        var drawable: Drawable? = null

        if (packageName.isNotBlank()) {
            try {
                drawable = pm.getApplicationIcon(packageName)
            } catch (_: Exception) {
            }
        }

        if (drawable == null && appName.isNotBlank()) {
            indexPackagesIfNeeded(context)
            val resolved = nameToPackageMap[appName.lowercase()]
            if (resolved != null) {
                try {
                    drawable = pm.getApplicationIcon(resolved)
                } catch (_: Exception) {
                }
            }
        }

        val bmp = if (drawable != null) {
            renderNormalizedDrawable(drawable)
        } else {
            renderFallbackInitial(appName.ifBlank { packageName })
        }

        synchronized(bitmapCache) {
            bitmapCache.put(cacheKey, bmp)
        }
        return bmp
    }

    fun getNormalizedIconBase64(context: Context, packageName: String, appName: String): String {
        val cacheKey = if (packageName.isNotBlank()) packageName else appName
        synchronized(base64Cache) {
            base64Cache.get(cacheKey)?.let { return it }
        }

        val bmp = getNormalizedIconBitmap(context, packageName, appName)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
        val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)

        synchronized(base64Cache) {
            base64Cache.put(cacheKey, encoded)
        }
        return encoded
    }

    private fun renderNormalizedDrawable(drawable: Drawable): Bitmap {
        val bmp = Bitmap.createBitmap(NORMALIZED_SIZE, NORMALIZED_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // Clip to uniform rounded square so every single icon has identical outer silhouette & size
        val clipPath = Path().apply {
            addRoundRect(
                RectF(0f, 0f, NORMALIZED_SIZE.toFloat(), NORMALIZED_SIZE.toFloat()),
                CORNER_RADIUS,
                CORNER_RADIUS,
                Path.Direction.CW
            )
        }
        canvas.save()
        canvas.clipPath(clipPath)

        // Draw into exact fixed bounds (0, 0, 96, 96) regardless of intrinsic dimensions/DPI
        val copy = drawable.constantState?.newDrawable()?.mutate() ?: drawable
        copy.setBounds(0, 0, NORMALIZED_SIZE, NORMALIZED_SIZE)
        copy.draw(canvas)

        canvas.restore()
        return bmp
    }

    private fun renderFallbackInitial(name: String): Bitmap {
        val bmp = Bitmap.createBitmap(NORMALIZED_SIZE, NORMALIZED_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF2C2C32")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(
            RectF(0f, 0f, NORMALIZED_SIZE.toFloat(), NORMALIZED_SIZE.toFloat()),
            CORNER_RADIUS,
            CORNER_RADIUS,
            bgPaint
        )

        val initial = name.trim().firstOrNull()?.uppercase() ?: "•"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFFF3B30")
            textSize = 44f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val fm = textPaint.fontMetrics
        val y = NORMALIZED_SIZE / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(initial, NORMALIZED_SIZE / 2f, y, textPaint)
        return bmp
    }

    /**
     * Renders the app icon clipped to a crisp circle surrounded by a colored status border ring.
     * Used by the Horizontal Circular-Icon Widget.
     */
    fun getCircularRingBitmap(
        context: Context,
        packageName: String,
        appName: String,
        borderColor: Int,
        isCompleted: Boolean
    ): Bitmap {
        val size = 128
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cx = size / 2f
        val cy = size / 2f
        val strokeW = 9f
        val innerRadius = (size / 2f) - strokeW - 3f

        // Dark obsidian backing circle
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF14141C")
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, innerRadius + 2f, bgPaint)

        // Draw circular-clipped app icon
        val src = getNormalizedIconBitmap(context, packageName, appName)
        val clipPath = Path().apply {
            addCircle(cx, cy, innerRadius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)
        val destRect = RectF(cx - innerRadius, cy - innerRadius, cx + innerRadius, cy + innerRadius)
        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = if (isCompleted) 155 else 255
        }
        canvas.drawBitmap(src, null, destRect, iconPaint)
        canvas.restore()

        // Outer color-coded status border ring
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColor
            style = Paint.Style.STROKE
            strokeWidth = strokeW
        }
        canvas.drawCircle(cx, cy, (size / 2f) - (strokeW / 2f) - 1f, ringPaint)
        return out
    }
}
