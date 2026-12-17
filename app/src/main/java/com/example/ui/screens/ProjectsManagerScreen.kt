package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.ReusableAssetEntity
import com.example.domain.model.VideoProject
import com.example.ui.components.StudioTopBar
import java.text.DateFormat
import java.util.Date

@Composable
fun ProjectsManagerScreen(
    projects: List<VideoProject>,
    activeProject: VideoProject?,
    reusableAssets: List<ReusableAssetEntity>,
    onBack: (() -> Unit)? = null,
    onOpenProject: (VideoProject) -> Unit,
    onRenameActiveProject: (String) -> Unit,
    onDuplicateProject: (VideoProject) -> Unit,
    onDeleteProject: (String) -> Unit,
    onExportProjectJson: () -> String?
) {
    val context = LocalContext.current
    var renamingProject by remember { mutableStateOf<VideoProject?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deletingProject by remember { mutableStateOf<VideoProject?>(null) }

    Scaffold(
        topBar = {
            StudioTopBar(
                title = "My Projects & Library",
                subtitle = "Autosave Active • Local Drafts (${projects.size})",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(projects, key = { it.id }) { proj ->
                val isActive = proj.id == activeProject?.id
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isActive) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenProject(proj) }
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(proj.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${proj.studioMode.label} • ${proj.language.nativeLabel} • ${proj.clips.size} clips",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Autosaved ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(proj.updatedAt))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row {
                                IconButton(
                                    onClick = {
                                        onOpenProject(proj)
                                        renamingProject = proj
                                        renameText = proj.name
                                    }
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Rename project")
                                }
                                IconButton(onClick = { onDuplicateProject(proj) }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate project")
                                }
                                IconButton(
                                    onClick = { deletingProject = proj },
                                    enabled = projects.size > 1
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete project")
                                }
                            }
                        }
                        if (isActive) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        val json = onExportProjectJson() ?: return@TextButton
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/json"
                                            putExtra(Intent.EXTRA_TEXT, json)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Share Project JSON"))
                                    }
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Export Project Draft")
                                }
                            }
                        }
                    }
                }
            }

            if (reusableAssets.isNotEmpty()) {
                item {
                    Text("Saved Reusable Assets (${reusableAssets.size})", style = MaterialTheme.typography.titleMedium)
                }
                items(reusableAssets.take(10), key = { it.id }) { asset ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(asset.name, style = MaterialTheme.typography.bodyLarge)
                            Text(asset.assetType, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }

    renamingProject?.let {
        AlertDialog(
            onDismissRequest = { renamingProject = null },
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("New Project Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameActiveProject(renameText)
                        renamingProject = null
                    },
                    modifier = Modifier.testTag("confirm_rename_button")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingProject = null }) { Text("Cancel") }
            }
        )
    }

    deletingProject?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingProject = null },
            title = { Text("Delete Project?") },
            text = {
                Text("Are you sure you want to permanently delete '${target.name}'? Your reusable character library will be kept.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProject(target.id)
                        deletingProject = null
                    },
                    modifier = Modifier.testTag("confirm_delete_project_button")
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletingProject = null }) { Text("Keep Project") }
            }
        )
    }
}
