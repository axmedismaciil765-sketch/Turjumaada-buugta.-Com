package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.FirebaseAiBookTranslationRepository
import com.example.ai.configureAppCheck
import com.example.data.BookRepository
import com.example.ui.AppSection
import com.example.ui.BookTranslatorViewModel
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.signOutUser
import com.example.ui.components.PasteBookDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BookWebsiteScreen
import com.example.ui.screens.GlossaryScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ReaderScreen
import com.example.ui.theme.TurjumaanTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            TurjumaanTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* AuthStateFlow updates automatically */ })
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: BookTranslatorViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        val repository = BookRepository(
                            db = db,
                            aiRepository = FirebaseAiBookTranslationRepository()
                        )
                        BookTranslatorViewModel(
                            repository = repository,
                            currentUserId = uid,
                            appContext = app.applicationContext
                        )
                    }
                }
            )
            TurjumaanApp(viewModel = viewModel)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TurjumaanApp(viewModel: BookTranslatorViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val selectedSection by viewModel.selectedSection.collectAsStateWithLifecycle()
    val openedFromLibrary by viewModel.openedBookFromLibrary.collectAsStateWithLifecycle()
    val booksUiState by viewModel.booksUiState.collectAsStateWithLifecycle()
    val activeBook by viewModel.activeBook.collectAsStateWithLifecycle()
    val activePages by viewModel.activePages.collectAsStateWithLifecycle()
    val activeGlossary by viewModel.activeGlossary.collectAsStateWithLifecycle()
    val currentPage by viewModel.currentPage.collectAsStateWithLifecycle()
    val currentPageNumber by viewModel.currentPageNumber.collectAsStateWithLifecycle()
    val pdfBitmap by viewModel.pdfBitmap.collectAsStateWithLifecycle()
    val progressState by viewModel.progressState.collectAsStateWithLifecycle()
    val suggestedTerms by viewModel.suggestedTerms.collectAsStateWithLifecycle()

    var showPasteBookDialog by remember { mutableStateOf(false) }
    var pendingExportText by remember { mutableStateOf<String?>(null) }
    var pendingWebsiteHtml by remember { mutableStateOf<String?>(null) }

    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBookFromUri(uri)
        }
    }

    val exportDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val textToWrite = pendingExportText
        if (uri != null && textToWrite != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                    it.write(textToWrite)
                }
            }.onSuccess {
                scope.launch {
                    snackbarHostState.showSnackbar("Buugga waa la dhoofiyey oo waa la kaydiyey.")
                }
            }.onFailure {
                scope.launch {
                    snackbarHostState.showSnackbar("Faylka lama kaydin karin.")
                }
            }
        }
        pendingExportText = null
    }

    val exportWebsiteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        val htmlToWrite = pendingWebsiteHtml
        if (uri != null && htmlToWrite != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                    it.write(htmlToWrite)
                }
            }.onSuccess {
                scope.launch {
                    snackbarHostState.showSnackbar("Website-ka buugga (.HTML) waa la soo dejiyey oo waa la kaydiyey!")
                }
            }.onFailure {
                scope.launch {
                    snackbarHostState.showSnackbar("Website-ka lama kaydin karin.")
                }
            }
        }
        pendingWebsiteHtml = null
    }

    LaunchedEffect(progressState.statusBanner, progressState.errorMessage) {
        val msg = progressState.errorMessage ?: progressState.statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    if (showPasteBookDialog) {
        PasteBookDialog(
            onDismiss = { showPasteBookDialog = false },
            onCreateBook = { title, author, lang, style, rawText, pageHint ->
                showPasteBookDialog = false
                viewModel.createBookFromPastedText(
                    title = title,
                    author = author,
                    sourceLanguage = lang,
                    style = style,
                    rawText = rawText,
                    targetPageCountHint = pageHint
                )
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                signOutUser(credentialManager, scope)
                            },
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = stringResource(R.string.cd_sign_out)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.testTag("bottom_navigation_bar")
                    ) {
                        NavigationBarItem(
                            selected = selectedSection == AppSection.LIBRARY,
                            onClick = { viewModel.selectSection(AppSection.LIBRARY) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedSection == AppSection.LIBRARY) {
                                        Icons.AutoMirrored.Filled.LibraryBooks
                                    } else {
                                        Icons.AutoMirrored.Outlined.LibraryBooks
                                    },
                                    contentDescription = stringResource(R.string.nav_library)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_library)) },
                            modifier = Modifier.testTag("nav_library")
                        )
                        NavigationBarItem(
                            selected = selectedSection == AppSection.READER,
                            onClick = { viewModel.selectSection(AppSection.READER) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedSection == AppSection.READER) {
                                        Icons.Filled.Translate
                                    } else {
                                        Icons.Outlined.Translate
                                    },
                                    contentDescription = stringResource(R.string.nav_reader)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_reader)) },
                            modifier = Modifier.testTag("nav_reader")
                        )
                        NavigationBarItem(
                            selected = selectedSection == AppSection.WEBSITE,
                            onClick = { viewModel.selectSection(AppSection.WEBSITE) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedSection == AppSection.WEBSITE) {
                                        Icons.Filled.Language
                                    } else {
                                        Icons.Outlined.Language
                                    },
                                    contentDescription = stringResource(R.string.nav_website)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_website)) },
                            modifier = Modifier.testTag("nav_website")
                        )
                        NavigationBarItem(
                            selected = selectedSection == AppSection.GLOSSARY,
                            onClick = { viewModel.selectSection(AppSection.GLOSSARY) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedSection == AppSection.GLOSSARY) {
                                        Icons.Filled.Book
                                    } else {
                                        Icons.Outlined.Book
                                    },
                                    contentDescription = stringResource(R.string.nav_glossary)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_glossary)) },
                            modifier = Modifier.testTag("nav_glossary")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .testTag("navigation_rail")
                    ) {
                        NavigationRailItem(
                            selected = selectedSection == AppSection.LIBRARY,
                            onClick = { viewModel.selectSection(AppSection.LIBRARY) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedSection == AppSection.LIBRARY) {
                                        Icons.AutoMirrored.Filled.LibraryBooks
                                    } else {
                                        Icons.AutoMirrored.Outlined.LibraryBooks
                                    },
                                    contentDescription = stringResource(R.string.nav_library)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_library)) }
                        )
                        NavigationRailItem(
                            selected = selectedSection == AppSection.READER,
                            onClick = { viewModel.selectSection(AppSection.READER) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedSection == AppSection.READER) {
                                        Icons.Filled.Translate
                                    } else {
                                        Icons.Outlined.Translate
                                    },
                                    contentDescription = stringResource(R.string.nav_reader)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_reader)) }
                        )
                        NavigationRailItem(
                            selected = selectedSection == AppSection.WEBSITE,
                            onClick = { viewModel.selectSection(AppSection.WEBSITE) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedSection == AppSection.WEBSITE) {
                                        Icons.Filled.Language
                                    } else {
                                        Icons.Outlined.Language
                                    },
                                    contentDescription = stringResource(R.string.nav_website)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_website)) }
                        )
                        NavigationRailItem(
                            selected = selectedSection == AppSection.GLOSSARY,
                            onClick = { viewModel.selectSection(AppSection.GLOSSARY) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedSection == AppSection.GLOSSARY) {
                                        Icons.Filled.Book
                                    } else {
                                        Icons.Outlined.Book
                                    },
                                    contentDescription = stringResource(R.string.nav_glossary)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_glossary)) }
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = selectedSection,
                        label = "MainSectionTransition"
                    ) { section ->
                        when (section) {
                            AppSection.LIBRARY -> LibraryScreen(
                                booksUiState = booksUiState,
                                progressState = progressState,
                                onImportFileClick = {
                                    importDocumentLauncher.launch(
                                        arrayOf("application/pdf", "text/plain", "text/*")
                                    )
                                },
                                onPasteTextClick = { showPasteBookDialog = true },
                                onOpenBook = { bookId ->
                                    viewModel.openBookInReader(bookId, fromLibrary = true)
                                },
                                onOpenAsWebApp = { bookId ->
                                    viewModel.openBookAsWebsiteApp(bookId, fromLibrary = true)
                                },
                                onDeleteBook = { bookId -> viewModel.deleteBook(bookId) }
                            )

                            AppSection.READER -> ReaderScreen(
                                book = activeBook,
                                pages = activePages,
                                currentPage = currentPage,
                                currentPageNumber = currentPageNumber,
                                pdfBitmap = pdfBitmap,
                                progressState = progressState,
                                openedFromLibrary = openedFromLibrary,
                                onBackToLibrary = { viewModel.returnToLibraryFromReader() },
                                onSelectPage = { viewModel.goToPage(it) },
                                onPrevPage = { viewModel.previousPage() },
                                onNextPage = { viewModel.nextPage() },
                                onUpdateStyle = { viewModel.updateTranslationStyle(it) },
                                onTranslatePage = { viewModel.translateCurrentPage() },
                                onTranslateBatch = { viewModel.translateNextPagesBatch(5) },
                                onPolishPage = { viewModel.polishCurrentPage() },
                                onSaveManualEdit = { orig, som, notes ->
                                    viewModel.saveManualPageEdit(orig, som, notes)
                                },
                                onExportBook = {
                                    scope.launch {
                                        val exportPair = viewModel.buildExportTextForActiveBook()
                                        if (exportPair != null) {
                                            pendingExportText = exportPair.second
                                            exportDocumentLauncher.launch(exportPair.first)
                                        }
                                    }
                                },
                                onOpenWebsite = { viewModel.selectSection(AppSection.WEBSITE) }
                            )

                            AppSection.WEBSITE -> BookWebsiteScreen(
                                book = activeBook,
                                pages = activePages,
                                glossary = activeGlossary,
                                progressState = progressState,
                                onPolishBatch = { viewModel.polishNextPagesBatch(5) },
                                onTranslatePageFromWeb = { pageNum ->
                                    viewModel.translatePageNumber(pageNum)
                                },
                                onPolishPageFromWeb = { pageNum ->
                                    viewModel.polishPageNumber(pageNum)
                                },
                                onSavePageFromWeb = { pageNum, somali, notes ->
                                    viewModel.savePageEditFromWeb(pageNum, somali, notes)
                                },
                                onAddGlossaryFromWeb = { src, som, note ->
                                    viewModel.addGlossaryTerm(src, som, note)
                                },
                                onDownloadWebsite = {
                                    scope.launch {
                                        val payload = viewModel.buildWebsiteExportForActiveBook()
                                        if (payload != null) {
                                            pendingWebsiteHtml = payload.htmlContent
                                            exportWebsiteLauncher.launch(payload.fileName)
                                        }
                                    }
                                },
                                onDownloadTxt = {
                                    scope.launch {
                                        val exportPair = viewModel.buildExportTextForActiveBook()
                                        if (exportPair != null) {
                                            pendingExportText = exportPair.second
                                            exportDocumentLauncher.launch(exportPair.first)
                                        }
                                    }
                                },
                                onOpenInBrowser = {
                                    scope.launch {
                                        val payload = viewModel.buildWebsiteExportForActiveBook()
                                        val uri = payload?.fileUri
                                        if (uri == null) {
                                            snackbarHostState.showSnackbar("Faylka website-ka lama diyaarin karin.")
                                            return@launch
                                        }
                                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(uri, "text/html")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        runCatching {
                                            context.startActivity(
                                                Intent.createChooser(viewIntent, "Ku fur Web App-ka")
                                            )
                                        }.onFailure {
                                            snackbarHostState.showSnackbar("Browser lagama helin qalabkan; isticmaal Soo Degso Web App.")
                                        }
                                    }
                                },
                                onShareWebsite = {
                                    scope.launch {
                                        val payload = viewModel.buildWebsiteExportForActiveBook()
                                        val uri = payload?.fileUri
                                        if (uri == null) {
                                            snackbarHostState.showSnackbar("Faylka la wadaagayo lama diyaarin karin.")
                                            return@launch
                                        }
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/html"
                                            putExtra(Intent.EXTRA_SUBJECT, activeBook?.title ?: "Buug Soomaali ah")
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        runCatching {
                                            context.startActivity(
                                                Intent.createChooser(shareIntent, "Wadaag Web App-ka Buugga")
                                            )
                                        }.onFailure {
                                            snackbarHostState.showSnackbar("Wadaagistu ma suurtagelin.")
                                        }
                                    }
                                },
                                onGoToLibrary = { viewModel.selectSection(AppSection.LIBRARY) }
                            )

                            AppSection.GLOSSARY -> GlossaryScreen(
                                activeBook = activeBook,
                                terms = activeGlossary,
                                suggestedTerms = suggestedTerms,
                                onSuggestTerms = { viewModel.suggestGlossaryTerms() },
                                onAcceptSuggested = { viewModel.acceptSuggestedTerm(it) },
                                onAddTerm = { src, som, note ->
                                    viewModel.addGlossaryTerm(src, som, note)
                                },
                                onDeleteTerm = { viewModel.deleteGlossaryTerm(it) }
                            )
                        }
                    }
                }
            }
        }
    }
}
