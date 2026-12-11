package app.todo.compat

import android.os.Build

enum class RomFamily {
    XIAOMI,
    VIVO,
    OPPO,
    HUAWEI,
    HONOR,
    SAMSUNG,
    STANDARD,
}

data class BackgroundTip(
    val title: String,
    val subtitle: String,
)

data class WidgetLayoutProfile(
    val extraHeaderDp: Int,
    val extraRowHeightDp: Int,
    val extraWidthMarginDp: Int,
    val honorFontScale: Boolean,
    val explicitNightCheckDrawable: Boolean,
)

object RomCompat {
    private val xiaomiBrands = setOf("xiaomi", "redmi", "poco", "blackshark")
    private val vivoBrands = setOf("vivo", "iqoo")
    private val oppoFamily = setOf("oppo", "oneplus", "realme")

    fun currentRomFamily(): RomFamily = detectRomFamily(Build.MANUFACTURER, Build.BRAND)

    fun detectRomFamily(manufacturer: String?, brand: String?): RomFamily {
        val maker = manufacturer.orEmpty().trim().lowercase()
        val b = brand.orEmpty().trim().lowercase()
        return when {
            maker == "xiaomi" || b in xiaomiBrands -> RomFamily.XIAOMI
            maker == "vivo" || b in vivoBrands -> RomFamily.VIVO
            maker in oppoFamily || b in oppoFamily -> RomFamily.OPPO
            maker == "honor" || b == "honor" -> RomFamily.HONOR
            maker == "huawei" || b == "huawei" -> RomFamily.HUAWEI
            maker == "samsung" || b == "samsung" -> RomFamily.SAMSUNG
            else -> RomFamily.STANDARD
        }
    }

    fun backgroundTipFor(family: RomFamily): BackgroundTip = when (family) {
        RomFamily.XIAOMI -> BackgroundTip(
            title = "澎湃后台运行建议",
            subtitle = "建议在应用设置里开启「自启动」并把省电策略设为「无限制」",
        )
        RomFamily.VIVO -> BackgroundTip(
            title = "OriginOS 后台运行建议",
            subtitle = "建议允许「自启动」并在耗电管理中开启「允许后台高耗电」",
        )
        RomFamily.OPPO -> BackgroundTip(
            title = "ColorOS 后台运行建议",
            subtitle = "建议开启「允许自启动」并在耗电管理中允许「完全后台行为」",
        )
        RomFamily.HONOR -> BackgroundTip(
            title = "MagicOS 后台运行建议",
            subtitle = "建议在「应用启动管理」中关闭自动管理，并开启允许自启动与后台活动",
        )
        RomFamily.HUAWEI -> BackgroundTip(
            title = "后台运行建议",
            subtitle = "建议在「应用启动管理」中关闭自动管理，并开启允许自启动与后台活动",
        )
        RomFamily.SAMSUNG -> BackgroundTip(
            title = "One UI 后台运行建议",
            subtitle = "建议在电池设置中设为「不受限制」，避免系统休眠延迟提醒",
        )
        RomFamily.STANDARD -> BackgroundTip(
            title = "后台运行建议",
            subtitle = "建议将电池用量设为「不受限制」，确保到点提醒与桌面组件准时更新",
        )
    }

    fun widgetLayoutProfileFor(family: RomFamily): WidgetLayoutProfile = when (family) {
        RomFamily.XIAOMI -> WidgetLayoutProfile(
            extraHeaderDp = 0,
            extraRowHeightDp = 0,
            extraWidthMarginDp = 0,
            honorFontScale = false,
            explicitNightCheckDrawable = false,
        )
        else -> WidgetLayoutProfile(
            extraHeaderDp = 6,
            extraRowHeightDp = 2,
            extraWidthMarginDp = 8,
            honorFontScale = true,
            explicitNightCheckDrawable = true,
        )
    }
}
