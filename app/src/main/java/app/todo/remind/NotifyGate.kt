package app.todo.remind

import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import app.todo.compat.BackgroundTip
import app.todo.compat.RomCompat
import app.todo.compat.RomFamily

data class NotifyStatus(
    val missingNotification: Boolean,
    val missingExactAlarm: Boolean,
    val backgroundTip: BackgroundTip?,
) {
    val needsAttention: Boolean
        get() = missingNotification || missingExactAlarm || backgroundTip != null
}

object NotifyGate {
    private const val PREFS = "notify_gate"
    private const val KEY_DISMISSED = "prompt_dismissed"
    private const val KEY_BG_REVIEWED = "bg_reviewed"

    fun status(context: Context): NotifyStatus {
        val missingNotification = Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        val missingExactAlarm = Build.VERSION.SDK_INT >= 31 &&
            !context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val batteryUnrestricted = context.getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(context.packageName) == true
        val needsBgTip = !batteryUnrestricted && !prefs.getBoolean(KEY_BG_REVIEWED, false)
        val backgroundTip = if (needsBgTip) RomCompat.backgroundTipFor(RomCompat.currentRomFamily()) else null
        return NotifyStatus(
            missingNotification = missingNotification,
            missingExactAlarm = missingExactAlarm,
            backgroundTip = backgroundTip,
        )
    }

    fun shouldAutoPrompt(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DISMISSED, false)) return false
        return status(context).needsAttention
    }

    fun dismissPrompt(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DISMISSED, true)
            .apply()
    }

    fun markBackgroundReviewed(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_BG_REVIEWED, true)
            .apply()
    }

    fun openExactAlarmSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return false
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        return startSafely(context, intent) || openAppSettings(context)
    }

    fun openBackgroundSettings(context: Context): Boolean {
        markBackgroundReviewed(context)
        val family = RomCompat.currentRomFamily()
        if (family == RomFamily.XIAOMI) {
            val candidates = listOf(
                componentIntent(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity",
                ),
                Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                    putExtra("extra_pkgname", context.packageName)
                },
            )
            for (candidate in candidates) {
                if (startSafely(context, candidate)) return true
            }
            return openAppSettings(context)
        }
        val candidates = when (family) {
            RomFamily.VIVO -> listOf(
                componentIntent("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
                componentIntent("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                componentIntent("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
                componentIntent("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.PurviewTabActivity"),
            )
            RomFamily.OPPO -> listOf(
                componentIntent("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                componentIntent("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
                componentIntent("com.oplus.battery", "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity"),
                componentIntent("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
                componentIntent("com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"),
            )
            RomFamily.HONOR -> listOf(
                componentIntent("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                componentIntent("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                componentIntent("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
            )
            RomFamily.HUAWEI -> listOf(
                componentIntent("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                componentIntent("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
                componentIntent("com.huawei.systemmanager", "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity"),
            )
            RomFamily.SAMSUNG -> listOf(
                componentIntent("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"),
                componentIntent("com.samsung.android.sm_cn", "com.samsung.android.sm.ui.battery.BatteryActivity"),
            )
            RomFamily.STANDARD, RomFamily.XIAOMI -> emptyList()
        }
        for (candidate in candidates) {
            if (startSafely(context, candidate)) return true
        }
        return openBatteryOptimizationSettings(context) || openAppSettings(context)
    }

    fun openAppSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        return startSafely(context, intent)
    }

    fun isXiaomi(): Boolean = RomCompat.currentRomFamily() == RomFamily.XIAOMI

    private fun openBatteryOptimizationSettings(context: Context): Boolean =
        startSafely(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))

    private fun componentIntent(pkg: String, cls: String): Intent =
        Intent().setComponent(ComponentName(pkg, cls))

    private fun startSafely(context: Context, intent: Intent): Boolean {
        if (context !is android.app.Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val resolved = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?: return false
        if (!resolved.activityInfo.exported) return false
        return runCatching { context.startActivity(intent) }.isSuccess
    }
}
