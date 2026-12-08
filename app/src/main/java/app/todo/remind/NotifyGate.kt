package app.todo.remind

import android.app.Activity
import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher

object NotifyGate {
    fun advance(activity: ComponentActivity, askNotification: ActivityResultLauncher<String>) {
        val prefs = activity.getSharedPreferences("notify_gate", Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 &&
            activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED &&
            !prefs.getBoolean("asked_notif", false)
        ) {
            prefs.edit().putBoolean("asked_notif", true).apply()
            askNotification.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        if (Build.VERSION.SDK_INT >= 31) {
            val manager = activity.getSystemService(AlarmManager::class.java)
            if (!manager.canScheduleExactAlarms() && !prefs.getBoolean("asked_exact", false)) {
                prefs.edit().putBoolean("asked_exact", true).apply()
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:${activity.packageName}")
                }
                runCatching { activity.startActivity(intent) }
                return
            }
        }
        if (isXiaomi() && !prefs.getBoolean("asked_autostart", false)) {
            prefs.edit().putBoolean("asked_autostart", true).apply()
            openAutostart(activity)
        }
    }

    fun isXiaomi(): Boolean {
        val maker = Build.MANUFACTURER.orEmpty().lowercase()
        val brand = Build.BRAND.orEmpty().lowercase()
        return maker == "xiaomi" || brand == "xiaomi" || brand == "redmi" || brand == "poco"
    }

    private fun openAutostart(activity: Activity) {
        val intent = Intent().setComponent(
            ComponentName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity",
            ),
        )
        val resolved = activity.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        if (resolved == null) {
            runCatching { activity.startActivity(intent) }
            return
        }
        runCatching { activity.startActivity(intent) }
    }
}
