package com.example.ui.screens

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.BookDoc
import com.example.data.BookPageDoc
import com.example.data.BookWebGenerator
import com.example.data.GlossaryTermDoc
import com.example.ui.ReaderProgressState

private class TurjumaanWebBridge(
    private val mainHandler: Handler,
    private val onTranslatePageState: State<(Int) -> Unit>,
    private val onPolishPageState: State<(Int) -> Unit>,
    private val onSavePageState: State<(Int, String, String) -> Unit>,
    private val onAddGlossaryState: State<(String, String, String) -> Unit>,
    private val onDownloadHtmlState: State<() -> Unit>,
    private val onDownloadTxtState: State<() -> Unit>,
    private val onOpenBrowserState: State<() -> Unit>,
    private val onShareWebsiteState: State<() -> Unit>
) {
    @JavascriptInterface
    fun translatePage(pageNumber: Int) {
        if (pageNumber !in 1..1000) return
        mainHandler.post { onTranslatePageState.value(pageNumber) }
    }

    @JavascriptInterface
    fun polishPage(pageNumber: Int) {
        if (pageNumber !in 1..1000) return
        mainHandler.post { onPolishPageState.value(pageNumber) }
    }

    @JavascriptInterface
    fun savePageEdit(pageNumber: Int, somaliText: String?, notes: String?) {
        if (pageNumber !in 1..1000) return
        val safeSomali = somaliText.orEmpty().take(40000)
        val safeNotes = notes.orEmpty().take(10000)
        mainHandler.post { onSavePageState.value(pageNumber, safeSomali, safeNotes) }
    }

    @JavascriptInterface
    fun addGlossaryTerm(sourceTerm: String?, somaliEquivalent: String?, contextNote: String?) {
        val src = sourceTerm.orEmpty().trim().take(120)
        val som = somaliEquivalent.orEmpty().trim().take(200)
        val note = contextNote.orEmpty().trim().take(500)
        if (src.isEmpty() || som.isEmpty()) return
        mainHandler.post { onAddGlossaryState.value(src, som, note) }
    }

    @JavascriptInterface
    fun downloadHtml() {
        mainHandler.post { onDownloadHtmlState.value() }
    }

    @JavascriptInterface
    fun downloadTxt() {
        mainHandler.post { onDownloadTxtState.value() }
    }

    @JavascriptInterface
    fun openInBrowser() {
        mainHandler.post { onOpenBrowserState.value() }
    }

    @JavascriptInterface
    fun shareWebsite() {
        mainHandler.post { onShareWebsiteState.value() }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookWebsiteScreen(
    book: BookDoc?,
    pages: List<BookPageDoc>,
    glossary: List<GlossaryTermDoc>,
    progressState: ReaderProgressState,
    onPolishBatch: () -> Unit,
    onTranslatePageFromWeb: (Int) -> Unit,
    onPolishPageFromWeb: (Int) -> Unit,
    onSavePageFromWeb: (Int, String, String) -> Unit,
    onAddGlossaryFromWeb: (String, String, String) -> Unit,
    onDownloadWebsite: () -> Unit,
    onDownloadTxt: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onShareWebsite: () -> Unit,
    onGoToLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (book == null) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Fadlan dooro buug si Web App looga sameeyo.",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = onGoToLibrary) {
                    Text(stringResource(R.string.nav_library))
                }
            }
        }
        return
    }

    var isFullScreen by remember { mutableStateOf(false) }

    BackHandler(enabled = isFullScreen) {
        isFullScreen = false
    }

    val htmlContent = remember(book, pages, glossary) {
        BookWebGenerator.generateBookWebsiteHtml(
            book = book,
            pages = pages,
            glossary = glossary
        )
    }

    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val translateState = rememberUpdatedState(onTranslatePageFromWeb)
    val polishState = rememberUpdatedState(onPolishPageFromWeb)
    val saveState = rememberUpdatedState(onSavePageFromWeb)
    val glossaryState = rememberUpdatedState(onAddGlossaryFromWeb)
    val downloadHtmlState = rememberUpdatedState(onDownloadWebsite)
    val downloadTxtState = rememberUpdatedState(onDownloadTxt)
    val browserState = rememberUpdatedState(onOpenInBrowser)
    val shareState = rememberUpdatedState(onShareWebsite)

    val bridge = remember {
        TurjumaanWebBridge(
            mainHandler = mainHandler,
            onTranslatePageState = translateState,
            onPolishPageState = polishState,
            onSavePageState = saveState,
            onAddGlossaryState = glossaryState,
            onDownloadHtmlState = downloadHtmlState,
            onDownloadTxtState = downloadTxtState,
            onOpenBrowserState = browserState,
            onShareWebsiteState = shareState
        )
    }

    val totalPages = book.totalPages.toInt().coerceAtLeast(1)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(
                horizontal = if (isFullScreen) 4.dp else 14.dp,
                vertical = if (isFullScreen) 4.dp else 10.dp
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(visible = !isFullScreen) {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Web App: ${book.title}",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${book.translatedPagesCount}/$totalPages bog · Tafatir, turjun, & soo degso sida App",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { isFullScreen = true },
                            modifier = Modifier.testTag("enter_fullscreen_webapp_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fullscreen,
                                contentDescription = stringResource(R.string.fullscreen_web_app)
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onDownloadWebsite,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("download_website_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.download_website_btn))
                        }

                        OutlinedButton(
                            onClick = onPolishBatch,
                            enabled = !progressState.isTranslating,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("polish_batch_website_button")
                        ) {
                            if (progressState.isTranslating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.AutoFixHigh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.polish_batch_btn))
                        }

                        OutlinedButton(
                            onClick = onOpenInBrowser,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_browser_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenInBrowser,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.open_browser_btn))
                        }

                        OutlinedButton(
                            onClick = onShareWebsite,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("share_website_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.share_website_btn))
                        }
                    }

                    AnimatedVisibility(visible = progressState.isTranslating) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(
                                progress = {
                                    (progressState.batchCurrent.toFloat() /
                                        progressState.batchTotal.coerceAtLeast(1).toFloat())
                                        .coerceIn(0f, 1f)
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Gemini AI wuxuu ka shaqaynayaa bogga ${progressState.batchCurrent} / ${progressState.batchTotal}...",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        Surface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("book_website_webview_container"),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    // Keep the self-contained Web App sandboxed to itself
                                    return true
                                }
                            }
                            addJavascriptInterface(bridge, "TurjumaanBridge")
                            setDownloadListener { _, _, _, _, _ ->
                                downloadHtmlState.value()
                            }
                            loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
                            tag = htmlContent.hashCode()
                        }
                    },
                    update = { webView ->
                        val hash = htmlContent.hashCode()
                        if (webView.tag != hash) {
                            webView.tag = hash
                            webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
                        }
                    }
                )

                if (isFullScreen) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                    ) {
                        IconButton(
                            onClick = { isFullScreen = false },
                            modifier = Modifier.testTag("exit_fullscreen_webapp_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FullscreenExit,
                                contentDescription = stringResource(R.string.exit_fullscreen_web_app),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}
