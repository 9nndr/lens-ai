package com.lensai.app.ui.screens

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lensai.app.AppViewModel
import com.lensai.app.BuildConfig
import com.lensai.app.R
import com.lensai.app.settings.Prefs
import com.lensai.app.settings.Secrets
import com.lensai.app.ui.navigation.Screen
import com.lensai.app.ui.components.SectionHeader
import com.lensai.app.ui.components.SurfaceCard
import com.lensai.app.ui.components.ToolChip

@Composable
fun SettingsScreen(vm: AppViewModel, onChooseFolder: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    var language by remember { mutableStateOf(Prefs.language(context)) }
    var theme by remember { mutableStateOf(Prefs.themeMode(context)) }
    var quality by remember { mutableStateOf(Prefs.exportQuality(context)) }
    var compress by remember { mutableStateOf(Prefs.compress(context)) }
    var aiMode by remember { mutableStateOf(Prefs.aiMode(context)) }
    var workerUrl by remember { mutableStateOf(Prefs.workerUrl(context)) }
    var workerToken by remember { mutableStateOf(Prefs.workerToken(context)) }
    var keyInput by remember { mutableStateOf("") }
    var keyHint by remember { mutableStateOf(Secrets.maskedHint(context, Secrets.OPENAI_KEY)) }
    var folder by remember { mutableStateOf(Prefs.saveFolder(context)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.back() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back), tint = MaterialTheme.colorScheme.onBackground)
            }
            Text(stringResource(R.string.settings), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        }

        SectionHeader(stringResource(R.string.language))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolChip(stringResource(R.string.theme_system), language == "system") {
                language = "system"; vm.setLanguage("system"); activity?.recreate()
            }
            ToolChip("العربية", language == "ar") {
                language = "ar"; vm.setLanguage("ar"); activity?.recreate()
            }
            ToolChip("English", language == "en") {
                language = "en"; vm.setLanguage("en"); activity?.recreate()
            }
        }

        Spacer(Modifier.height(14.dp))
        SectionHeader(stringResource(R.string.theme))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolChip(stringResource(R.string.theme_dark), theme == "dark") {
                theme = "dark"; vm.setTheme("dark"); activity?.recreate()
            }
            ToolChip(stringResource(R.string.theme_light), theme == "light") {
                theme = "light"; vm.setTheme("light"); activity?.recreate()
            }
            ToolChip(stringResource(R.string.theme_system), theme == "system") {
                theme = "system"; vm.setTheme("system"); activity?.recreate()
            }
        }

        Spacer(Modifier.height(14.dp))
        SectionHeader(stringResource(R.string.export_quality))
        SurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.export_quality), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.weight(1f))
                    Text("$quality", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = quality.toFloat(),
                    onValueChange = { quality = it.toInt() },
                    valueRange = 50f..100f,
                    onValueChangeFinished = { vm.setQuality(quality) },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.compression), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.weight(1f))
                    Switch(checked = compress, onCheckedChange = { compress = it; vm.setCompress(it) })
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (folder.isBlank()) stringResource(R.string.choose_folder) else folder,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onChooseFolder) { Text(stringResource(R.string.choose_folder)) }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        SectionHeader(stringResource(R.string.ai_enhance))
        SurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToolChip(stringResource(R.string.ai_mode_direct), aiMode == "direct") {
                        aiMode = "direct"; vm.setAiMode("direct")
                    }
                    ToolChip(stringResource(R.string.ai_mode_worker), aiMode == "worker") {
                        aiMode = "worker"; vm.setAiMode("worker")
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (aiMode == "worker") {
                    OutlinedTextField(
                        value = workerUrl,
                        onValueChange = { workerUrl = it; vm.setWorkerUrl(it) },
                        label = { Text(stringResource(R.string.worker_url)) },
                        placeholder = { Text(stringResource(R.string.worker_url_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = workerToken,
                        onValueChange = { workerToken = it; vm.setWorkerToken(it) },
                        label = { Text("Worker token") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                } else {
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        label = { Text(stringResource(R.string.openai_key)) },
                        placeholder = { Text(stringResource(R.string.openai_key_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = {
                                vm.saveOpenAiKey(keyInput)
                                keyInput = ""
                                keyHint = Secrets.maskedHint(context, Secrets.OPENAI_KEY)
                            },
                            enabled = keyInput.isNotBlank(),
                        ) { Text(stringResource(R.string.save)) }
                        Spacer(Modifier.width(8.dp))
                        if (keyHint != null) {
                            Text(
                                text = keyHint ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = {
                                vm.clearOpenAiKey()
                                keyHint = null
                            }) { Text(stringResource(R.string.openai_key_clear), color = MaterialTheme.colorScheme.error) }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.ai_identity_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        SectionHeader(stringResource(R.string.history_title))
        SurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.history_clear), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.clearHistory() }) { Text(stringResource(R.string.history_delete), color = MaterialTheme.colorScheme.error) }
            }
        }

        Spacer(Modifier.height(14.dp))
        SectionHeader(stringResource(R.string.about))
        SurfaceCard(modifier = Modifier.fillMaxWidth(), onClick = { vm.go(Screen.About) }) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.about), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(8.dp))
        SurfaceCard(modifier = Modifier.fillMaxWidth(), onClick = { vm.go(Screen.Privacy) }) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.privacy), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp, bottom = 24.dp),
        )
    }
}

@Composable
fun TextPageScreen(title: String, body: String, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back), tint = MaterialTheme.colorScheme.onBackground)
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        }
        Spacer(Modifier.height(8.dp))
        Text(text = body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(28.dp))
    }
}
