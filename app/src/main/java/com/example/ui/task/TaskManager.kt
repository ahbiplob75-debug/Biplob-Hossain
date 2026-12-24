package com.example.ui.task

import android.app.Application
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class TaskItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val category: String,
    val due: String,
    val priority: String,
    val completed: Boolean = false
)

class TaskViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("task_manager", Application.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val _tasks = MutableStateFlow(loadTasks())
    val tasks: StateFlow<List<TaskItem>> = _tasks.asStateFlow()

    private fun loadTasks(): List<TaskItem> {
        val raw = prefs.getString("tasks", null) ?: return defaultTasks()
        return try {
            json.decodeFromString<List<TaskItem>>(raw)
        } catch (_: Exception) {
            defaultTasks()
        }
    }

    private fun defaultTasks() = listOf(
        TaskItem(title = "প্রজেক্ট রিভিউ করুন", category = "কাজ", due = "আজ, ১০:৩০", priority = "উচ্চ"),
        TaskItem(title = "ইংরেজি পড়া", category = "শিক্ষা", due = "আজ, ১৬:০০", priority = "মাঝারি"),
        TaskItem(title = "দৈনিক ব্যায়াম", category = "স্বাস্থ্য", due = "আজ, ১৯:০০", priority = "কম"),
        TaskItem(title = "সাপ্তাহিক পরিকল্পনা", category = "ব্যক্তিগত", due = "কাল", priority = "মাঝারি", completed = true)
    )

    private fun persist() {
        prefs.edit().putString("tasks", json.encodeToString(_tasks.value)).apply()
    }

    fun addTask(title: String, category: String, due: String, priority: String) {
        if (title.isBlank()) return
        _tasks.value = listOf(
            TaskItem(title = title.trim(), category = category, due = due.ifBlank { "আজ" }, priority = priority)
        ) + _tasks.value
        persist()
    }

    fun toggleTask(id: String) {
        _tasks.value = _tasks.value.map {
            if (it.id == id) it.copy(completed = !it.completed) else it
        }
        persist()
    }

    fun deleteTask(id: String) {
        viewModelScope.launch {
            _tasks.value = _tasks.value.filterNot { it.id == id }
            persist()
        }
    }
}

private enum class TaskTab(val label: String) {
    TODAY("আজ"),
    TASKS("টাস্ক"),
    STATS("পরিসংখ্যান")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskManagerApp(viewModel: TaskViewModel = viewModel()) {
    val tasks by viewModel.tasks.collectAsState()
    var selectedTab by remember { mutableStateOf(TaskTab.TODAY) }
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(Icons.Default.Add, contentDescription = "নতুন টাস্ক")
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == TaskTab.TODAY,
                    onClick = { selectedTab = TaskTab.TODAY },
                    icon = { Icon(Icons.Default.Today, contentDescription = null) },
                    label = { Text(TaskTab.TODAY.label) }
                )
                NavigationBarItem(
                    selected = selectedTab == TaskTab.TASKS,
                    onClick = { selectedTab = TaskTab.TASKS },
                    icon = { Icon(Icons.Default.ListAlt, contentDescription = null) },
                    label = { Text(TaskTab.TASKS.label) }
                )
                NavigationBarItem(
                    selected = selectedTab == TaskTab.STATS,
                    onClick = { selectedTab = TaskTab.STATS },
                    icon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                    label = { Text(TaskTab.STATS.label) }
                )
            }
        }
    ) { padding ->
        when (selectedTab) {
            TaskTab.TODAY -> TodayScreen(tasks, viewModel, padding)
            TaskTab.TASKS -> AllTasksScreen(tasks, viewModel, padding)
            TaskTab.STATS -> StatsScreen(tasks, padding)
        }
    }

    if (showAddDialog) {
        AddTaskDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { title, category, due, priority ->
                viewModel.addTask(title, category, due, priority)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun TodayScreen(tasks: List<TaskItem>, viewModel: TaskViewModel, padding: PaddingValues) {
    val completed = tasks.count { it.completed }
    val progress = if (tasks.isEmpty()) 0f else completed.toFloat() / tasks.size
    var selectedCategory by remember { mutableStateOf("সব") }
    val visibleTasks = if (selectedCategory == "সব") {
        tasks
    } else {
        tasks.filter { it.category == selectedCategory }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text("শুভ সকাল!", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "আজকের পরিকল্পনা",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("দৈনিক অগ্রগতি", fontWeight = FontWeight.Bold)
                        Text("${(progress * 100).toInt()}%", fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = progress,
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("$completedটি সম্পন্ন · ${tasks.size - completed}টি বাকি")
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("সব", "কাজ", "শিক্ষা", "ব্যক্তিগত").forEachIndexed { index, label ->
                    FilterChip(
                        selected = selectedCategory == label,
                        onClick = { selectedCategory = label },
                        label = { Text(label) }
                    )
                }
            }
        }
        item { Text("আজকের টাস্ক", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        items(visibleTasks, key = { it.id }) { task ->
            TaskCard(task = task, onToggle = { viewModel.toggleTask(task.id) }, onDelete = { viewModel.deleteTask(task.id) })
        }
    }
}

@Composable
private fun AllTasksScreen(tasks: List<TaskItem>, viewModel: TaskViewModel, padding: PaddingValues) {
    var filter by remember { mutableStateOf("সব") }
    val visible = when (filter) {
        "বাকি" -> tasks.filter { !it.completed }
        "সম্পন্ন" -> tasks.filter { it.completed }
        else -> tasks
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("সব টাস্ক", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("সব", "বাকি", "সম্পন্ন").forEach { label ->
                    FilterChip(selected = filter == label, onClick = { filter = label }, label = { Text(label) })
                }
            }
        }
        items(visible, key = { it.id }) { task ->
            TaskCard(task = task, onToggle = { viewModel.toggleTask(task.id) }, onDelete = { viewModel.deleteTask(task.id) })
        }
    }
}

@Composable
private fun StatsScreen(tasks: List<TaskItem>, padding: PaddingValues) {
    val completed = tasks.count { it.completed }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("পরিসংখ্যান", style = MaterialTheme.typography.headlineSmall) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(Modifier.weight(1f), "মোট", tasks.size.toString())
                StatCard(Modifier.weight(1f), "সম্পন্ন", completed.toString())
                StatCard(Modifier.weight(1f), "বাকি", (tasks.size - completed).toString())
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("বিভাগ অনুযায়ী", fontWeight = FontWeight.Bold)
                    tasks.groupingBy { it.category }.eachCount().forEach { (category, count) ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(category)
                            Text("$countটি")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(modifier: Modifier, label: String, value: String) {
    Card(modifier = modifier) {
        Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(label)
        }
    }
}

@Composable
private fun TaskCard(task: TaskItem, onToggle: () -> Unit, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        colors = CardDefaults.cardColors(
            containerColor = if (task.completed) MaterialTheme.colorScheme.surfaceVariant
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = task.completed, onCheckedChange = { onToggle() })
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    task.title,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = if (task.completed) TextDecoration.LineThrough else null,
                    color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(onClick = {}, label = { Text(task.category) })
                    Text(task.due, modifier = Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.bodySmall)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "মুছুন")
            }
        }
    }
}

@Composable
private fun AddTaskDialog(onDismiss: () -> Unit, onAdd: (String, String, String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("কাজ") }
    var due by remember { mutableStateOf("আজ") }
    var priority by remember { mutableStateOf("মাঝারি") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("নতুন টাস্ক") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("টাস্কের নাম") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = due,
                    onValueChange = { due = it },
                    label = { Text("সময়") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("কাজ", "শিক্ষা", "ব্যক্তিগত").forEach { item ->
                        FilterChip(selected = category == item, onClick = { category = item }, label = { Text(item) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("উচ্চ", "মাঝারি", "কম").forEach { item ->
                        FilterChip(selected = priority == item, onClick = { priority = item }, label = { Text(item) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(title, category, due, priority) }, enabled = title.isNotBlank()) {
                Text("যোগ করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        }
    )
}
