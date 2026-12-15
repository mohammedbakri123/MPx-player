package com.mpx.player.ui.screens.settings.appicon

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.mpx.player.R

/** Backdrop color of a customizable launcher icon. */
enum class IconBackground(
    val key: String,
    @ColorRes val colorRes: Int,
    @StringRes val labelRes: Int,
) {
    Black("Black", R.color.icon_bg_black, R.string.app_icon_bg_black),
    White("White", R.color.icon_bg_white, R.string.app_icon_bg_white),
    Charcoal("Charcoal", R.color.icon_bg_charcoal, R.string.app_icon_bg_charcoal),
    Indigo("Indigo", R.color.icon_bg_indigo, R.string.app_icon_bg_indigo),
    Violet("Violet", R.color.icon_bg_violet, R.string.app_icon_bg_violet),
    Lagoon("Lagoon", R.color.icon_bg_lagoon, R.string.app_icon_bg_lagoon),
    Azure("Azure", R.color.icon_bg_azure, R.string.app_icon_bg_azure),
    Lilac("Lilac", R.color.icon_bg_lilac, R.string.app_icon_bg_lilac),
    Mint("Mint", R.color.icon_bg_mint, R.string.app_icon_bg_mint),
    Ember("Ember", R.color.icon_bg_ember, R.string.app_icon_bg_ember),
    Crimson("Crimson", R.color.icon_bg_crimson, R.string.app_icon_bg_crimson),
    Rose("Rose", R.color.icon_bg_rose, R.string.app_icon_bg_rose),
    Peach("Peach", R.color.icon_bg_peach, R.string.app_icon_bg_peach),
    Amber("Amber", R.color.icon_bg_amber, R.string.app_icon_bg_amber),
    Lemon("Lemon", R.color.icon_bg_lemon, R.string.app_icon_bg_lemon),
    Lime("Lime", R.color.icon_bg_lime, R.string.app_icon_bg_lime),
    Forest("Forest", R.color.icon_bg_forest, R.string.app_icon_bg_forest),
    Teal("Teal", R.color.icon_bg_teal, R.string.app_icon_bg_teal),
    Sky("Sky", R.color.icon_bg_sky, R.string.app_icon_bg_sky),
    Cobalt("Cobalt", R.color.icon_bg_cobalt, R.string.app_icon_bg_cobalt),
    Plum("Plum", R.color.icon_bg_plum, R.string.app_icon_bg_plum),
    Cocoa("Cocoa", R.color.icon_bg_cocoa, R.string.app_icon_bg_cocoa),
    Wallpaper("Wallpaper", R.color.icon_bg_wallpaper, R.string.app_icon_bg_wallpaper),
}

/** Logo finish drawn over a background as an adaptive icon foreground layer. */
enum class IconMark(
    val key: String,
    @DrawableRes val layerRes: Int,
    @StringRes val labelRes: Int,
) {
    Light3d("Light3d", R.drawable.ic_launcher_light3d_foreground, R.string.app_icon_logo_light3d),
    Dark3d("Dark3d", R.drawable.ic_launcher_dark3d_foreground, R.string.app_icon_logo_dark3d),
    Gradient("Gradient", R.drawable.ic_launcher_gradient_foreground, R.string.app_icon_logo_gradient),
    MonoWhite("MonoWhite", R.drawable.ic_launcher_monowhite_foreground, R.string.app_icon_logo_monowhite),
    MonoBlack("MonoBlack", R.drawable.ic_launcher_monoblack_foreground, R.string.app_icon_logo_monoblack),
}

/**
 * One packaged launcher icon: a high-contrast [background] + [mark] pair backed by an
 * `<activity-alias>`, an adaptive mipmap, and a matching Android 13+ splash theme.
 */
class LauncherIcon(
    val background: IconBackground,
    val mark: IconMark,
    @DrawableRes val previewRes: Int,
    @StyleRes val splashThemeRes: Int,
) {
    val aliasName: String get() = "com.mpx.player.Icon${background.key}${mark.key}"

    override fun equals(other: Any?): Boolean =
        other is LauncherIcon && other.background == background && other.mark == mark

    override fun hashCode(): Int = background.hashCode() * 31 + mark.hashCode()

    companion object {
        val entries: List<LauncherIcon> = listOf(
            LauncherIcon(IconBackground.Black, IconMark.Light3d, R.mipmap.ic_launcher_black_light3d, R.style.Theme_MPx_Splash_BlackLight3d),
            LauncherIcon(IconBackground.Black, IconMark.Gradient, R.mipmap.ic_launcher_black_gradient, R.style.Theme_MPx_Splash_BlackGradient),
            LauncherIcon(IconBackground.Black, IconMark.MonoWhite, R.mipmap.ic_launcher_black_monowhite, R.style.Theme_MPx_Splash_BlackMonoWhite),
            LauncherIcon(IconBackground.White, IconMark.Dark3d, R.mipmap.ic_launcher_white_dark3d, R.style.Theme_MPx_Splash_WhiteDark3d),
            LauncherIcon(IconBackground.White, IconMark.Gradient, R.mipmap.ic_launcher_white_gradient, R.style.Theme_MPx_Splash_WhiteGradient),
            LauncherIcon(IconBackground.White, IconMark.MonoBlack, R.mipmap.ic_launcher_white_monoblack, R.style.Theme_MPx_Splash_WhiteMonoBlack),
            LauncherIcon(IconBackground.Charcoal, IconMark.Light3d, R.mipmap.ic_launcher_charcoal_light3d, R.style.Theme_MPx_Splash_CharcoalLight3d),
            LauncherIcon(IconBackground.Charcoal, IconMark.Gradient, R.mipmap.ic_launcher_charcoal_gradient, R.style.Theme_MPx_Splash_CharcoalGradient),
            LauncherIcon(IconBackground.Charcoal, IconMark.MonoWhite, R.mipmap.ic_launcher_charcoal_monowhite, R.style.Theme_MPx_Splash_CharcoalMonoWhite),
            LauncherIcon(IconBackground.Indigo, IconMark.Light3d, R.mipmap.ic_launcher_indigo_light3d, R.style.Theme_MPx_Splash_IndigoLight3d),
            LauncherIcon(IconBackground.Indigo, IconMark.MonoWhite, R.mipmap.ic_launcher_indigo_monowhite, R.style.Theme_MPx_Splash_IndigoMonoWhite),
            LauncherIcon(IconBackground.Violet, IconMark.Light3d, R.mipmap.ic_launcher_violet_light3d, R.style.Theme_MPx_Splash_VioletLight3d),
            LauncherIcon(IconBackground.Violet, IconMark.Gradient, R.mipmap.ic_launcher_violet_gradient, R.style.Theme_MPx_Splash_VioletGradient),
            LauncherIcon(IconBackground.Violet, IconMark.MonoWhite, R.mipmap.ic_launcher_violet_monowhite, R.style.Theme_MPx_Splash_VioletMonoWhite),
            LauncherIcon(IconBackground.Lagoon, IconMark.Light3d, R.mipmap.ic_launcher_lagoon_light3d, R.style.Theme_MPx_Splash_LagoonLight3d),
            LauncherIcon(IconBackground.Lagoon, IconMark.MonoWhite, R.mipmap.ic_launcher_lagoon_monowhite, R.style.Theme_MPx_Splash_LagoonMonoWhite),
            LauncherIcon(IconBackground.Lagoon, IconMark.Dark3d, R.mipmap.ic_launcher_lagoon_dark3d, R.style.Theme_MPx_Splash_LagoonDark3d),
            LauncherIcon(IconBackground.Azure, IconMark.Dark3d, R.mipmap.ic_launcher_azure_dark3d, R.style.Theme_MPx_Splash_AzureDark3d),
            LauncherIcon(IconBackground.Azure, IconMark.Gradient, R.mipmap.ic_launcher_azure_gradient, R.style.Theme_MPx_Splash_AzureGradient),
            LauncherIcon(IconBackground.Azure, IconMark.MonoBlack, R.mipmap.ic_launcher_azure_monoblack, R.style.Theme_MPx_Splash_AzureMonoBlack),
            LauncherIcon(IconBackground.Lilac, IconMark.Dark3d, R.mipmap.ic_launcher_lilac_dark3d, R.style.Theme_MPx_Splash_LilacDark3d),
            LauncherIcon(IconBackground.Lilac, IconMark.Gradient, R.mipmap.ic_launcher_lilac_gradient, R.style.Theme_MPx_Splash_LilacGradient),
            LauncherIcon(IconBackground.Lilac, IconMark.MonoBlack, R.mipmap.ic_launcher_lilac_monoblack, R.style.Theme_MPx_Splash_LilacMonoBlack),
            LauncherIcon(IconBackground.Mint, IconMark.Dark3d, R.mipmap.ic_launcher_mint_dark3d, R.style.Theme_MPx_Splash_MintDark3d),
            LauncherIcon(IconBackground.Mint, IconMark.Gradient, R.mipmap.ic_launcher_mint_gradient, R.style.Theme_MPx_Splash_MintGradient),
            LauncherIcon(IconBackground.Mint, IconMark.MonoBlack, R.mipmap.ic_launcher_mint_monoblack, R.style.Theme_MPx_Splash_MintMonoBlack),
            LauncherIcon(IconBackground.Ember, IconMark.Light3d, R.mipmap.ic_launcher_ember_light3d, R.style.Theme_MPx_Splash_EmberLight3d),
            LauncherIcon(IconBackground.Ember, IconMark.MonoWhite, R.mipmap.ic_launcher_ember_monowhite, R.style.Theme_MPx_Splash_EmberMonoWhite),
            LauncherIcon(IconBackground.Ember, IconMark.Dark3d, R.mipmap.ic_launcher_ember_dark3d, R.style.Theme_MPx_Splash_EmberDark3d),
            LauncherIcon(IconBackground.Ember, IconMark.MonoBlack, R.mipmap.ic_launcher_ember_monoblack, R.style.Theme_MPx_Splash_EmberMonoBlack),
            LauncherIcon(IconBackground.Crimson, IconMark.Light3d, R.mipmap.ic_launcher_crimson_light3d, R.style.Theme_MPx_Splash_CrimsonLight3d),
            LauncherIcon(IconBackground.Crimson, IconMark.MonoWhite, R.mipmap.ic_launcher_crimson_monowhite, R.style.Theme_MPx_Splash_CrimsonMonoWhite),
            LauncherIcon(IconBackground.Rose, IconMark.Dark3d, R.mipmap.ic_launcher_rose_dark3d, R.style.Theme_MPx_Splash_RoseDark3d),
            LauncherIcon(IconBackground.Rose, IconMark.MonoBlack, R.mipmap.ic_launcher_rose_monoblack, R.style.Theme_MPx_Splash_RoseMonoBlack),
            LauncherIcon(IconBackground.Peach, IconMark.Dark3d, R.mipmap.ic_launcher_peach_dark3d, R.style.Theme_MPx_Splash_PeachDark3d),
            LauncherIcon(IconBackground.Peach, IconMark.MonoBlack, R.mipmap.ic_launcher_peach_monoblack, R.style.Theme_MPx_Splash_PeachMonoBlack),
            LauncherIcon(IconBackground.Amber, IconMark.Dark3d, R.mipmap.ic_launcher_amber_dark3d, R.style.Theme_MPx_Splash_AmberDark3d),
            LauncherIcon(IconBackground.Amber, IconMark.MonoBlack, R.mipmap.ic_launcher_amber_monoblack, R.style.Theme_MPx_Splash_AmberMonoBlack),
            LauncherIcon(IconBackground.Lemon, IconMark.Dark3d, R.mipmap.ic_launcher_lemon_dark3d, R.style.Theme_MPx_Splash_LemonDark3d),
            LauncherIcon(IconBackground.Lemon, IconMark.MonoBlack, R.mipmap.ic_launcher_lemon_monoblack, R.style.Theme_MPx_Splash_LemonMonoBlack),
            LauncherIcon(IconBackground.Lime, IconMark.Dark3d, R.mipmap.ic_launcher_lime_dark3d, R.style.Theme_MPx_Splash_LimeDark3d),
            LauncherIcon(IconBackground.Lime, IconMark.MonoBlack, R.mipmap.ic_launcher_lime_monoblack, R.style.Theme_MPx_Splash_LimeMonoBlack),
            LauncherIcon(IconBackground.Forest, IconMark.Light3d, R.mipmap.ic_launcher_forest_light3d, R.style.Theme_MPx_Splash_ForestLight3d),
            LauncherIcon(IconBackground.Forest, IconMark.MonoWhite, R.mipmap.ic_launcher_forest_monowhite, R.style.Theme_MPx_Splash_ForestMonoWhite),
            LauncherIcon(IconBackground.Teal, IconMark.Light3d, R.mipmap.ic_launcher_teal_light3d, R.style.Theme_MPx_Splash_TealLight3d),
            LauncherIcon(IconBackground.Teal, IconMark.Dark3d, R.mipmap.ic_launcher_teal_dark3d, R.style.Theme_MPx_Splash_TealDark3d),
            LauncherIcon(IconBackground.Teal, IconMark.MonoWhite, R.mipmap.ic_launcher_teal_monowhite, R.style.Theme_MPx_Splash_TealMonoWhite),
            LauncherIcon(IconBackground.Teal, IconMark.MonoBlack, R.mipmap.ic_launcher_teal_monoblack, R.style.Theme_MPx_Splash_TealMonoBlack),
            LauncherIcon(IconBackground.Sky, IconMark.Dark3d, R.mipmap.ic_launcher_sky_dark3d, R.style.Theme_MPx_Splash_SkyDark3d),
            LauncherIcon(IconBackground.Sky, IconMark.MonoBlack, R.mipmap.ic_launcher_sky_monoblack, R.style.Theme_MPx_Splash_SkyMonoBlack),
            LauncherIcon(IconBackground.Cobalt, IconMark.Light3d, R.mipmap.ic_launcher_cobalt_light3d, R.style.Theme_MPx_Splash_CobaltLight3d),
            LauncherIcon(IconBackground.Cobalt, IconMark.MonoWhite, R.mipmap.ic_launcher_cobalt_monowhite, R.style.Theme_MPx_Splash_CobaltMonoWhite),
            LauncherIcon(IconBackground.Plum, IconMark.Light3d, R.mipmap.ic_launcher_plum_light3d, R.style.Theme_MPx_Splash_PlumLight3d),
            LauncherIcon(IconBackground.Plum, IconMark.MonoWhite, R.mipmap.ic_launcher_plum_monowhite, R.style.Theme_MPx_Splash_PlumMonoWhite),
            LauncherIcon(IconBackground.Cocoa, IconMark.Light3d, R.mipmap.ic_launcher_cocoa_light3d, R.style.Theme_MPx_Splash_CocoaLight3d),
            LauncherIcon(IconBackground.Cocoa, IconMark.MonoWhite, R.mipmap.ic_launcher_cocoa_monowhite, R.style.Theme_MPx_Splash_CocoaMonoWhite),
            LauncherIcon(IconBackground.Wallpaper, IconMark.Light3d, R.mipmap.ic_launcher_wallpaper_light3d, R.style.Theme_MPx_Splash_WallpaperLight3d),
            LauncherIcon(IconBackground.Wallpaper, IconMark.Dark3d, R.mipmap.ic_launcher_wallpaper_dark3d, R.style.Theme_MPx_Splash_WallpaperDark3d),
            LauncherIcon(IconBackground.Wallpaper, IconMark.MonoWhite, R.mipmap.ic_launcher_wallpaper_monowhite, R.style.Theme_MPx_Splash_WallpaperMonoWhite),
            LauncherIcon(IconBackground.Wallpaper, IconMark.MonoBlack, R.mipmap.ic_launcher_wallpaper_monoblack, R.style.Theme_MPx_Splash_WallpaperMonoBlack),
        )

        /** Default launcher icon: Pure Black with the 3D Light MPx emblem. */
        val Default: LauncherIcon = of(IconBackground.Black, IconMark.Light3d)!!

        fun of(background: IconBackground, mark: IconMark): LauncherIcon? =
            entries.firstOrNull { it.background == background && it.mark == mark }

        fun marksFor(background: IconBackground): List<IconMark> =
            entries.filter { it.background == background }.map { it.mark }

        /** Keeps [mark] if readable on [background], otherwise falls back to [background]'s lead mark. */
        fun resolve(background: IconBackground, mark: IconMark): LauncherIcon =
            of(background, mark) ?: entries.first { it.background == background }

        /** Matches a free-form custom ARGB color to the perceptually closest packaged launcher icon via CIE LAB. */
        fun closest(context: Context, color: Int, mark: IconMark): LauncherIcon {
            val requested = DoubleArray(3)
            ColorUtils.colorToLAB(color or 0xFF000000.toInt(), requested)
            val candidate = DoubleArray(3)
            val background = IconBackground.entries
                .asSequence()
                .filter { it != IconBackground.Wallpaper }
                .minByOrNull { option ->
                    ColorUtils.colorToLAB(ContextCompat.getColor(context, option.colorRes), candidate)
                    val dl = requested[0] - candidate[0]
                    val da = requested[1] - candidate[1]
                    val db = requested[2] - candidate[2]
                    dl * dl + da * da + db * db
                } ?: IconBackground.Black
            return of(background, mark) ?: run {
                val bgColor = ContextCompat.getColor(context, background.colorRes)
                val readable = if (ColorUtils.calculateLuminance(bgColor) > 0.25) {
                    IconMark.Dark3d
                } else {
                    IconMark.Light3d
                }
                of(background, readable) ?: resolve(background, mark)
            }
        }
    }
}

object LauncherIconManager {
    private const val ENABLED = PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    private const val DISABLED = PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    private const val DEFAULT_STATE = PackageManager.COMPONENT_ENABLED_STATE_DEFAULT

    @Volatile
    private var cachedCurrent: LauncherIcon? = null
    private var cachedArtwork: Pair<LauncherIcon, Bitmap>? = null

    private fun component(context: Context, name: String): ComponentName =
        ComponentName(context.packageName, name)

    private fun stateOf(context: Context, name: String): Int =
        context.packageManager.getComponentEnabledSetting(component(context, name))

    private fun readCurrent(context: Context): LauncherIcon =
        LauncherIcon.entries.firstOrNull { stateOf(context, it.aliasName) == ENABLED }
            ?: LauncherIcon.Default

    fun current(context: Context): LauncherIcon =
        cachedCurrent ?: readCurrent(context).also { cachedCurrent = it }

    /**
     * Ensures exactly one launcher alias is active (repairs upgrade leftovers with zero or multiple
     * enabled aliases). No-op when the package manager state is already clean.
     */
    @Synchronized
    fun reconcile(context: Context) {
        val choice = readCurrent(context)
        val active = LauncherIcon.entries.filter {
            val state = stateOf(context, it.aliasName)
            state == ENABLED || (state == DEFAULT_STATE && it == LauncherIcon.Default)
        }
        if (active.size == 1 && active.first() == choice) {
            cachedCurrent = choice
            return
        }
        select(context, choice)
    }

    private fun applySplashTheme(activity: Activity, icon: LauncherIcon) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        runCatching { activity.splashScreen.setSplashScreenTheme(icon.splashThemeRes) }
    }

    @Suppress("DEPRECATION")
    fun refreshTaskIcon(activity: Activity) {
        runCatching { applySplashTheme(activity, current(activity)) }
        runCatching {
            val icon = current(activity)
            val customMode = CustomIconShortcut.appliedMode(activity)
            val bitmap = if (customMode == CustomIconShortcut.MODE_COLOR) {
                CustomIconShortcut.renderMasked(
                    context = activity,
                    color = CustomIconShortcut.savedColor(activity),
                    mark = CustomIconShortcut.savedMark(activity, icon.mark),
                    size = 128,
                ) ?: return@runCatching
            } else {
                cachedArtwork
                    ?.takeIf { it.first == icon && icon.background != IconBackground.Wallpaper }
                    ?.second
                    ?: run {
                        val drawable: Drawable = ContextCompat.getDrawable(activity, icon.previewRes)
                            ?: return@runCatching
                        Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).also {
                            drawable.setBounds(0, 0, it.width, it.height)
                            drawable.draw(Canvas(it))
                            cachedArtwork = icon to it
                        }
                    }
            }
            activity.setTaskDescription(
                ActivityManager.TaskDescription(activity.getString(R.string.app_name), bitmap),
            )
        }
    }

    private fun findActivity(context: Context): Activity? {
        var current = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            val base = current.baseContext
            if (base === current) break
            current = base
        }
        return current as? Activity
    }

    private fun targetStates(context: Context, icon: LauncherIcon): Map<ComponentName, Int> =
        LauncherIcon.entries.associate { entry ->
            component(context, entry.aliasName) to if (entry.aliasName == icon.aliasName) ENABLED else DISABLED
        }

    private fun applyStates(context: Context, changes: Map<ComponentName, Int>) {
        val pm = context.packageManager
        val flags = PackageManager.DONT_KILL_APP
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.setComponentEnabledSettings(
                changes.map { (name, state) ->
                    PackageManager.ComponentEnabledSetting(name, state, flags)
                },
            )
        } else {
            // Enable the new alias before disabling the rest so the app always has a launcher entry.
            changes.filterValues { it == ENABLED }.forEach { (name, state) ->
                pm.setComponentEnabledSetting(name, state, flags)
            }
            changes.filterValues { it != ENABLED }.forEach { (name, state) ->
                pm.setComponentEnabledSetting(name, state, flags)
            }
        }
    }

    @Synchronized
    @Suppress("DEPRECATION")
    fun select(context: Context, icon: LauncherIcon) {
        // Verify the target alias exists before mutating component states.
        context.packageManager.getActivityInfo(
            component(context, icon.aliasName),
            PackageManager.MATCH_DISABLED_COMPONENTS,
        )
        val changes = targetStates(context, icon)
        val previous = changes.keys.associateWith { context.packageManager.getComponentEnabledSetting(it) }
        try {
            applyStates(context, changes)
            check(changes.keys.all { context.packageManager.getComponentEnabledSetting(it) == changes.getValue(it) }) {
                "Launcher alias changes were not applied"
            }
        } catch (failure: Exception) {
            runCatching { applyStates(context, previous) }.exceptionOrNull()?.let(failure::addSuppressed)
            cachedCurrent = null
            throw failure
        }
        cachedCurrent = icon
        findActivity(context)?.let(::refreshTaskIcon)
    }
}
