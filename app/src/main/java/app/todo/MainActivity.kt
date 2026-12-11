package app.todo

import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.viewModels
import app.todo.remind.NotifyGate
import app.todo.ui.TodoRoot
import app.todo.ui.TodoViewModel

class MainActivity : ComponentActivity() {
    private val model: TodoViewModel by viewModels()
    private var lastNightModeMask: Int = -1
    private val askNotification = registerForActivityResult(RequestPermission()) {
        model.refreshNotifyStatus(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        lastNightModeMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        model.onNeedsNotify = { model.checkNotifyOnAction(this) }
        model.onRequestNotificationPermission = {
            if (Build.VERSION.SDK_INT >= 33) {
                askNotification.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        model.onOpenExactAlarmSettings = { NotifyGate.openExactAlarmSettings(this) }
        model.onOpenBackgroundSettings = { NotifyGate.openBackgroundSettings(this) }
        if (savedInstanceState == null) {
            consumeShare(intent)
            consumeToday(intent)
            consumeCycle(intent)
            consumeOpenTodo(intent)
            consumeFocusInput(intent)
        }
        setContent {
            TodoRoot(model)
        }
    }

    override fun onStart() {
        super.onStart()
        val nightMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (nightMask != lastNightModeMask) {
            lastNightModeMask = nightMask
            (application as TodoApp).refreshWidgets()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val nightMask = newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (nightMask != lastNightModeMask) {
            lastNightModeMask = nightMask
            (application as TodoApp).refreshWidgets()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeShare(intent)
        consumeToday(intent)
        consumeCycle(intent)
        consumeOpenTodo(intent)
        consumeFocusInput(intent)
    }

    override fun onResume() {
        super.onResume()
        val app = application as TodoApp
        app.store.refreshIfTickChanged()
        model.refreshNotifyStatus(this)
    }

    override fun onDestroy() {
        if (isFinishing) {
            model.onNeedsNotify = null
            model.onRequestNotificationPermission = null
            model.onOpenExactAlarmSettings = null
            model.onOpenBackgroundSettings = null
        }
        super.onDestroy()
    }

    private fun consumeShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
            ?: return
        model.importShared(text)
        intent.action = Intent.ACTION_MAIN
        intent.removeExtra(Intent.EXTRA_TEXT)
        setIntent(intent)
    }

    private fun consumeToday(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_TODAY, false) != true) return
        model.showToday()
        intent.removeExtra(EXTRA_OPEN_TODAY)
        setIntent(intent)
    }

    private fun consumeCycle(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_CYCLE, false) != true) return
        model.openCycle()
        intent.removeExtra(EXTRA_OPEN_CYCLE)
        setIntent(intent)
    }

    private fun consumeOpenTodo(intent: Intent?) {
        val id = intent?.getLongExtra(EXTRA_OPEN_TODO_ID, -1L) ?: -1L
        if (id < 0L) return
        model.openDetailFromNotification(id)
        intent?.removeExtra(EXTRA_OPEN_TODO_ID)
        setIntent(intent)
    }

    private fun consumeFocusInput(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_FOCUS_INPUT, false) != true) return
        model.openQuickInput()
        intent.removeExtra(EXTRA_FOCUS_INPUT)
        setIntent(intent)
    }

    companion object {
        const val EXTRA_OPEN_TODAY = "open_today"
        const val EXTRA_OPEN_CYCLE = "open_cycle"
        const val EXTRA_OPEN_TODO_ID = "open_todo_id"
        const val EXTRA_FOCUS_INPUT = "focus_input"
    }
}
