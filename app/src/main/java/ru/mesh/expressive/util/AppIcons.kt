package ru.mesh.expressive.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/** Варианты значка приложения: у каждого свой activity-alias в манифесте. */
object AppIcons {
    data class Variant(val id: String, val title: String, val aliasName: String, val color: Long)

    val all = listOf(
        Variant("default", "Стандартный", "IconDefault", 0xFF131A26),
        Variant("blue", "Синий", "IconBlue", 0xFF1E5FD6),
        Variant("green", "Зелёный", "IconGreen", 0xFF1F8A4C),
        Variant("rose", "Розовый", "IconRose", 0xFFC2185B),
        Variant("orange", "Оранжевый", "IconOrange", 0xFFE8650A),
        Variant("violet", "Фиолетовый", "IconViolet", 0xFF6A2FC4)
    )

    private fun component(context: Context, v: Variant) =
        ComponentName(context, "ru.mesh.expressive.${v.aliasName}")

    /** Включает выбранный значок и выключает остальные. Приложение при этом не закрывается. */
    fun apply(context: Context, id: String) {
        val pm = context.packageManager
        val chosen = all.firstOrNull { it.id == id } ?: all.first()
        // сначала включаем новый, потом выключаем старые — иконка не пропадает
        pm.setComponentEnabledSetting(
            component(context, chosen),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP
        )
        all.filter { it.id != chosen.id }.forEach {
            pm.setComponentEnabledSetting(
                component(context, it),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP
            )
        }
    }
}
