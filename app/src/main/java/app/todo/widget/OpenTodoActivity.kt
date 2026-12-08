package app.todo.widget

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import app.todo.TodoApp

class OpenTodoActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        val packageName = intent.getStringExtra(EXTRA_PACKAGE)
        if (id >= 0L) (application as TodoApp).store.completeToday(id)
        packageName?.let { packageManager.getLaunchIntentForPackage(it) }?.let { launch ->
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launch)
        }
        finish()
    }

    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_PACKAGE = "package"
    }
}
