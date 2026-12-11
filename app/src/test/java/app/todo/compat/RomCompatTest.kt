package app.todo.compat

import app.todo.model.WidgetFit
import app.todo.model.widgetFitRows
import app.todo.model.widgetTitleMaxWidthDp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RomCompatTest {
    @Test
    fun detectsKnownOemFamiliesAndDefaultsToStandard() {
        assertEquals(RomFamily.XIAOMI, RomCompat.detectRomFamily("Xiaomi", "Xiaomi"))
        assertEquals(RomFamily.XIAOMI, RomCompat.detectRomFamily("Xiaomi", "Redmi"))
        assertEquals(RomFamily.XIAOMI, RomCompat.detectRomFamily("Xiaomi", "POCO"))
        assertEquals(RomFamily.XIAOMI, RomCompat.detectRomFamily("QUALCOMM", "blackshark"))
        assertEquals(RomFamily.VIVO, RomCompat.detectRomFamily("vivo", "vivo"))
        assertEquals(RomFamily.VIVO, RomCompat.detectRomFamily("vivo", "iQOO"))
        assertEquals(RomFamily.OPPO, RomCompat.detectRomFamily("OPPO", "OPPO"))
        assertEquals(RomFamily.OPPO, RomCompat.detectRomFamily("OnePlus", "OnePlus"))
        assertEquals(RomFamily.OPPO, RomCompat.detectRomFamily("realme", "realme"))
        assertEquals(RomFamily.HONOR, RomCompat.detectRomFamily("HONOR", "HONOR"))
        assertEquals(RomFamily.HONOR, RomCompat.detectRomFamily("Huawei", "HONOR"))
        assertEquals(RomFamily.HUAWEI, RomCompat.detectRomFamily("HUAWEI", "HUAWEI"))
        assertEquals(RomFamily.SAMSUNG, RomCompat.detectRomFamily("samsung", "samsung"))
        assertEquals(RomFamily.STANDARD, RomCompat.detectRomFamily("Google", "Pixel"))
        assertEquals(RomFamily.STANDARD, RomCompat.detectRomFamily(null, ""))
    }

    @Test
    fun xiaomiBaselineCopyAndWidgetProfileRemainFrozen() {
        val tip = RomCompat.backgroundTipFor(RomFamily.XIAOMI)
        assertEquals("澎湃后台运行建议", tip.title)
        assertEquals("建议在应用设置里开启「自启动」并把省电策略设为「无限制」", tip.subtitle)

        val profile = RomCompat.widgetLayoutProfileFor(RomFamily.XIAOMI)
        assertEquals(
            WidgetLayoutProfile(
                extraHeaderDp = 0,
                extraRowHeightDp = 0,
                extraWidthMarginDp = 0,
                honorFontScale = false,
                explicitNightCheckDrawable = false,
            ),
            profile,
        )
    }

    @Test
    fun nonXiaomiFamiliesProvideActionableTipsAndConservativeWidgetProfiles() {
        val nonXiaomi = RomFamily.entries.filter { it != RomFamily.XIAOMI }
        for (family in nonXiaomi) {
            val tip = RomCompat.backgroundTipFor(family)
            assertTrue("blank title for $family", tip.title.isNotBlank())
            assertTrue("blank subtitle for $family", tip.subtitle.isNotBlank())

            val profile = RomCompat.widgetLayoutProfileFor(family)
            assertTrue("extraHeaderDp should be > 0 for $family", profile.extraHeaderDp > 0)
            assertTrue("extraRowHeightDp should be > 0 for $family", profile.extraRowHeightDp > 0)
            assertTrue("extraWidthMarginDp should be > 0 for $family", profile.extraWidthMarginDp > 0)
            assertTrue("honorFontScale should be true for $family", profile.honorFontScale)
            assertTrue("explicitNightCheckDrawable should be true for $family", profile.explicitNightCheckDrawable)
        }
    }

    @Test
    fun widgetGeometryIsUnchangedOnXiaomiAndMoreConservativeOnOtherOems() {
        val xiaomi = RomCompat.widgetLayoutProfileFor(RomFamily.XIAOMI)
        val vivo = RomCompat.widgetLayoutProfileFor(RomFamily.VIVO)

        val xiaomiRows = List(5) { 34 + xiaomi.extraRowHeightDp }
        val vivoRows = List(5) { 34 + vivo.extraRowHeightDp }

        val xiaomiFit = widgetFitRows(165, xiaomiRows, hasTabs = true, extraHeaderDp = xiaomi.extraHeaderDp)
        assertEquals(WidgetFit(3, 2, false), xiaomiFit)

        val vivoFit = widgetFitRows(165, vivoRows, hasTabs = true, extraHeaderDp = vivo.extraHeaderDp)
        assertTrue(vivoFit.shown <= xiaomiFit.shown)
        assertFalse(vivoFit.shown > xiaomiFit.shown)

        val xiaomiTitleWidth = widgetTitleMaxWidthDp(
            widgetWidthDp = 232,
            hasMascotPad = true,
            badgeText = "12:30",
            extraWidthMarginDp = xiaomi.extraWidthMarginDp,
            fontScale = 1f,
        )
        assertEquals(72, xiaomiTitleWidth)

        val vivoTitleWidth = widgetTitleMaxWidthDp(
            widgetWidthDp = 232,
            hasMascotPad = true,
            badgeText = "12:30",
            extraWidthMarginDp = vivo.extraWidthMarginDp,
            fontScale = 1.2f,
        )
        assertTrue(vivoTitleWidth <= xiaomiTitleWidth)
    }
}
