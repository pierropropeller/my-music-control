package io.molly.music.data

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import java.io.File

/** Caches source-app launcher icons so the record list can show them even when package visibility is limited. */
object AppIcons {
    private const val CACHE_VERSION = "launcher-v2"

    private fun dir(ctx: Context) = File(ctx.filesDir, "app_icons").also { it.mkdirs() }
    fun file(ctx: Context, pkg: String) = File(dir(ctx), pkg.replace('/', '_') + ".png")

    /** 0.1.1 saved the notification smallIcon, which is often a white status-bar glyph. Drop those once. */
    private fun dropOldCache(ctx: Context) {
        val d = dir(ctx)
        val marker = File(d, CACHE_VERSION)
        if (marker.exists()) return
        d.listFiles()?.forEach { if (it.name.endsWith(".png")) it.delete() }
        runCatching { marker.writeText("1") }
    }

    private fun saveDrawable(ctx: Context, pkg: String, dr: Drawable?) {
        if (dr == null || pkg.isBlank()) return
        try {
            val bmp = drawableToBitmap(dr, 144)
            file(ctx, pkg).outputStream().use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
        } catch (_: Exception) {}
    }

    private fun notifDir(ctx: Context) = File(ctx.filesDir, "app_notif_icons").also { it.mkdirs() }
    private fun notifFile(ctx: Context, pkg: String) = File(notifDir(ctx), pkg.replace('/', '_') + ".png")

    /** Saves the notification small icon (usually a white status-bar glyph) for the optional badge style. */
    fun saveNotificationIcon(ctx: Context, pkg: String, icon: android.graphics.drawable.Icon?) {
        if (icon == null || pkg.isBlank()) return
        try {
            val dr = icon.loadDrawable(ctx) ?: return
            val bmp = drawableToBitmap(dr, 96)
            notifFile(ctx, pkg).outputStream().use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
        } catch (_: Exception) {}
    }

    fun loadNotificationBitmap(ctx: Context, pkg: String): Bitmap? {
        val f = notifFile(ctx, pkg)
        if (!f.exists()) return null
        return runCatching { android.graphics.BitmapFactory.decodeFile(f.absolutePath) }.getOrNull()
    }

    /** Turns every visible pixel white, keeping its alpha, so the glyph shows on the pink square. */
    fun toWhite(bmp: Bitmap): Bitmap {
        val out = bmp.copy(Bitmap.Config.ARGB_8888, true)
        for (y in 0 until out.height) for (x in 0 until out.width) {
            val a = (out.getPixel(x, y) ushr 24) and 0xFF
            out.setPixel(x, y, (a shl 24) or 0xFFFFFF)
        }
        return out
    }

    fun saveLauncherIcon(ctx: Context, pkg: String) {
        if (pkg.isBlank()) return
        dropOldCache(ctx)
        if (file(ctx, pkg).exists()) return
        try {
            saveDrawable(ctx, pkg, ctx.packageManager.getApplicationIcon(pkg))
        } catch (_: Exception) {}
    }

    fun saveFromPackage(ctx: Context, pkg: String) = saveLauncherIcon(ctx, pkg)

    fun loadBitmap(ctx: Context, pkg: String): Bitmap? {
        dropOldCache(ctx)
        // Prefer the live launcher icon so a stale cache can never win.
        try {
            val d = ctx.packageManager.getApplicationIcon(pkg)
            val f = file(ctx, pkg)
            if (!f.exists()) saveDrawable(ctx, pkg, d)
            return drawableToBitmap(d, 144)
        } catch (_: PackageManager.NameNotFoundException) {
        } catch (_: Exception) {
        }
        val f = file(ctx, pkg)
        if (f.exists()) return android.graphics.BitmapFactory.decodeFile(f.absolutePath)
        return null
    }

    /** True when the visible pixels are (almost) all white / very light, so the icon vanishes on the pink background. */
    fun isLightMonochrome(bmp: Bitmap): Boolean {
        var visible = 0
        var light = 0
        val stepX = maxOf(1, bmp.width / 48)
        val stepY = maxOf(1, bmp.height / 48)
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                val c = bmp.getPixel(x, y)
                val a = (c ushr 24) and 0xFF
                if (a > 60) {
                    visible++
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    val lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
                    if (lum > 0.82) light++
                }
                x += stepX
            }
            y += stepY
        }
        if (visible == 0) return true
        return light.toDouble() / visible > 0.9
    }

    private fun drawableToBitmap(d: Drawable, size: Int): Bitmap {
        if (d is BitmapDrawable && d.bitmap != null) {
            return Bitmap.createScaledBitmap(d.bitmap, size, size, true)
        }
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        d.setBounds(0, 0, size, size)
        d.draw(c)
        return bmp
    }
}
