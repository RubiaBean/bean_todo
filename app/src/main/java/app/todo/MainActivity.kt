package app.todo

import android.content.Intent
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
    private val askNotification = registerForActivityResult(RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        model.onNeedsNotify = { NotifyGate.advance(this, askNotification) }
        consumeShare(intent)
        consumeToday(intent)
        consumeCycle(intent)
        setContent {
            TodoRoot(model)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeShare(intent)
        consumeToday(intent)
        consumeCycle(intent)
    }

    override fun onResume() {
        super.onResume()
        val app = application as TodoApp
        app.store.refresh()
        if (app.store.hasTimed() || app.cycle.periods.value.isNotEmpty()) {
            NotifyGate.advance(this, askNotification)
        }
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

    companion object {
        const val EXTRA_OPEN_TODAY = "open_today"
        const val EXTRA_OPEN_CYCLE = "open_cycle"
    }
}
