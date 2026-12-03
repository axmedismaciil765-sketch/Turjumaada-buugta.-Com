package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ai.TranslationStyle
import kotlin.math.roundToInt

@Composable
fun PasteBookDialog(
    onDismiss: () -> Unit,
    onCreateBook: (
        title: String,
        author: String,
        sourceLanguage: String,
        style: TranslationStyle,
        rawText: String,
        targetPageCountHint: Int?
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var sourceLanguage by remember { mutableStateOf("English") }
    var selectedStyle by remember { mutableStateOf(TranslationStyle.LITERARY) }
    var rawText by remember { mutableStateOf("") }
    var pageCountInput by remember { mutableStateOf("52") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Abuur Buug Cusub",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Cinwaanka Buugga") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_book_title_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = author,
                        onValueChange = { author = it },
                        label = { Text("Qoraaga") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = pageCountInput,
                        onValueChange = { pageCountInput = it.filter(Char::isDigit).take(3) },
                        label = { Text("Bogagga") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(96.dp)
                    )
                }
                OutlinedTextField(
                    value = sourceLanguage,
                    onValueChange = { sourceLanguage = it },
                    label = { Text("Afka Asalka ah (tusaale: English / Arabic)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Qaabka Turjumaadda",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TranslationStyle.entries.forEach { style ->
                        FilterChip(
                            selected = selectedStyle == style,
                            onClick = { selectedStyle = style },
                            label = {
                                Text(
                                    text = style.titleSomali,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("Ku dheji qoraalka buugga ama cutubka 1aad") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_book_text_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val hint = pageCountInput.toIntOrNull()?.coerceIn(1, 500)
                    onCreateBook(title, author, sourceLanguage, selectedStyle, rawText, hint)
                },
                enabled = title.isNotBlank() || rawText.isNotBlank(),
                modifier = Modifier.testTag("dialog_create_book_confirm")
            ) {
                Text("Abuur Buugga")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Ka Noqo")
            }
        }
    )
}

@Composable
fun PageJumpDialog(
    currentPage: Int,
    totalPages: Int,
    onDismiss: () -> Unit,
    onSelectPage: (Int) -> Unit
) {
    val safeTotal = totalPages.coerceAtLeast(1)
    var sliderVal by remember { mutableFloatStateOf(currentPage.toFloat()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("U Bood Bogga (1 – $safeTotal)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Bogga la doortay: ${sliderVal.roundToInt()} / $safeTotal",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (safeTotal > 1) {
                    Slider(
                        value = sliderVal,
                        onValueChange = { sliderVal = it },
                        valueRange = 1f..safeTotal.toFloat(),
                        steps = (safeTotal - 2).coerceAtLeast(0),
                        modifier = Modifier.testTag("page_jump_slider")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSelectPage(sliderVal.roundToInt()) },
                modifier = Modifier.testTag("page_jump_confirm")
            ) {
                Text("Fur Bogga")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Xir")
            }
        }
    )
}
