package io.github.samulvanunu.konsey.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import io.github.samulvanunu.konsey.R

/**
 * Kullanıcının seçtiği ana ekran ikonu. Her ikon AndroidManifest'te bir activity-alias;
 * seçilen etkinleştirilir, diğerleri kapatılır.
 */
object AppIcons {

    data class Icon(val id: String, val label: String, val alias: String, val fg: Int)

    val all = listOf(
        Icon("classic", "Klasik", ".LauncherClassic", R.mipmap.ic_launcher_foreground),
        Icon("a", "Monogram", ".LauncherA", R.drawable.ic_icon_a_fg),
        Icon("b", "Kurt", ".LauncherB", R.drawable.ic_icon_b_fg),
        Icon("c", "Terminal", ".LauncherC", R.drawable.ic_icon_c_fg),
        Icon("d", "Kırmızı V", ".LauncherD", R.drawable.ic_icon_d_fg),
    )

    private fun component(context: Context, alias: String) =
        ComponentName(context.packageName, context.packageName + alias)

    /** Şu an etkin olan ikon */
    fun current(context: Context): String {
        val pm = context.packageManager
        return all.firstOrNull { icon ->
            when (pm.getComponentEnabledSetting(component(context, icon.alias))) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon.id == "classic"
                else -> false
            }
        }?.id ?: "classic"
    }

    /** İkonu değiştirir. Bazı başlatıcılar değişikliği birkaç saniye sonra gösterir. */
    fun set(context: Context, id: String) {
        val pm = context.packageManager
        val target = all.firstOrNull { it.id == id } ?: return
        // Önce yeniyi aç, sonra diğerlerini kapat (ikonun hiç kaybolmaması için)
        pm.setComponentEnabledSetting(
            component(context, target.alias),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
        all.filter { it.id != id }.forEach {
            pm.setComponentEnabledSetting(
                component(context, it.alias),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}
