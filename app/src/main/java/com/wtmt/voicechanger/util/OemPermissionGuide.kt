package com.wtmt.voicechanger.util

import android.os.Build

enum class OemFamily {
    XIAOMI,
    OPPO,
    VIVO,
    HONOR,
    GENERIC
}

data class OemPermissionChecklist(
    val family: OemFamily,
    val displayName: String,
    val checklistTitle: String,
    val items: List<String>,
    val activationFailureTip: String
)

object OemPermissionGuide {

    fun forDevice(manufacturer: String?, brand: String? = null): OemPermissionChecklist {
        val m = manufacturer?.lowercase().orEmpty()
        val b = brand?.lowercase().orEmpty()
        fun matches(vararg keywords: String): Boolean =
            keywords.any { k -> m.contains(k) || b.contains(k) }

        return when {
            // Check Honor before Huawei/other brands since older devices report manufacturer=HUAWEI, brand=HONOR
            matches("honor") -> OemPermissionChecklist(
                family = OemFamily.HONOR,
                displayName = "荣耀 / MagicOS",
                checklistTitle = "荣耀 / MagicOS 权限必做项",
                items = listOf(
                    "在「开发者选项」中开启「仅充电模式下允许 ADB 调试」（防止息屏或切网后授权失效）",
                    "在「应用启动管理」中关闭本工具的「自动管理」，改为手动允许自启动与后台活动",
                    "在「电池优化」中将本工具与 Shizuku 设为「不允许」优化",
                    "保持系统「无线调试」总开关开启，切流量时直接断开 Wi-Fi 即可"
                ),
                activationFailureTip = "荣耀设备请先在「开发者选项」开启「仅充电模式下允许 ADB 调试」，并在应用启动管理中改为手动允许自启动与后台活动。"
            )

            matches("xiaomi", "redmi", "poco", "blackshark") -> OemPermissionChecklist(
                family = OemFamily.XIAOMI,
                displayName = "小米 / HyperOS",
                checklistTitle = "小米 / HyperOS 权限必做项",
                items = listOf(
                    "在「开发者选项」中开启「USB 调试（安全设置）」（未开启会导致无线调试配对或激活被拦截）",
                    "在「应用设置 → 应用管理 → 本工具」中开启「自启动」",
                    "在「省电策略」中将本工具与 Shizuku 设为「无限制」（加入电池白名单）",
                    "保持系统「无线调试」总开关开启，切流量时直接断开 Wi-Fi 即可，勿手动关闭总开关"
                ),
                activationFailureTip = "小米 / HyperOS 设备请先在「开发者选项」开启「USB 调试（安全设置）」，并将本工具设为自启动与电池无限制。"
            )

            matches("oppo", "oneplus", "realme") -> OemPermissionChecklist(
                family = OemFamily.OPPO,
                displayName = "OPPO / 一加 / 真我",
                checklistTitle = "OPPO / ColorOS 权限必做项",
                items = listOf(
                    "在「开发者选项」底部开启「禁止权限监控」（未开启会阻断 ADB 与 Shizuku 授权）",
                    "在「应用管理 → 耗电管理」中允许本工具「自启动」与「完全后台行为」",
                    "关闭电池优化，并在多任务界面锁定本工具避免后台守护被清理",
                    "保持系统「无线调试」总开关开启，切流量时直接断开 Wi-Fi 即可"
                ),
                activationFailureTip = "OPPO / 一加 / 真我设备请先在「开发者选项」开启「禁止权限监控」，并允许本工具自启动与完全后台运行。"
            )

            matches("vivo", "iqoo") -> OemPermissionChecklist(
                family = OemFamily.VIVO,
                displayName = "vivo / iQOO",
                checklistTitle = "vivo / OriginOS 权限必做项",
                items = listOf(
                    "在「开发者选项」中开启「USB 调试」与安全调试授权，并确认已打开「无线调试」",
                    "在「i 管家 → 应用管理 → 权限管理」中允许本工具「自启动」与「后台弹出界面」",
                    "在「电池 → 后台耗电管理」中将本工具与 Shizuku 设为「允许后台高耗电」",
                    "保持系统「无线调试」总开关开启，避免切网时被系统连带停止守护进程"
                ),
                activationFailureTip = "vivo / iQOO 设备请检查开发者选项安全调试开关，并在电池设置中为本工具开启「允许后台高耗电」与自启动。"
            )

            else -> OemPermissionChecklist(
                family = OemFamily.GENERIC,
                displayName = "当前设备",
                checklistTitle = "系统权限必做项",
                items = listOf(
                    "在「开发者选项」中确认已开启「USB 调试」与「无线调试」，并连接稳定 Wi-Fi",
                    "在系统「电池优化」中将本工具与 Shizuku 设为「不优化 / 无限制」",
                    "保持系统「无线调试」总开关开启，切移动数据时直接断开 Wi-Fi 即可"
                ),
                activationFailureTip = "请确认开发者选项中的「USB 调试」与「无线调试」均已开启，并将本工具加入电池白名单。"
            )
        }
    }

    fun forCurrentDevice(): OemPermissionChecklist = forDevice(Build.MANUFACTURER, Build.BRAND)

    fun appendActivationTip(
        baseMessage: String,
        checklist: OemPermissionChecklist = forCurrentDevice()
    ): String {
        if (baseMessage.contains(checklist.activationFailureTip)) {
            return baseMessage
        }
        return "$baseMessage\n机型提示：${checklist.activationFailureTip}"
    }
}
