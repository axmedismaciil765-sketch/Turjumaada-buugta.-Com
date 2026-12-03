package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class BookDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val author: String = "",
    val sourceLanguage: String = "English",
    val totalPages: Long = 1L,
    val translatedPagesCount: Long = 0L,
    val translationStyle: String = "LITERARY",
    val hasLocalPdf: Boolean = false,
    val sampleBook: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BookPageDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bookId: String = "",
    val pageNumber: Long = 1L,
    val chapterTitle: String = "",
    val originalText: String = "",
    val translatedSomaliText: String = "",
    val meaningNotes: String = "",
    val translated: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GlossaryTermDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bookId: String = "",
    val sourceTerm: String = "",
    val somaliEquivalent: String = "",
    val contextNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
