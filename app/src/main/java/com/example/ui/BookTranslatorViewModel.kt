package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.SuggestedGlossaryTerm
import com.example.ai.TranslationStyle
import com.example.data.BookDoc
import com.example.data.BookFileHelper
import com.example.data.BookPageDoc
import com.example.data.BookRepository
import com.example.data.BookWebGenerator
import com.example.data.GlossaryTermDoc
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "BookTranslatorVM"
private const val STOP_TIMEOUT_MS = 5000L

enum class AppSection {
    LIBRARY,
    READER,
    WEBSITE,
    GLOSSARY
}

data class WebsiteExportPayload(
    val fileName: String,
    val htmlContent: String,
    val fileUri: Uri?
)

sealed interface BooksUiState {
    data object Loading : BooksUiState
    data class Success(val books: List<BookDoc>) : BooksUiState
    data class Error(val message: String) : BooksUiState
}

data class ReaderProgressState(
    val isTranslating: Boolean = false,
    val batchCurrent: Int = 0,
    val batchTotal: Int = 0,
    val isImporting: Boolean = false,
    val statusBanner: String? = null,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class BookTranslatorViewModel(
    private val repository: BookRepository,
    private val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    private val _selectedSection = MutableStateFlow(AppSection.LIBRARY)
    val selectedSection: StateFlow<AppSection> = _selectedSection.asStateFlow()

    private val _openedBookFromLibrary = MutableStateFlow(false)
    val openedBookFromLibrary: StateFlow<Boolean> = _openedBookFromLibrary.asStateFlow()

    private val _activeBookId = MutableStateFlow<String?>(null)
    val activeBookId: StateFlow<String?> = _activeBookId.asStateFlow()

    private val _currentPageNumber = MutableStateFlow(1)
    val currentPageNumber: StateFlow<Int> = _currentPageNumber.asStateFlow()

    private val _progressState = MutableStateFlow(ReaderProgressState())
    val progressState: StateFlow<ReaderProgressState> = _progressState.asStateFlow()

    private val _pdfBitmap = MutableStateFlow<Bitmap?>(null)
    val pdfBitmap: StateFlow<Bitmap?> = _pdfBitmap.asStateFlow()

    private val _suggestedTerms = MutableStateFlow<List<SuggestedGlossaryTerm>>(emptyList())
    val suggestedTerms: StateFlow<List<SuggestedGlossaryTerm>> = _suggestedTerms.asStateFlow()

    val booksUiState: StateFlow<BooksUiState> = repository.observeBooks(currentUserId)
        .map<List<BookDoc>, BooksUiState> { BooksUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing books", rootError)
            emit(BooksUiState.Error(rootError.message ?: "Buugaagta lama soo dejin karin."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = BooksUiState.Loading
        )

    val books: StateFlow<List<BookDoc>> = booksUiState
        .map { state -> (state as? BooksUiState.Success)?.books.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val activeBook: StateFlow<BookDoc?> = _activeBookId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(null)
            else repository.observeBook(currentUserId, id).catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(null)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val activePages: StateFlow<List<BookPageDoc>> = _activeBookId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(emptyList())
            else repository.observePages(currentUserId, id).catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                _progressState.value = _progressState.value.copy(
                    errorMessage = (firestoreError ?: error).message ?: "Bogagga lama akhrin karin."
                )
                emit(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val activeGlossary: StateFlow<List<GlossaryTermDoc>> = _activeBookId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(emptyList())
            else repository.observeGlossary(currentUserId, id).catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val currentPage: StateFlow<BookPageDoc?> = combine(
        activePages,
        _currentPageNumber
    ) { pages, pageNum ->
        pages.firstOrNull { it.pageNumber.toInt() == pageNum } ?: pages.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    init {
        viewModelScope.launch {
            repository.ensureSeededSampleBook().onFailure { err ->
                Log.w(TAG, "Failed to seed sample 52-page book", err)
            }
        }

        viewModelScope.launch {
            books.collect { list ->
                if (_activeBookId.value == null && list.isNotEmpty()) {
                    _activeBookId.value = list.first().id
                    _currentPageNumber.value = 1
                } else if (_activeBookId.value != null && list.isNotEmpty() && list.none { it.id == _activeBookId.value }) {
                    _activeBookId.value = list.first().id
                    _currentPageNumber.value = 1
                }
            }
        }

        viewModelScope.launch {
            combine(activeBook, _currentPageNumber) { book, pageNum ->
                book to pageNum
            }.collect { (book, pageNum) ->
                if (book != null && book.hasLocalPdf) {
                    _pdfBitmap.value = BookFileHelper.renderPdfPageBitmap(
                        context = appContext,
                        bookId = book.id,
                        pageIndexZeroBased = (pageNum - 1).coerceAtLeast(0)
                    )
                } else {
                    _pdfBitmap.value = null
                }
            }
        }
    }

    fun selectSection(section: AppSection) {
        _openedBookFromLibrary.value = false
        _selectedSection.value = section
    }

    fun openBookInReader(bookId: String, fromLibrary: Boolean = true) {
        _activeBookId.value = bookId
        _currentPageNumber.value = 1
        _openedBookFromLibrary.value = fromLibrary
        _selectedSection.value = AppSection.READER
        _suggestedTerms.value = emptyList()
    }

    fun openBookAsWebsiteApp(bookId: String, fromLibrary: Boolean = true) {
        _activeBookId.value = bookId
        _currentPageNumber.value = 1
        _openedBookFromLibrary.value = fromLibrary
        _selectedSection.value = AppSection.WEBSITE
        _suggestedTerms.value = emptyList()
    }

    fun returnToLibraryFromReader() {
        _openedBookFromLibrary.value = false
        _selectedSection.value = AppSection.LIBRARY
    }

    fun goToPage(pageNumber: Int) {
        val maxPage = (activeBook.value?.totalPages ?: 1L).toInt().coerceAtLeast(1)
        _currentPageNumber.value = pageNumber.coerceIn(1, maxPage)
    }

    fun nextPage() = goToPage(_currentPageNumber.value + 1)

    fun previousPage() = goToPage(_currentPageNumber.value - 1)

    fun clearMessages() {
        _progressState.value = _progressState.value.copy(
            statusBanner = null,
            errorMessage = null
        )
    }

    fun importBookFromUri(uri: Uri) {
        viewModelScope.launch {
            _progressState.value = _progressState.value.copy(
                isImporting = true,
                errorMessage = null,
                statusBanner = null
            )
            BookFileHelper.importFromUri(appContext, uri)
                .onSuccess { payload ->
                    repository.createBookWithPages(
                        bookId = payload.bookId,
                        title = payload.title,
                        author = "Fayl La Soo Geliyey",
                        sourceLanguage = "English",
                        style = TranslationStyle.LITERARY,
                        pagesText = payload.pagesText,
                        hasLocalPdf = payload.hasLocalPdf
                    ).onSuccess { createdId ->
                        _progressState.value = _progressState.value.copy(
                            isImporting = false,
                            statusBanner = "Waxaa la soo geliyey '${payload.title}' (${payload.pagesText.size} bog)."
                        )
                        openBookInReader(createdId, fromLibrary = true)
                    }.onFailure { err ->
                        _progressState.value = _progressState.value.copy(
                            isImporting = false,
                            errorMessage = err.localizedMessage ?: "Buugga lama kaydin karin."
                        )
                    }
                }
                .onFailure { err ->
                    _progressState.value = _progressState.value.copy(
                        isImporting = false,
                        errorMessage = err.localizedMessage ?: "Faylka lama akhrin karin."
                    )
                }
        }
    }

    fun createBookFromPastedText(
        title: String,
        author: String,
        sourceLanguage: String,
        style: TranslationStyle,
        rawText: String,
        targetPageCountHint: Int?
    ) {
        viewModelScope.launch {
            val pages = if (targetPageCountHint != null && targetPageCountHint > 1 && rawText.length < 4000) {
                val basePages = BookFileHelper.paginateText(rawText, targetCharsPerPage = 1200).toMutableList()
                while (basePages.size < targetPageCountHint) {
                    val idx = basePages.size + 1
                    basePages.add("Bogga $idx/$targetPageCountHint — Halkan ku dar qoraalka bogga.")
                }
                basePages
            } else {
                BookFileHelper.paginateText(rawText)
            }

            val bookId = "book_${System.currentTimeMillis()}"
            repository.createBookWithPages(
                bookId = bookId,
                title = title,
                author = author,
                sourceLanguage = sourceLanguage,
                style = style,
                pagesText = pages,
                hasLocalPdf = false
            ).onSuccess { createdId ->
                _progressState.value = _progressState.value.copy(
                    statusBanner = "Buugga '${title.ifBlank { "Buug Cusub" }}' waa la abuuray (${pages.size} bog)."
                )
                openBookInReader(createdId, fromLibrary = true)
            }.onFailure { err ->
                _progressState.value = _progressState.value.copy(
                    errorMessage = err.localizedMessage ?: "Buugga lama abuuri karin."
                )
            }
        }
    }

    fun deleteBook(bookId: String) {
        viewModelScope.launch {
            repository.deleteBook(bookId).onSuccess {
                BookFileHelper.pdfFileForBook(appContext, bookId).delete()
            }.onFailure { err ->
                _progressState.value = _progressState.value.copy(
                    errorMessage = err.localizedMessage ?: "Buugga lama tirtiri karin."
                )
            }
        }
    }

    fun updateTranslationStyle(style: TranslationStyle) {
        val bookId = _activeBookId.value ?: return
        viewModelScope.launch {
            repository.updateBookStyle(bookId, style).onFailure { err ->
                _progressState.value = _progressState.value.copy(
                    errorMessage = err.localizedMessage ?: "Qaabka turjumaadda lama beddeli karin."
                )
            }
        }
    }

    fun saveManualPageEdit(
        originalText: String,
        translatedSomaliText: String,
        meaningNotes: String
    ) {
        val bookId = _activeBookId.value ?: return
        val pageNum = _currentPageNumber.value
        viewModelScope.launch {
            repository.saveManualPageEdit(
                bookId = bookId,
                pageNumber = pageNum,
                originalText = originalText,
                translatedSomaliText = translatedSomaliText,
                meaningNotes = meaningNotes
            ).onSuccess {
                _progressState.value = _progressState.value.copy(
                    statusBanner = "Bogga $pageNum-aad waa la kaydiyey."
                )
            }.onFailure { err ->
                _progressState.value = _progressState.value.copy(
                    errorMessage = err.localizedMessage ?: "Saxitaanka lama kaydin karin."
                )
            }
        }
    }

    fun savePageEditFromWeb(
        pageNumber: Int,
        translatedSomaliText: String,
        meaningNotes: String
    ) {
        val bookId = _activeBookId.value ?: return
        val existingOriginal = activePages.value
            .firstOrNull { it.pageNumber.toInt() == pageNumber }
            ?.originalText
            .orEmpty()
        viewModelScope.launch {
            repository.saveManualPageEdit(
                bookId = bookId,
                pageNumber = pageNumber,
                originalText = existingOriginal,
                translatedSomaliText = translatedSomaliText,
                meaningNotes = meaningNotes
            ).onSuccess {
                _progressState.value = _progressState.value.copy(
                    statusBanner = "Bogga $pageNumber-aad waxaa laga kaydiyey Web App-ka."
                )
            }.onFailure { err ->
                _progressState.value = _progressState.value.copy(
                    errorMessage = err.localizedMessage ?: "Saxitaanka Web App-ka lama kaydin karin."
                )
            }
        }
    }

    fun translateCurrentPage() {
        translatePageNumber(_currentPageNumber.value)
    }

    fun translatePageNumber(pageNum: Int) {
        val book = activeBook.value ?: return
        val safePage = pageNum.coerceIn(1, book.totalPages.toInt().coerceAtLeast(1))
        _currentPageNumber.value = safePage
        viewModelScope.launch {
            _progressState.value = _progressState.value.copy(
                isTranslating = true,
                batchCurrent = 1,
                batchTotal = 1,
                errorMessage = null
            )
            val bitmap = if (book.hasLocalPdf) {
                BookFileHelper.renderPdfPageBitmap(appContext, book.id, (safePage - 1).coerceAtLeast(0))
            } else null

            repository.translateSinglePage(book.id, safePage, bitmap)
                .onSuccess {
                    _progressState.value = _progressState.value.copy(
                        isTranslating = false,
                        batchCurrent = 0,
                        batchTotal = 0,
                        statusBanner = "Bogga $safePage-aad waxaa lagu turjumay Gemini AI (Soomaali Hufan)."
                    )
                }
                .onFailure { err ->
                    Log.e(TAG, "Translation failed for page $safePage", err)
                    _progressState.value = _progressState.value.copy(
                        isTranslating = false,
                        batchCurrent = 0,
                        batchTotal = 0,
                        errorMessage = err.localizedMessage ?: "Turjumaadda boggu way fashilantay."
                    )
                }
        }
    }

    fun translateNextPagesBatch(count: Int = 5) {
        val book = activeBook.value ?: return
        val total = book.totalPages.toInt().coerceAtLeast(1)
        val startPage = _currentPageNumber.value
        val endPage = (startPage + count - 1).coerceAtMost(total)
        val totalToRun = (endPage - startPage + 1).coerceAtLeast(1)

        viewModelScope.launch {
            _progressState.value = _progressState.value.copy(
                isTranslating = true,
                batchCurrent = 0,
                batchTotal = totalToRun,
                errorMessage = null
            )
            for ((idx, pageNum) in (startPage..endPage).withIndex()) {
                _progressState.value = _progressState.value.copy(batchCurrent = idx + 1)
                val bitmap = if (book.hasLocalPdf) {
                    BookFileHelper.renderPdfPageBitmap(appContext, book.id, (pageNum - 1).coerceAtLeast(0))
                } else null

                val res = repository.translateSinglePage(book.id, pageNum, bitmap)
                if (res.isFailure) {
                    val err = res.exceptionOrNull()
                    Log.e(TAG, "Batch translation stopped at page $pageNum", err)
                    _progressState.value = _progressState.value.copy(
                        isTranslating = false,
                        batchCurrent = 0,
                        batchTotal = 0,
                        errorMessage = err?.localizedMessage ?: "Turjumaaddu waxay ku istaagtay bogga $pageNum."
                    )
                    return@launch
                }
            }
            _progressState.value = _progressState.value.copy(
                isTranslating = false,
                batchCurrent = 0,
                batchTotal = 0,
                statusBanner = "Bogagga $startPage ilaa $endPage si buuxda ayaa loo turjumay!"
            )
        }
    }

    fun polishCurrentPage() {
        polishPageNumber(_currentPageNumber.value)
    }

    fun polishPageNumber(pageNum: Int) {
        val book = activeBook.value ?: return
        val safePage = pageNum.coerceIn(1, book.totalPages.toInt().coerceAtLeast(1))
        _currentPageNumber.value = safePage
        viewModelScope.launch {
            _progressState.value = _progressState.value.copy(
                isTranslating = true,
                batchCurrent = 1,
                batchTotal = 1,
                errorMessage = null
            )
            val bitmap = if (book.hasLocalPdf) {
                BookFileHelper.renderPdfPageBitmap(appContext, book.id, (safePage - 1).coerceAtLeast(0))
            } else null

            repository.polishSinglePage(book.id, safePage, bitmap)
                .onSuccess {
                    _progressState.value = _progressState.value.copy(
                        isTranslating = false,
                        batchCurrent = 0,
                        batchTotal = 0,
                        statusBanner = "Bogga $safePage-aad waa la qurxiyey oo la habeeyey (Soomaali Tifaftiran)."
                    )
                }
                .onFailure { err ->
                    Log.e(TAG, "Polish failed for page $safePage", err)
                    _progressState.value = _progressState.value.copy(
                        isTranslating = false,
                        batchCurrent = 0,
                        batchTotal = 0,
                        errorMessage = err.localizedMessage ?: "Qurxinta boggu way fashilantay."
                    )
                }
        }
    }

    fun polishNextPagesBatch(count: Int = 5) {
        val book = activeBook.value ?: return
        val total = book.totalPages.toInt().coerceAtLeast(1)
        val startPage = _currentPageNumber.value.coerceIn(1, total)
        val endPage = (startPage + count - 1).coerceAtMost(total)
        val totalToRun = (endPage - startPage + 1).coerceAtLeast(1)

        viewModelScope.launch {
            _progressState.value = _progressState.value.copy(
                isTranslating = true,
                batchCurrent = 0,
                batchTotal = totalToRun,
                errorMessage = null
            )
            for ((idx, pageNum) in (startPage..endPage).withIndex()) {
                _progressState.value = _progressState.value.copy(batchCurrent = idx + 1)
                val bitmap = if (book.hasLocalPdf) {
                    BookFileHelper.renderPdfPageBitmap(appContext, book.id, (pageNum - 1).coerceAtLeast(0))
                } else null

                val res = repository.polishSinglePage(book.id, pageNum, bitmap)
                if (res.isFailure) {
                    val err = res.exceptionOrNull()
                    Log.e(TAG, "Batch polish stopped at page $pageNum", err)
                    _progressState.value = _progressState.value.copy(
                        isTranslating = false,
                        batchCurrent = 0,
                        batchTotal = 0,
                        errorMessage = err?.localizedMessage ?: "Qurxintu waxay ku istaagtay bogga $pageNum."
                    )
                    return@launch
                }
            }
            _progressState.value = _progressState.value.copy(
                isTranslating = false,
                batchCurrent = 0,
                batchTotal = 0,
                statusBanner = "Bogagga $startPage ilaa $endPage waa la qurxiyey oo website-ka waa lagu cusboonaysiiyey!"
            )
        }
    }

    fun suggestGlossaryTerms() {
        val bookId = _activeBookId.value ?: return
        val pageNum = _currentPageNumber.value
        viewModelScope.launch {
            repository.suggestGlossaryTermsForPage(bookId, pageNum)
                .onSuccess { list ->
                    _suggestedTerms.value = list
                }
                .onFailure { err ->
                    _progressState.value = _progressState.value.copy(
                        errorMessage = err.localizedMessage ?: "Ereyada lama soo saari karin."
                    )
                }
        }
    }

    fun acceptSuggestedTerm(term: SuggestedGlossaryTerm) {
        val bookId = _activeBookId.value ?: return
        viewModelScope.launch {
            repository.addGlossaryTerm(
                bookId = bookId,
                sourceTerm = term.sourceTerm,
                somaliEquivalent = term.somaliEquivalent,
                contextNote = term.contextNote
            ).onSuccess {
                _suggestedTerms.value = _suggestedTerms.value.filterNot { it.sourceTerm == term.sourceTerm }
            }.onFailure { err ->
                _progressState.value = _progressState.value.copy(
                    errorMessage = err.localizedMessage ?: "Ereyga lama kaydin karin."
                )
            }
        }
    }

    fun addGlossaryTerm(sourceTerm: String, somaliEquivalent: String, contextNote: String) {
        val bookId = _activeBookId.value ?: return
        viewModelScope.launch {
            repository.addGlossaryTerm(bookId, sourceTerm, somaliEquivalent, contextNote)
                .onFailure { err ->
                    _progressState.value = _progressState.value.copy(
                        errorMessage = err.localizedMessage ?: "Ereyga lama kaydin karin."
                    )
                }
        }
    }

    fun deleteGlossaryTerm(termId: String) {
        val bookId = _activeBookId.value ?: return
        viewModelScope.launch {
            repository.deleteGlossaryTerm(bookId, termId)
                .onFailure { err ->
                    _progressState.value = _progressState.value.copy(
                        errorMessage = err.localizedMessage ?: "Ereyga lama tirtiri karin."
                    )
                }
        }
    }

    suspend fun buildExportTextForActiveBook(): Pair<String, String>? {
        val bookId = _activeBookId.value ?: return null
        val result = repository.getExportSnapshot(bookId)
        val (book, pages, glossary) = result.getOrElse { err ->
            _progressState.value = _progressState.value.copy(
                errorMessage = err.localizedMessage ?: "Buugga lama dhoofin karin."
            )
            return null
        }
        val text = BookFileHelper.buildSomaliManuscriptText(book, pages, glossary)
        val fileName = book.title.replace(Regex("[^A-Za-z0-9_-]"), "_") + "_Somali.txt"
        return fileName to text
    }

    suspend fun buildWebsiteExportForActiveBook(): WebsiteExportPayload? {
        val bookId = _activeBookId.value ?: return null
        val result = repository.getExportSnapshot(bookId)
        val (book, pages, glossary) = result.getOrElse { err ->
            _progressState.value = _progressState.value.copy(
                errorMessage = err.localizedMessage ?: "Website-ka buugga lama diyaarin karin."
            )
            return null
        }
        val fileName = BookWebGenerator.safeWebsiteFileName(book.title)
        val html = BookWebGenerator.generateBookWebsiteHtml(book, pages, glossary)
        val uri = BookWebGenerator.writeWebsiteCacheFile(appContext, fileName, html).getOrNull()
        return WebsiteExportPayload(
            fileName = fileName,
            htmlContent = html,
            fileUri = uri
        )
    }
}
