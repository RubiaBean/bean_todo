package app.todo.widget

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import app.todo.MainActivity
import app.todo.TodoApp

class OpenTodoActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        val packageName = intent.getStringExtra(EXTRA_PACKAGE)
        if (id >= 0L) (application as TodoApp).store.completeToday(id)
        val launch = packageName?.let { packageManager.getLaunchIntentForPackage(it) }?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = launch != null &&
            launch.resolveActivity(packageManager) != null &&
            runCatching { startActivity(launch) }.isSuccess
        if (!launched && id >= 0L && packageName != null) {
            val fallback = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_TODO_ID, id)
            }
            runCatching { startActivity(fallback) }
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_PACKAGE = "package"
    }
}
