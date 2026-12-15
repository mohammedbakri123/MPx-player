package com.mpx.player.ui.screens.settings.appicon

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Icon
import android.os.Build
import androidx.core.content.ContextCompat
import com.mpx.player.MainActivity
import com.mpx.player.R

/**
 * Manages custom-colored home-screen shortcuts and custom Recents task artwork.
 * Android launchers only allow packaged icons in the app drawer, so arbitrary custom colors
 * pair the closest native alias with an adaptive pinned home-screen shortcut.
 */
object CustomIconShortcut {
    const val MODE_PRESET = "preset"
    const val MODE_COLOR = "color"

    private const val SHORTCUT_ID = "mpx.custom-app-icon"
    private const val PREFERENCES = "mpx_custom_icon_shortcut"
    private const val DEFAULT_CUSTOM_COLOR = 0xFF1F2A6B.toInt()

    enum class Result { Requested, Updated, Unsupported, Failed }

    fun savedColor(context: Context): Int =
        prefs(context).getInt("color", DEFAULT_CUSTOM_COLOR) or 0xFF000000.toInt()

    fun savedMark(context: Context, fallback: IconMark): IconMark {
        val name = prefs(context).getString("mark", null)
        return IconMark.entries.firstOrNull { it.name == name } ?: fallback
    }

    fun appliedMode(context: Context): String =
        if (prefs(context).getString("active_mode", MODE_PRESET) == MODE_COLOR) {
            MODE_COLOR
        } else {
            MODE_PRESET
        }

    fun saveApplied(context: Context, mode: String, color: Int, mark: IconMark) {
        require(mode == MODE_PRESET || mode == MODE_COLOR)
        prefs(context)
            .edit()
            .putString("active_mode", mode)
            .putInt("color", color or 0xFF000000.toInt())
            .putString("mark", mark.name)
            .apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    fun render(
        context: Context,
        color: Int,
        mark: IconMark,
        size: Int = 432,
    ): Bitmap? {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(color or 0xFF000000.toInt())
        val foreground = ContextCompat.getDrawable(context, mark.layerRes)?.mutate() ?: return null
        foreground.setBounds(0, 0, size, size)
        foreground.draw(canvas)
        return bitmap
    }

    /**
     * Renders the custom icon masked to the device's adaptive icon shape (API 26+) or a rounded
     * squircle fallback (API 24–25) for Recents task descriptions.
     */
    fun renderMasked(
        context: Context,
        color: Int,
        mark: IconMark,
        size: Int,
    ): Bitmap? {
        val foreground = ContextCompat.getDrawable(context, mark.layerRes)?.mutate() ?: return null
        val opaqueColor = color or 0xFF000000.toInt()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val icon = AdaptiveIconDrawable(ColorDrawable(opaqueColor), foreground)
            return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
                icon.setBounds(0, 0, size, size)
                icon.draw(Canvas(it))
            }
        }
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = opaqueColor }
            val radius = size * 0.24f
            canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), radius, radius, paint)
            foreground.setBounds(0, 0, size, size)
            foreground.draw(canvas)
        }
    }

    /** Creates or updates a pinned adaptive home-screen shortcut with the exact custom color. */
    fun apply(context: Context, color: Int, mark: IconMark): Result {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return Result.Unsupported
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return Result.Unsupported
        val pinned = manager.pinnedShortcuts.firstOrNull { it.id == SHORTCUT_ID }
        if (pinned == null && !manager.isRequestPinShortcutSupported) return Result.Unsupported
        if (pinned?.isImmutable == true) return Result.Failed
        val bitmap = render(context, color, mark) ?: return Result.Failed
        val shortcut = ShortcutInfo.Builder(context, SHORTCUT_ID)
            .setShortLabel(context.getString(R.string.app_name))
            .setIcon(Icon.createWithAdaptiveBitmap(bitmap))
            .setIntent(
                Intent(context, MainActivity::class.java)
                    .setAction(Intent.ACTION_MAIN)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
            .build()
        return if (pinned != null) {
            if (!manager.updateShortcuts(listOf(shortcut))) {
                Result.Failed
            } else {
                if (!pinned.isEnabled) manager.enableShortcuts(listOf(SHORTCUT_ID))
                Result.Updated
            }
        } else {
            if (manager.requestPinShortcut(shortcut, null)) Result.Requested else Result.Failed
        }
    }
}
