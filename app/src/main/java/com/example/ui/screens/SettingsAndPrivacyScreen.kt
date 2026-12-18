package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.AiProviderDescriptor
import com.example.ai.ProviderHealth
import com.example.data.local.StudioSettings
import com.example.domain.model.StudioLanguage
import com.example.domain.model.ThemePreference
import com.example.localization.LocalizedStrings
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.StudioTopBar

@Composable
fun SettingsAndPrivacyScreen(
    settings: StudioSettings,
    isNetworkOnline: Boolean,
    providers: List<AiProviderDescriptor>,
    onBack: () -> Unit,
    onLanguageChange: (StudioLanguage) -> Unit,
    onThemeChange: (ThemePreference) -> Unit,
    onOfflineOnlyChange: (Boolean) -> Unit,
    onSaveApkToUri: (Uri) -> Unit = {},
    onBuildShareApkIntent: () -> Intent? = { null },
    onShowToast: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val strings = LocalizedStrings.get(settings.uiLanguage)
    val saveApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { destUri ->
        if (destUri != null) {
            onSaveApkToUri(destUri)
        }
    }

    Scaffold(
        topBar = {
            StudioTopBar(
                title = strings.privacyPolicyTitle,
                subtitle = if (isNetworkOnline) "Network Connected" else "Offline",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.InstallMobile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = strings.installMenuTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = strings.installMenuDesc,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { saveApkLauncher.launch("CreativeAIStudio.apk") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_apk_button")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.saveApkBtn)
                            }
                            OutlinedButton(
                                onClick = {
                                    val shareIntent = onBuildShareApkIntent()
                                    if (shareIntent != null) {
                                        context.startActivity(Intent.createChooser(shareIntent, strings.shareApkBtn))
                                    } else {
                                        onShowToast(strings.apkErrorMsg)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_apk_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.shareApkBtn)
                            }
                        }
                    }
                }
            }

            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Interface Language", style = MaterialTheme.typography.titleMedium)
                        LanguageSelectorRow(
                            selectedLanguage = settings.uiLanguage,
                            onSelect = onLanguageChange
                        )
                        Text("Appearance Mode", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemePreference.entries.forEach { pref ->
                                FilterChip(
                                    selected = settings.themePreference == pref,
                                    onClick = { onThemeChange(pref) },
                                    label = { Text(pref.name.lowercase().replaceFirstChar { it.uppercase() }) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Force Offline Creative Engine", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Disable all cloud AI calls and run 100% locally.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.offlineOnlyMode,
                                onCheckedChange = onOfflineOnlyChange,
                                modifier = Modifier.testTag("offline_only_switch")
                            )
                        }
                    }
                }
            }

            item {
                Text(strings.aiQuotaTitle, style = MaterialTheme.typography.titleMedium)
            }

            items(providers, key = { it.id }) { p ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(p.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text(
                                text = when (p.health) {
                                    ProviderHealth.ONLINE_READY -> "READY"
                                    ProviderHealth.OFFLINE_MODE -> "OFFLINE"
                                    ProviderHealth.CONSENT_REQUIRED -> "CONSENT"
                                    ProviderHealth.RATE_LIMITED -> "LIMITED"
                                    ProviderHealth.UNAVAILABLE_LOCAL_ONLY -> "LOCAL ONLY"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(p.capability, style = MaterialTheme.typography.labelSmall)
                        Text(p.quotaSummary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Privacy Policy & Licensing Notice", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "• Local-First Storage: Projects, characters, voice recordings, and exported MP4 files stay private on your device.\n" +
                                "• Least-Privilege Permissions: Photo Picker is used without broad storage permissions; microphone permission is requested only when recording voice.\n" +
                                "• No Subscriptions or Hidden Fees: All offline creative tools, 2D/3D engines, and MP4 export are free.\n" +
                                "• Copyright Safety: ${strings.copyrightNotice}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
