package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.LanguageOption
import com.example.data.local.TranslationHistoryEntity
import com.example.ui.components.PrecisionCard
import com.example.ui.components.SectionHeader
import com.example.ui.viewmodel.TranslateViewModel
import java.net.URLEncoder

private enum class LanguagePickerTarget { NONE, SOURCE, TARGET, OFFLINE_MANAGER }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslateScreen(
    viewModel: TranslateViewModel,
    initialText: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    var pickerTarget by remember { mutableStateOf(LanguagePickerTarget.NONE) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(initialText) {
        if (initialText.isNotBlank()) {
            viewModel.updateSourceText(initialText)
            viewModel.translate()
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                viewModel.updateSourceText(spoken)
                viewModel.translate()
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 820.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "Universal Translator",
                subtitle = "Powered by Google ML Kit (59+ languages & offline packs)",
                trailing = {
                    TextButton(
                        onClick = {
                            searchQuery = ""
                            pickerTarget = LanguagePickerTarget.OFFLINE_MANAGER
                        },
                        modifier = Modifier.testTag("translate_offline_packs")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("${uiState.downloadedCodes.size} Offline")
                    }
                }
            )
        }

        // Language selector bar
        item {
            PrecisionCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            searchQuery = ""
                            pickerTarget = LanguagePickerTarget.SOURCE
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("translate_pick_source")
                    ) {
                        Text(
                            text = viewModel.displayNameFor(uiState.sourceCode),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = { viewModel.swapLanguages() },
                        enabled = uiState.sourceCode != "auto",
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("translate_swap_langs")
                    ) {
                        Icon(Icons.Filled.SwapHoriz, contentDescription = "Swap languages")
                    }

                    FilledTonalButton(
                        onClick = {
                            searchQuery = ""
                            pickerTarget = LanguagePickerTarget.TARGET
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("translate_pick_target")
                    ) {
                        Text(
                            text = viewModel.displayNameFor(uiState.targetCode),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Input card
        item {
            PrecisionCard(accentBorder = true) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = uiState.sourceText,
                        onValueChange = { viewModel.updateSourceText(it) },
                        label = {
                            Text(
                                if (uiState.detectedSourceName != null && uiState.sourceCode == "auto") {
                                    "Detected: ${uiState.detectedSourceName}"
                                } else {
                                    "Enter text in any language"
                                }
                            )
                        },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("translate_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(
                                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                        )
                                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to translate")
                                    }
                                    runCatching { speechLauncher.launch(intent) }.onFailure {
                                        Toast.makeText(context, "Speech recognition unavailable on this device", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("translate_voice_input")
                            ) {
                                Icon(Icons.Filled.Mic, contentDescription = "Voice dictation")
                            }
                            if (uiState.sourceText.isNotEmpty()) {
                                IconButton(
                                    onClick = { viewModel.updateSourceText("") },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Clear, contentDescription = "Clear text")
                                }
                            }
                        }

                        Button(
                            onClick = { viewModel.translate() },
                            enabled = !uiState.isTranslating,
                            modifier = Modifier.testTag("translate_run_button")
                        ) {
                            if (uiState.isTranslating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Translating...")
                            } else {
                                Icon(Icons.Filled.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Translate")
                            }
                        }
                    }

                    uiState.errorMessage?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // Output card
        if (uiState.translatedText.isNotBlank()) {
            item {
                PrecisionCard(accentBorder = true) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = viewModel.displayNameFor(uiState.targetCode),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row {
                                IconButton(
                                    onClick = { viewModel.speakTranslated() },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("translate_speak_output")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Speak translation")
                                }
                                IconButton(
                                    onClick = { copyToClipboard(context, "Translation", uiState.translatedText) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("translate_copy_output")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy translation")
                                }
                                IconButton(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, uiState.translatedText)
                                        }
                                        runCatching {
                                            context.startActivity(Intent.createChooser(share, "Share Translation"))
                                        }
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = "Share translation")
                                }
                            }
                        }

                        Text(
                            text = uiState.translatedText,
                            style = MaterialTheme.typography.headlineSmall
                        )

                        OutlinedButton(
                            onClick = {
                                val sl = if (uiState.sourceCode == "auto") "auto" else uiState.sourceCode
                                val tl = uiState.targetCode
                                val encoded = URLEncoder.encode(uiState.sourceText, "UTF-8")
                                val webUri = Uri.parse("https://translate.google.com/?sl=$sl&tl=$tl&text=$encoded&op=translate")
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, webUri)) }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("translate_open_google")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open in Google Translate")
                        }
                    }
                }
            }
        }

        // Translation History
        item {
            SectionHeader(
                title = "Saved Translations (${history.size})",
                subtitle = "Tap any item to reload • Star to pin"
            )
        }

        if (history.isEmpty()) {
            item {
                PrecisionCard {
                    Text(
                        text = "First-time translation downloads a compact ~30MB Google language pack automatically so future translations work instantly offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(history, key = { it.id }) { item ->
                TranslationHistoryRow(
                    item = item,
                    onClick = { viewModel.loadFromHistory(item) },
                    onToggleFav = { viewModel.toggleFavorite(item.id, item.isFavorite) },
                    onDelete = { viewModel.deleteHistoryItem(item.id) }
                )
            }
        }
    }

    if (pickerTarget != LanguagePickerTarget.NONE) {
        ModalBottomSheet(
            onDismissRequest = { pickerTarget = LanguagePickerTarget.NONE }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = when (pickerTarget) {
                        LanguagePickerTarget.SOURCE -> "Select Source Language"
                        LanguagePickerTarget.TARGET -> "Select Target Language"
                        LanguagePickerTarget.OFFLINE_MANAGER -> "Offline Google Language Packs"
                        LanguagePickerTarget.NONE -> ""
                    },
                    style = MaterialTheme.typography.titleLarge
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search languages...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                val filtered = remember(uiState.languages, searchQuery) {
                    if (searchQuery.isBlank()) uiState.languages
                    else uiState.languages.filter {
                        it.displayName.contains(searchQuery, ignoreCase = true) ||
                            it.code.contains(searchQuery, ignoreCase = true)
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                ) {
                    if (pickerTarget == LanguagePickerTarget.SOURCE &&
                        ("auto-detect".contains(searchQuery, ignoreCase = true) || searchQuery.isBlank())
                    ) {
                        item {
                            Surface(
                                onClick = {
                                    viewModel.setSourceLanguage("auto")
                                    pickerTarget = LanguagePickerTarget.NONE
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Auto-Detect Language",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                            HorizontalDivider()
                        }
                    }

                    items(filtered, key = { it.code }) { lang ->
                        LanguageOptionRow(
                            option = lang,
                            isDownloading = uiState.modelDownloadingCode == lang.code,
                            isManagerMode = pickerTarget == LanguagePickerTarget.OFFLINE_MANAGER,
                            onSelect = {
                                when (pickerTarget) {
                                    LanguagePickerTarget.SOURCE -> viewModel.setSourceLanguage(lang.code)
                                    LanguagePickerTarget.TARGET -> viewModel.setTargetLanguage(lang.code)
                                    else -> {}
                                }
                                pickerTarget = LanguagePickerTarget.NONE
                            },
                            onDownload = { viewModel.downloadModel(lang.code) },
                            onDelete = { viewModel.deleteModel(lang.code) }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageOptionRow(
    option: LanguageOption,
    isDownloading: Boolean,
    isManagerMode: Boolean,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        onClick = { if (!isManagerMode) onSelect() },
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = option.displayName, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = option.code.uppercase() + if (option.isDownloaded) " • Downloaded" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (option.isDownloaded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isDownloading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else if (option.isDownloaded) {
                if (isManagerMode) {
                    IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Filled.Delete, contentDescription = "Remove offline model")
                    }
                } else {
                    Icon(
                        imageVector = Icons.Filled.CloudDone,
                        contentDescription = "Available offline",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            } else if (isManagerMode) {
                IconButton(onClick = onDownload, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Filled.CloudDownload, contentDescription = "Download offline model")
                }
            }
        }
    }
}

@Composable
private fun TranslationHistoryRow(
    item: TranslationHistoryEntity,
    onClick: () -> Unit,
    onToggleFav: () -> Unit,
    onDelete: () -> Unit
) {
    PrecisionCard(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${item.sourceLangName} → ${item.targetLangName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(text = item.sourceText, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                Text(
                    text = item.translatedText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
            Row {
                IconButton(onClick = onToggleFav, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(
                        imageVector = if (item.isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = "Favorite translation",
                        tint = if (item.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete translation")
                }
            }
        }
    }
}
