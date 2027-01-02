package com.wtmt.voicechanger

import com.wtmt.voicechanger.util.OemFamily
import com.wtmt.voicechanger.util.OemPermissionGuide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OemPermissionGuideTest {

    @Test
    fun xiaomiFamilyVariantsMatchAndContainSecuritySettingTip() {
        val devices = listOf(
            "Xiaomi" to "Xiaomi",
            "Xiaomi" to "Redmi",
            "xiaomi" to "POCO",
            "BlackShark" to "blackshark"
        )
        devices.forEach { (manufacturer, brand) ->
            val guide = OemPermissionGuide.forDevice(manufacturer, brand)
            assertEquals(OemFamily.XIAOMI, guide.family)
            assertTrue(guide.items.size in 3..4)
            assertTrue(guide.items.any { it.contains("USB 调试（安全设置）") })
            assertTrue(guide.activationFailureTip.contains("USB 调试（安全设置）"))
        }
    }

    @Test
    fun oppoFamilyVariantsMatchAndContainPermissionMonitorTip() {
        val devices = listOf(
            "OPPO" to "OPPO",
            "OnePlus" to "OnePlus",
            "realme" to "realme"
        )
        devices.forEach { (manufacturer, brand) ->
            val guide = OemPermissionGuide.forDevice(manufacturer, brand)
            assertEquals(OemFamily.OPPO, guide.family)
            assertTrue(guide.items.size in 3..4)
            assertTrue(guide.items.any { it.contains("禁止权限监控") })
            assertTrue(guide.activationFailureTip.contains("禁止权限监控"))
        }
    }

    @Test
    fun vivoFamilyVariantsMatchAndContainHighPowerTip() {
        val devices = listOf(
            "vivo" to "vivo",
            "vivo" to "iQOO"
        )
        devices.forEach { (manufacturer, brand) ->
            val guide = OemPermissionGuide.forDevice(manufacturer, brand)
            assertEquals(OemFamily.VIVO, guide.family)
            assertTrue(guide.items.size in 3..4)
            assertTrue(guide.items.any { it.contains("允许后台高耗电") })
            assertTrue(guide.activationFailureTip.contains("允许后台高耗电"))
        }
    }

    @Test
    fun honorFamilyMatchesDirectAndHuaweiBrandFallback() {
        val devices = listOf(
            "HONOR" to "HONOR",
            "HUAWEI" to "HONOR"
        )
        devices.forEach { (manufacturer, brand) ->
            val guide = OemPermissionGuide.forDevice(manufacturer, brand)
            assertEquals(OemFamily.HONOR, guide.family)
            assertTrue(guide.items.size in 3..4)
            assertTrue(guide.items.any { it.contains("仅充电模式下允许 ADB 调试") })
            assertTrue(guide.activationFailureTip.contains("仅充电模式下允许 ADB 调试"))
        }
    }

    @Test
    fun genericDeviceFallbackMatchesUnknownAndNull() {
        listOf("Google" to "Pixel", null to null).forEach { (manufacturer, brand) ->
            val guide = OemPermissionGuide.forDevice(manufacturer, brand)
            assertEquals(OemFamily.GENERIC, guide.family)
            assertTrue(guide.items.size in 3..4)
            assertTrue(guide.activationFailureTip.isNotBlank())
        }
    }

    @Test
    fun appendActivationTipAppendsOnceWithoutDuplicating() {
        val guide = OemPermissionGuide.forDevice("Xiaomi", "Redmi")
        val first = OemPermissionGuide.appendActivationTip("激活失败", guide)
        assertEquals("激活失败\n机型提示：${guide.activationFailureTip}", first)
        val second = OemPermissionGuide.appendActivationTip(first, guide)
        assertEquals(first, second)
    }
}
