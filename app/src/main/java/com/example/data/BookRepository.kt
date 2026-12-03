package com.example.data

import android.graphics.Bitmap
import com.example.ai.BookTranslationAiRepository
import com.example.ai.PageTranslationRequest
import com.example.ai.SuggestedGlossaryTerm
import com.example.ai.TranslationStyle
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")

class BookRepository(
    private val db: FirebaseFirestore,
    private val aiRepository: BookTranslationAiRepository
) {
    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Fadlan ku soo gal Google ka hor intaadan isticmaalin kaydka.")
    }

    private fun booksCollection(uid: String) =
        db.collection("users").document(uid).collection("books")

    private fun pagesCollection(uid: String, bookId: String) =
        booksCollection(uid).document(bookId).collection("pages")

    private fun glossaryCollection(uid: String, bookId: String) =
        booksCollection(uid).document(bookId).collection("glossary")

    fun observeBooks(uid: String): Flow<List<BookDoc>> = flow {
        require(uid.isNotBlank()) { "UID lama helin" }
        val path = "users/$uid/books"
        emitAll(
            booksCollection(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BookDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeBook(uid: String, bookId: String): Flow<BookDoc?> = flow {
        require(uid.isNotBlank() && VALID_ID_REGEX.matches(bookId)) { "Aqoonsiga buuggu sax maaha" }
        val path = "users/$uid/books/$bookId"
        emitAll(
            booksCollection(uid).document(bookId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(BookDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observePages(uid: String, bookId: String): Flow<List<BookPageDoc>> = flow {
        require(uid.isNotBlank() && VALID_ID_REGEX.matches(bookId)) { "Aqoonsiga buuggu sax maaha" }
        val path = "users/$uid/books/$bookId/pages"
        emitAll(
            pagesCollection(uid, bookId)
                .orderBy("pageNumber", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BookPageDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeGlossary(uid: String, bookId: String): Flow<List<GlossaryTermDoc>> = flow {
        require(uid.isNotBlank() && VALID_ID_REGEX.matches(bookId)) { "Aqoonsiga buuggu sax maaha" }
        val path = "users/$uid/books/$bookId/glossary"
        emitAll(
            glossaryCollection(uid, bookId)
                .orderBy("sourceTerm", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(GlossaryTermDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureSeededSampleBook(): Result<Unit> {
        var path = "users/unauthenticated/books"
        return try {
            val uid = requireUserId()
            path = "users/$uid/books"
            val existing = booksCollection(uid).limit(1).get().await()
            if (!existing.isEmpty) {
                return Result.success(Unit)
            }

            val sampleBookId = "sample_book_52"
            val bookRef = booksCollection(uid).document(sampleBookId)
            val batch = db.batch()

            batch.set(
                bookRef,
                mapOf(
                    "userId" to uid,
                    "title" to "Safarka Aqoonta & Xikmadda",
                    "author" to "Dr. Samatar Warsame (Tusaale 52 Bog)",
                    "sourceLanguage" to "English",
                    "totalPages" to 52,
                    "translatedPagesCount" to 3,
                    "translationStyle" to TranslationStyle.LITERARY.name,
                    "hasLocalPdf" to false,
                    "sampleBook" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            for (pageNum in 1..52) {
                val chapter = when {
                    pageNum <= 13 -> "Cutubka 1: Bilowga Garashada"
                    pageNum <= 26 -> "Cutubka 2: Samirka & Adkaysiga"
                    pageNum <= 39 -> "Cutubka 3: Aqoonta & Bulshada"
                    else -> "Cutubka 4: Dhaxalka & Mustaqbalka"
                }

                val (orig, som, notes, isDone) = when (pageNum) {
                    1 -> Quad(
                        "True wisdom is not measured by the noise of one's speech, " +
                            "but by the clarity of one's silence and the kindness of one's deeds. " +
                            "Every journey across fifty-two milestones begins with honest reflection.",
                        "Xikmadda dhabta ahi laguma cabbiro qaylada hadalka badan, " +
                            "ee waxaa lagu cabbiraa degganaanta garashada iyo wanaagga ficilka. " +
                            "Safar kasta oo dhererkiisu yahay laba iyo konton marxaladood wuxuu ka bilowdaa is-xisaabin daacad ah.",
                        "Ereyga 'clarity of silence' waxaa loo rogay 'degganaanta garashada' si uu u yeesho dhadhan suugaaneed oo Soomaali ah.",
                        true
                    )
                    2 -> Quad(
                        "A scholar who forgets the language of his elders loses the compass " +
                            "that guides new ideas home. Meaning must travel like water—taking the shape of " +
                            "the vessel without losing its purity.",
                        "Aqoonyahanka illaawa afka iyo dhaqanka waayeelkiisa wuxuu lumiyaa " +
                            "jahadii uu fikradaha cusub ugu soo celin lahaa bulshadiisa. Micnuhu waa inuu u socdaalo " +
                            "sida biyaha—oo qaata qaabka weelka isagoon lumin saafinimadiisa.",
                        "'Loses the compass that guides new ideas home' waxaa loo fasiray ujeeddada maahmaahda ee Soomaaliga.",
                        true
                    )
                    3 -> Quad(
                        "Resilience is built in seasons of drought, not in days of abundance. " +
                            "When the wind bends the acacia tree, its roots grip the earth deeper.",
                        "Adkaysiga iyo samirku waxay ku dhismaan xilliyada abaarta, " +
                            "kuma dhismaan maalmaha barwaaqada. Marka dabayshu ruxdo geedka galoolka, " +
                            "xididdadiisu waxay sii adkeystaan ciidda hoose.",
                        "'Acacia tree' waxaa lagu dhadhamiyey 'geedka galoolka' oo dhaqanka Soomaalida astaan u ah adkaysiga.",
                        true
                    )
                    else -> Quad(
                        "Page $pageNum of the 52-page manuscript: Reflection on perseverance, " +
                            "community trust, and preserving authentic meaning across languages. " +
                            "Tap 'Turjun Boggan' to translate this page with Gemini AI, or import your own 52-page PDF.",
                        "",
                        "",
                        false
                    )
                }

                val pageRef = pagesCollection(uid, sampleBookId).document("page_$pageNum")
                batch.set(
                    pageRef,
                    mapOf(
                        "userId" to uid,
                        "bookId" to sampleBookId,
                        "pageNumber" to pageNum,
                        "chapterTitle" to chapter,
                        "originalText" to orig,
                        "translatedSomaliText" to som,
                        "meaningNotes" to notes,
                        "translated" to isDone,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val seedTerms = listOf(
                Triple("Wisdom", "Xikmad & Garasho", "Garashada qoto dheer ee dhaqanka iyo aqoonta."),
                Triple("Resilience", "Adkaysi & Samir", "U adkaysiga waayaha adag iyadoo aan niyadda la jabin."),
                Triple("Acacia", "Galool / Qudhac", "Geedka Soomaalidu ku metesho adkaysiga.")
            )
            seedTerms.forEachIndexed { idx, (src, som, note) ->
                val termRef = glossaryCollection(uid, sampleBookId).document("term_${idx + 1}")
                batch.set(
                    termRef,
                    mapOf(
                        "userId" to uid,
                        "bookId" to sampleBookId,
                        "sourceTerm" to src,
                        "somaliEquivalent" to som,
                        "contextNote" to note,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createBookWithPages(
        bookId: String,
        title: String,
        author: String,
        sourceLanguage: String,
        style: TranslationStyle,
        pagesText: List<String>,
        hasLocalPdf: Boolean
    ): Result<String> {
        var path = "users/unauthenticated/books"
        return try {
            val uid = requireUserId()
            val safeId = bookId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
                .ifBlank { "book_${System.currentTimeMillis()}" }
            require(VALID_ID_REGEX.matches(safeId)) { "Aqoonsiga buuggu ma ansax aha" }

            val safeTitle = title.trim().ifEmpty { "Buug Cusub" }.take(200)
            val safeAuthor = author.trim().ifEmpty { "Qoraa Aan La Xusin" }.take(120)
            val safeLang = sourceLanguage.trim().ifEmpty { "English" }.take(40)
            val safePages = (if (pagesText.isEmpty()) listOf("") else pagesText).take(1000)

            path = "users/$uid/books/$safeId"
            val bookRef = booksCollection(uid).document(safeId)

            val firstBatch = db.batch()
            firstBatch.set(
                bookRef,
                mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "author" to safeAuthor,
                    "sourceLanguage" to safeLang,
                    "totalPages" to safePages.size,
                    "translatedPagesCount" to 0,
                    "translationStyle" to style.name,
                    "hasLocalPdf" to hasLocalPdf,
                    "sampleBook" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Commit in chunks under Firestore's 500-operation WriteBatch limit
            var currentBatch = firstBatch
            var opsInBatch = 1

            safePages.forEachIndexed { index, text ->
                val pageNum = index + 1
                val pageRef = pagesCollection(uid, safeId).document("page_$pageNum")
                currentBatch.set(
                    pageRef,
                    mapOf(
                        "userId" to uid,
                        "bookId" to safeId,
                        "pageNumber" to pageNum,
                        "chapterTitle" to "Bogga $pageNum",
                        "originalText" to text.take(25000),
                        "translatedSomaliText" to "",
                        "meaningNotes" to "",
                        "translated" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                opsInBatch++
                if (opsInBatch >= 400) {
                    currentBatch.commit().await()
                    currentBatch = db.batch()
                    opsInBatch = 0
                }
            }
            if (opsInBatch > 0) {
                currentBatch.commit().await()
            }

            Result.success(safeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBookStyle(bookId: String, style: TranslationStyle): Result<Unit> {
        var path = "users/unauthenticated/books/$bookId"
        return try {
            val uid = requireUserId()
            require(VALID_ID_REGEX.matches(bookId)) { "Aqoonsiga buuggu sax maaha" }
            path = "users/$uid/books/$bookId"
            booksCollection(uid).document(bookId).update(
                mapOf(
                    "translationStyle" to style.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBook(bookId: String): Result<Unit> {
        var path = "users/unauthenticated/books/$bookId"
        return try {
            val uid = requireUserId()
            require(VALID_ID_REGEX.matches(bookId)) { "Aqoonsiga buuggu sax maaha" }
            path = "users/$uid/books/$bookId"

            // Delete subcollections first in batches
            val pagesSnap = pagesCollection(uid, bookId).get().await()
            val glossarySnap = glossaryCollection(uid, bookId).get().await()
            val allRefs = pagesSnap.documents.map { it.reference } +
                glossarySnap.documents.map { it.reference } +
                listOf(booksCollection(uid).document(bookId))

            allRefs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveManualPageEdit(
        bookId: String,
        pageNumber: Int,
        originalText: String,
        translatedSomaliText: String,
        meaningNotes: String
    ): Result<Unit> {
        var path = "users/unauthenticated/books/$bookId/pages/page_$pageNumber"
        return try {
            val uid = requireUserId()
            require(VALID_ID_REGEX.matches(bookId)) { "Aqoonsiga buuggu sax maaha" }
            path = "users/$uid/books/$bookId/pages/page_$pageNumber"

            val pageRef = pagesCollection(uid, bookId).document("page_$pageNumber")
            val isTranslated = translatedSomaliText.isNotBlank()
            pageRef.update(
                mapOf(
                    "originalText" to originalText.take(25000),
                    "translatedSomaliText" to translatedSomaliText.take(40000),
                    "meaningNotes" to meaningNotes.take(10000),
                    "translated" to isTranslated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            recalculateBookProgress(uid, bookId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun translateSinglePage(
        bookId: String,
        pageNumber: Int,
        pdfBitmap: Bitmap?
    ): Result<Unit> {
        var path = "users/unauthenticated/books/$bookId/pages/page_$pageNumber"
        return try {
            val uid = requireUserId()
            require(VALID_ID_REGEX.matches(bookId)) { "Aqoonsiga buuggu sax maaha" }
            path = "users/$uid/books/$bookId/pages/page_$pageNumber"

            val bookSnap = booksCollection(uid).document(bookId).get().await()
            val book = bookSnap.toObject(BookDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: throw IllegalStateException("Buugga lama helin.")

            val pageSnap = pagesCollection(uid, bookId).document("page_$pageNumber").get().await()
            val page = pageSnap.toObject(BookPageDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: throw IllegalStateException("Bogga $pageNumber lama helin.")

            val prevSummary = if (pageNumber > 1) {
                val prevSnap = pagesCollection(uid, bookId).document("page_${pageNumber - 1}").get().await()
                val prevPage = prevSnap.toObject(BookPageDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                prevPage?.translatedSomaliText?.take(320).orEmpty()
            } else ""

            val glossary = glossaryCollection(uid, bookId)
                .orderBy("sourceTerm", Query.Direction.ASCENDING)
                .get()
                .await()
                .toObjects(GlossaryTermDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val style = TranslationStyle.entries.firstOrNull { it.name == book.translationStyle }
                ?: TranslationStyle.LITERARY

            val aiResult = aiRepository.translatePage(
                PageTranslationRequest(
                    bookTitle = book.title,
                    pageNumber = pageNumber,
                    totalPages = book.totalPages.toInt(),
                    sourceLanguage = book.sourceLanguage,
                    originalText = page.originalText,
                    previousPageSummary = prevSummary,
                    style = style,
                    glossaryTerms = glossary,
                    pdfPageBitmap = pdfBitmap
                )
            )

            pagesCollection(uid, bookId).document("page_$pageNumber").update(
                mapOf(
                    "originalText" to aiResult.extractedSourceText.take(25000),
                    "translatedSomaliText" to aiResult.translatedSomaliText.take(40000),
                    "meaningNotes" to aiResult.meaningNotes.take(10000),
                    "translated" to aiResult.translatedSomaliText.isNotBlank(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            recalculateBookProgress(uid, bookId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun polishSinglePage(
        bookId: String,
        pageNumber: Int,
        pdfBitmap: Bitmap? = null
    ): Result<Unit> {
        var path = "users/unauthenticated/books/$bookId/pages/page_$pageNumber"
        return try {
            val uid = requireUserId()
            require(VALID_ID_REGEX.matches(bookId)) { "Aqoonsiga buuggu sax maaha" }
            path = "users/$uid/books/$bookId/pages/page_$pageNumber"

            val bookSnap = booksCollection(uid).document(bookId).get().await()
            val book = bookSnap.toObject(BookDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: throw IllegalStateException("Buugga lama helin.")

            val pageSnap = pagesCollection(uid, bookId).document("page_$pageNumber").get().await()
            val page = pageSnap.toObject(BookPageDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: throw IllegalStateException("Bogga $pageNumber lama helin.")

            val prevSummary = if (pageNumber > 1) {
                val prevSnap = pagesCollection(uid, bookId).document("page_${pageNumber - 1}").get().await()
                val prevPage = prevSnap.toObject(BookPageDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                prevPage?.translatedSomaliText?.take(320).orEmpty()
            } else ""

            val glossary = glossaryCollection(uid, bookId)
                .orderBy("sourceTerm", Query.Direction.ASCENDING)
                .get()
                .await()
                .toObjects(GlossaryTermDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val style = TranslationStyle.entries.firstOrNull { it.name == book.translationStyle }
                ?: TranslationStyle.LITERARY

            val request = PageTranslationRequest(
                bookTitle = book.title,
                pageNumber = pageNumber,
                totalPages = book.totalPages.toInt(),
                sourceLanguage = book.sourceLanguage,
                originalText = page.originalText,
                previousPageSummary = prevSummary,
                style = style,
                glossaryTerms = glossary,
                pdfPageBitmap = pdfBitmap
            )

            val aiResult = if (page.translatedSomaliText.isBlank()) {
                aiRepository.translatePage(request)
            } else {
                aiRepository.polishBookPage(
                    request = request,
                    currentSomaliText = page.translatedSomaliText,
                    currentMeaningNotes = page.meaningNotes
                )
            }

            pagesCollection(uid, bookId).document("page_$pageNumber").update(
                mapOf(
                    "originalText" to aiResult.extractedSourceText.take(25000),
                    "translatedSomaliText" to aiResult.translatedSomaliText.take(40000),
                    "meaningNotes" to aiResult.meaningNotes.take(10000),
                    "translated" to aiResult.translatedSomaliText.isNotBlank(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            recalculateBookProgress(uid, bookId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun recalculateBookProgress(uid: String, bookId: String) {
        val pagesSnap = pagesCollection(uid, bookId).get().await()
        val translatedCount = pagesSnap.documents.count { doc ->
            doc.getBoolean("translated") == true
        }
        booksCollection(uid).document(bookId).update(
            mapOf(
                "translatedPagesCount" to translatedCount,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun suggestGlossaryTermsForPage(
        bookId: String,
        pageNumber: Int
    ): Result<List<SuggestedGlossaryTerm>> {
        var path = "users/unauthenticated/books/$bookId/pages/page_$pageNumber"
        return try {
            val uid = requireUserId()
            require(VALID_ID_REGEX.matches(bookId)) { "Aqoonsiga buuggu sax maaha" }
            path = "users/$uid/books/$bookId/pages/page_$pageNumber"

            val pageSnap = pagesCollection(uid, bookId).document("page_$pageNumber").get().await()
            val page = pageSnap.toObject(BookPageDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.success(emptyList())

            val existing = glossaryCollection(uid, bookId)
                .get()
                .await()
                .toObjects(GlossaryTermDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val textToAnalyze = page.originalText.ifBlank { page.translatedSomaliText }
            val suggestions = aiRepository.extractGlossarySuggestions(textToAnalyze, existing)
            Result.success(suggestions)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun addGlossaryTerm(
        bookId: String,
        sourceTerm: String,
        somaliEquivalent: String,
        contextNote: String
    ): Result<Unit> {
        var path = "users/unauthenticated/books/$bookId/glossary"
        return try {
            val uid = requireUserId()
            require(VALID_ID_REGEX.matches(bookId)) { "Aqoonsiga buuggu sax maaha" }
            val cleanSource = sourceTerm.trim().take(120)
            val cleanSomali = somaliEquivalent.trim().take(200)
            require(cleanSource.isNotEmpty() && cleanSomali.isNotEmpty()) {
                "Fadlan geli ereyga asalka ah iyo micnaha Soomaaliga."
            }
            val termRef = glossaryCollection(uid, bookId).document()
            path = termRef.path
            termRef.set(
                mapOf(
                    "userId" to uid,
                    "bookId" to bookId,
                    "sourceTerm" to cleanSource,
                    "somaliEquivalent" to cleanSomali,
                    "contextNote" to contextNote.trim().take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGlossaryTerm(bookId: String, termId: String): Result<Unit> {
        var path = "users/unauthenticated/books/$bookId/glossary/$termId"
        return try {
            val uid = requireUserId()
            require(VALID_ID_REGEX.matches(bookId) && VALID_ID_REGEX.matches(termId)) {
                "Aqoonsiga ereygu sax maaha"
            }
            path = "users/$uid/books/$bookId/glossary/$termId"
            glossaryCollection(uid, bookId).document(termId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun getExportSnapshot(bookId: String): Result<Triple<BookDoc, List<BookPageDoc>, List<GlossaryTermDoc>>> {
        var path = "users/unauthenticated/books/$bookId"
        return try {
            val uid = requireUserId()
            require(VALID_ID_REGEX.matches(bookId)) { "Aqoonsiga buuggu sax maaha" }
            path = "users/$uid/books/$bookId"

            val bookSnap = booksCollection(uid).document(bookId).get().await()
            val book = bookSnap.toObject(BookDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: throw IllegalStateException("Buugga lama helin.")

            val pages = pagesCollection(uid, bookId)
                .orderBy("pageNumber", Query.Direction.ASCENDING)
                .get()
                .await()
                .toObjects(BookPageDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val glossary = glossaryCollection(uid, bookId)
                .orderBy("sourceTerm", Query.Direction.ASCENDING)
                .get()
                .await()
                .toObjects(GlossaryTermDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            Result.success(Triple(book, pages, glossary))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    private data class Quad(
        val orig: String,
        val som: String,
        val notes: String,
        val translated: Boolean
    )
}
