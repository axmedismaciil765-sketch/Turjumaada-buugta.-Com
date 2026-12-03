package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.TranslationStyle
import com.example.data.BookDoc
import com.example.data.BookPageDoc
import com.example.ui.ReaderProgressState
import com.example.ui.components.PageJumpDialog
import com.example.ui.theme.BookReadingTextStyle

@Composable
fun ReaderScreen(
    book: BookDoc?,
    pages: List<BookPageDoc>,
    currentPage: BookPageDoc?,
    currentPageNumber: Int,
    pdfBitmap: Bitmap?,
    progressState: ReaderProgressState,
    openedFromLibrary: Boolean,
    onBackToLibrary: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onUpdateStyle: (TranslationStyle) -> Unit,
    onTranslatePage: () -> Unit,
    onTranslateBatch: () -> Unit,
    onPolishPage: () -> Unit,
    onSaveManualEdit: (original: String, somali: String, notes: String) -> Unit,
    onExportBook: () -> Unit,
    onOpenWebsite: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (openedFromLibrary) {
        BackHandler(onBack = onBackToLibrary)
    }

    if (book == null) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Fadlan ka dooro buug Maktabadda.",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = onBackToLibrary) {
                    Text("Tag Maktabadda")
                }
            }
        }
        return
    }

    val totalPagesInt = book.totalPages.toInt().coerceAtLeast(1)
    var showJumpDialog by remember { mutableStateOf(false) }

    var editableOriginal by remember(currentPage?.id) {
        mutableStateOf(currentPage?.originalText.orEmpty())
    }
    var editableSomali by remember(currentPage?.id) {
        mutableStateOf(currentPage?.translatedSomaliText.orEmpty())
    }
    var editableNotes by remember(currentPage?.id) {
        mutableStateOf(currentPage?.meaningNotes.orEmpty())
    }

    LaunchedEffect(
        currentPage?.translatedSomaliText,
        currentPage?.meaningNotes,
        currentPage?.originalText
    ) {
        editableOriginal = currentPage?.originalText.orEmpty()
        editableSomali = currentPage?.translatedSomaliText.orEmpty()
        editableNotes = currentPage?.meaningNotes.orEmpty()
    }

    val hasUnsavedChanges = currentPage != null && (
        editableOriginal != currentPage.originalText ||
            editableSomali != currentPage.translatedSomaliText ||
            editableNotes != currentPage.meaningNotes
        )

    val selectedStyle = TranslationStyle.entries
        .firstOrNull { it.name == book.translationStyle }
        ?: TranslationStyle.LITERARY

    if (showJumpDialog) {
        PageJumpDialog(
            currentPage = currentPageNumber,
            totalPages = totalPagesInt,
            onDismiss = { showJumpDialog = false },
            onSelectPage = { target ->
                showJumpDialog = false
                onSelectPage(target)
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (openedFromLibrary) {
                IconButton(
                    onClick = onBackToLibrary,
                    modifier = Modifier.testTag("reader_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Ku noqo Maktabadda"
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${book.translatedPagesCount}/$totalPagesInt bog la turjumay",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onExportBook,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("export_book_button")
            ) {
                Icon(
                    imageVector = Icons.Default.IosShare,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.export_book_btn))
            }
        }

        // Page Navigation Bar (1..52)
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onPrevPage,
                        enabled = currentPageNumber > 1,
                        modifier = Modifier.testTag("prev_page_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.NavigateBefore,
                            contentDescription = stringResource(R.string.cd_prev_page)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .clickable { showJumpDialog = true }
                            .testTag("page_indicator_pill")
                    ) {
                        Text(
                            text = "Bogga $currentPageNumber / $totalPagesInt ▾",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }

                    IconButton(
                        onClick = onNextPage,
                        enabled = currentPageNumber < totalPagesInt,
                        modifier = Modifier.testTag("next_page_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                            contentDescription = stringResource(R.string.cd_next_page)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(pages, key = { it.id }) { page ->
                        val pNum = page.pageNumber.toInt()
                        val isSelected = pNum == currentPageNumber
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                page.translated -> MaterialTheme.colorScheme.tertiaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier
                                .clickable { onSelectPage(pNum) }
                                .testTag("page_chip_$pNum")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$pNum",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        page.translated -> MaterialTheme.colorScheme.onTertiaryContainer
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                if (page.translated && !isSelected) {
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp),
                                        tint = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Translation Style Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TranslationStyle.entries.forEach { style ->
                FilterChip(
                    selected = selectedStyle == style,
                    onClick = { onUpdateStyle(style) },
                    label = { Text(style.titleSomali) },
                    modifier = Modifier.testTag("style_chip_${style.name.lowercase()}")
                )
            }
        }

        // AI Translation Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onTranslatePage,
                enabled = !progressState.isTranslating,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("translate_page_button")
            ) {
                if (progressState.isTranslating && progressState.batchTotal <= 1) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Translate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.translate_page_btn))
            }

            OutlinedButton(
                onClick = onTranslateBatch,
                enabled = !progressState.isTranslating,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("translate_batch_button")
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.translate_batch_btn))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onPolishPage,
                enabled = !progressState.isTranslating,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("polish_page_button")
            ) {
                Icon(
                    imageVector = Icons.Default.AutoFixHigh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.polish_page_btn))
            }

            OutlinedButton(
                onClick = onOpenWebsite,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("open_website_from_reader_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Language,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.nav_website))
            }
        }

        AnimatedVisibility(visible = progressState.isTranslating && progressState.batchTotal > 1) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                    progress = {
                        (progressState.batchCurrent.toFloat() / progressState.batchTotal.coerceAtLeast(1).toFloat())
                            .coerceIn(0f, 1f)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Gemini AI wuxuu turjumayaa bogga ${progressState.batchCurrent} / ${progressState.batchTotal}...",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isWide = maxWidth >= 720.dp
            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    OriginalPageCard(
                        pdfBitmap = pdfBitmap,
                        chapterTitle = currentPage?.chapterTitle.orEmpty(),
                        editableOriginal = editableOriginal,
                        onOriginalChange = { editableOriginal = it },
                        modifier = Modifier.weight(1f)
                    )
                    SomaliTranslationCard(
                        editableSomali = editableSomali,
                        editableNotes = editableNotes,
                        hasUnsavedChanges = hasUnsavedChanges,
                        onSomaliChange = { editableSomali = it },
                        onNotesChange = { editableNotes = it },
                        onSave = {
                            onSaveManualEdit(editableOriginal, editableSomali, editableNotes)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OriginalPageCard(
                        pdfBitmap = pdfBitmap,
                        chapterTitle = currentPage?.chapterTitle.orEmpty(),
                        editableOriginal = editableOriginal,
                        onOriginalChange = { editableOriginal = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                    SomaliTranslationCard(
                        editableSomali = editableSomali,
                        editableNotes = editableNotes,
                        hasUnsavedChanges = hasUnsavedChanges,
                        onSomaliChange = { editableSomali = it },
                        onNotesChange = { editableNotes = it },
                        onSave = {
                            onSaveManualEdit(editableOriginal, editableSomali, editableNotes)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun OriginalPageCard(
    pdfBitmap: Bitmap?,
    chapterTitle: String,
    editableOriginal: String,
    onOriginalChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Qoraalka Asalka ah",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (chapterTitle.isNotBlank()) {
                    Text(
                        text = chapterTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (pdfBitmap != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(Color.White)
                ) {
                    Image(
                        bitmap = pdfBitmap.asImageBitmap(),
                        contentDescription = "Sawirka bogga PDF-ka",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            OutlinedTextField(
                value = editableOriginal,
                onValueChange = onOriginalChange,
                label = { Text("Qoraalka boggan (waad ku dari kartaa ama waad saxi kartaa)") },
                minLines = 5,
                maxLines = 12,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("original_page_text_field")
            )
        }
    }
}

@Composable
private fun SomaliTranslationCard(
    editableSomali: String,
    editableNotes: String,
    hasUnsavedChanges: Boolean,
    onSomaliChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showNotes by remember { mutableStateOf(true) }

    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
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
                    text = "Turjumaadda Af-Soomaaliga",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        text = "Gemini AI",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            OutlinedTextField(
                value = editableSomali,
                onValueChange = onSomaliChange,
                textStyle = BookReadingTextStyle.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                label = { Text("Soomaali Hufan (waad tafatiri kartaa)") },
                placeholder = {
                    Text("Riix 'Turjun Boggan' si Gemini AI uu ugu rogo Af-Soomaali hufan.")
                },
                minLines = 7,
                maxLines = 18,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("somali_translation_field")
            )

            if (hasUnsavedChanges) {
                Button(
                    onClick = onSave,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("save_manual_edit_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.save_edits_btn))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showNotes = !showNotes },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Psychology,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Macnaha & Xikmadda la Ilaaliyey",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                TextButton(onClick = { showNotes = !showNotes }) {
                    Text(if (showNotes) "Qari" else "Muuji")
                }
            }

            AnimatedVisibility(visible = showNotes) {
                OutlinedTextField(
                    value = editableNotes,
                    onValueChange = onNotesChange,
                    label = { Text("Xusuusinta macnaha iyo maahmaahyada") },
                    minLines = 2,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("meaning_notes_field")
                )
            }
        }
    }
}
