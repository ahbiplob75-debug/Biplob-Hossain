package com.example

import android.os.Bundle
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.task.TaskManagerApp
import com.example.ui.task.TaskViewModel
import com.example.ui.theme.CreativeStudioTheme
import java.io.PrintWriter
import java.io.StringWriter

private const val STARTUP_CRASH_PREFS = "startup_crash"
private const val STARTUP_CRASH_TRACE = "trace"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installStartupCrashHandler()
        enableEdgeToEdge()
        setContent {
            CreativeStudioTheme(darkTheme = isSystemInDarkTheme()) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val crashTrace = remember {
                        getSharedPreferences(STARTUP_CRASH_PREFS, Context.MODE_PRIVATE)
                            .getString(STARTUP_CRASH_TRACE, null)
                    }
                    if (crashTrace != null) {
                        val visibleTrace = remember { mutableStateOf(crashTrace) }
                        androidx.compose.foundation.layout.Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
                        ) {
                            Text("অ্যাপটি startup-এ বন্ধ হয়ে গেছে")
                            Text(visibleTrace.value)
                            TextButton(onClick = {
                                getSharedPreferences(STARTUP_CRASH_PREFS, Context.MODE_PRIVATE)
                                    .edit().remove(STARTUP_CRASH_TRACE).apply()
                                visibleTrace.value = ""
                            }) {
                                Text("এরর সাফ করে টাস্ক শুরু করুন")
                            }
                            if (visibleTrace.value.isEmpty()) {
                                val taskViewModel: TaskViewModel = viewModel()
                                TaskManagerApp(taskViewModel)
                            }
                        }
                    } else {
                        val taskViewModel: TaskViewModel = viewModel()
                        TaskManagerApp(taskViewModel)
                    }
                }
            }
        }
    }

    private fun installStartupCrashHandler() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val writer = StringWriter()
                throwable.printStackTrace(PrintWriter(writer))
                getSharedPreferences(STARTUP_CRASH_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(STARTUP_CRASH_TRACE, "Thread: ${thread.name}\n${writer}")
                    .commit()
            } catch (_: Throwable) {
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }
}
