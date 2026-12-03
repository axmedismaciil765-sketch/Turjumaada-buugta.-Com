package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.GlossaryTermDoc
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "BookTranslationAI"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class TranslationStyle(
    val titleSomali: String,
    val descriptionSomali: String
) {
    LITERARY(
        titleSomali = "Suugaaneed",
        descriptionSomali = "Af-Soomaali hodan ah oo dhowra maahmaahyada, sarbeebta iyo miisaanka buugga."
    ),
    ACADEMIC(
        titleSomali = "Cilmi & Waxbarasho",
        descriptionSomali = "Af cad oo sax ah, kuna habboon buugaagta cilmiga, taariikhda iyo waxbarashada."
    ),
    STORYTELLING(
        titleSomali = "Sheeko & Dhaqan",
        descriptionSomali = "Dhadhan sheeko oo dabiici ah, si fududna loogu raaxaysan karo akhriskiisa."
    )
}

data class PageTranslationRequest(
    val bookTitle: String,
    val pageNumber: Int,
    val totalPages: Int,
    val sourceLanguage: String,
    val originalText: String,
    val previousPageSummary: String,
    val style: TranslationStyle,
    val glossaryTerms: List<GlossaryTermDoc>,
    val pdfPageBitmap: Bitmap? = null
)

data class PageTranslationResult(
    val extractedSourceText: String,
    val translatedSomaliText: String,
    val meaningNotes: String
)

data class SuggestedGlossaryTerm(
    val sourceTerm: String,
    val somaliEquivalent: String,
    val contextNote: String
)

interface BookTranslationAiRepository {
    suspend fun translatePage(request: PageTranslationRequest): PageTranslationResult

    suspend fun polishBookPage(
        request: PageTranslationRequest,
        currentSomaliText: String,
        currentMeaningNotes: String
    ): PageTranslationResult

    suspend fun extractGlossarySuggestions(
        pageText: String,
        existingTerms: List<GlossaryTermDoc>
    ): List<SuggestedGlossaryTerm>
}

class FirebaseAiBookTranslationRepository : BookTranslationAiRepository {

    private val translationSchema = Schema.obj(
        properties = mapOf(
            "extractedSourceText" to Schema.string(
                description = "Clean transcription of the source page text if read from a PDF image, or the cleaned source text."
            ),
            "translatedSomaliText" to Schema.string(
                description = "Complete, natural, fluent Somali translation preserving the exact meaning, idioms, and tone of the original page."
            ),
            "meaningNotes" to Schema.string(
                description = "Concise Somali notes explaining how idioms, metaphors, or key concepts were translated to preserve authentic meaning."
            )
        ),
        optionalProperties = listOf("extractedSourceText")
    )

    private val glossarySchema = Schema.obj(
        properties = mapOf(
            "terms" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "sourceTerm" to Schema.string(description = "Original term from the book"),
                        "somaliEquivalent" to Schema.string(description = "Consistent Somali equivalent"),
                        "contextNote" to Schema.string(description = "Brief Somali explanation of meaning")
                    )
                ),
                description = "Up to 5 key recurring concepts or terms to keep consistent across the book"
            )
        )
    )

    private val translatorSystemInstruction = content {
        text(
            "Waxaad tahay turjumaan khabiir ah oo suugaanta, cilmiga, iyo Af-Soomaaliga hodanka ah ku xeel dheer. " +
                "Shaqadaadu waa inaad buugaagta (sida buug 52 bog ah) u turjumto Af-Soomaali hufan, dabiici ah, oo naxwihiisu sax yahay, " +
                "adigoo mar walba ilaalinaya micnaha dhabta ah, ujeeddada qoraaga, maahmaahyada, iyo xiriirka boggaga. " +
                "Ha samayn turjumaad eray-eray ah oo qallafsan (literal word-for-word). Had iyo jeer u dhig sida qoraa Soomaali ah oo xirfad leh u qori lahaa."
        )
    }

    private fun translationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = translationSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun glossaryConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = glossarySchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryTranslationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = translationConfig(ThinkingLevel.LOW),
            systemInstruction = translatorSystemInstruction
        )
    }

    private val fallbackTranslationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = translationConfig(ThinkingLevel.MINIMAL),
            systemInstruction = translatorSystemInstruction
        )
    }

    private val primaryGlossaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = glossaryConfig(ThinkingLevel.LOW),
            systemInstruction = translatorSystemInstruction
        )
    }

    private val fallbackGlossaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = glossaryConfig(ThinkingLevel.MINIMAL),
            systemInstruction = translatorSystemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    override suspend fun translatePage(request: PageTranslationRequest): PageTranslationResult {
        val glossaryText = if (request.glossaryTerms.isNotEmpty()) {
            request.glossaryTerms.joinToString("\n") {
                "- \"${it.sourceTerm}\" => \"${it.somaliEquivalent}\" (${it.contextNote})"
            }
        } else {
            "Weli ereyo gaar ah lama qorin."
        }

        val promptText = buildString {
            appendLine("Buugga: ${request.bookTitle}")
            appendLine("Bogga: ${request.pageNumber} / ${request.totalPages}")
            appendLine("Afka Asalka ah: ${request.sourceLanguage}")
            appendLine("Qaabka Turjumaadda: ${request.style.titleSomali} — ${request.style.descriptionSomali}")
            appendLine()
            appendLine("Qaamuuska Ereyada la Ilaalinayo (Consistency Glossary):")
            appendLine(glossaryText)
            if (request.previousPageSummary.isNotBlank()) {
                appendLine()
                appendLine("Dulmarka boggii hore (si xiriirka iyo micnaha loo ilaaliyo):")
                appendLine(request.previousPageSummary)
            }
            appendLine()
            if (request.pdfPageBitmap != null) {
                appendLine("Fadlan akhri sawirka boggan PDF-ka ah (iyo wixii qoraal ah ee hoos ku qoran haddii ay jiraan), ka dibna:")
                appendLine("1. Ku qor 'extractedSourceText' qoraalka saxda ah ee bogga ku qoran.")
                appendLine("2. Ku qor 'translatedSomaliText' turjumaadda oo dhammaystiran oo Af-Soomaali hufan ah, adigoo ilaalinaya macnaha dhabta ah.")
                appendLine("3. Ku qor 'meaningNotes' sharaxaad kooban oo Af-Soomaali ah oo ku saabsan ereyada ama sarbeebta la ilaaliyey.")
            } else {
                appendLine("Fadlan u turjun qoraalka hoose Af-Soomaali hufan oo macnihiisa dhabta ah ilaaliya.")
            }
            if (request.originalText.isNotBlank()) {
                appendLine()
                appendLine("Qoraalka Bogga:")
                appendLine(request.originalText)
            }
        }

        val promptContent: Content = content {
            request.pdfPageBitmap?.let { bitmap ->
                image(bitmap)
            }
            text(promptText)
        }

        val jsonString = runWithFallback(
            primary = primaryTranslationModel,
            fallback = fallbackTranslationModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini AI wax jawaab ah kama soo celin boggan.")
        }

        val json = JSONObject(jsonString)
        val extracted = json.optString("extractedSourceText", request.originalText).ifBlank {
            request.originalText
        }
        val translated = json.getString("translatedSomaliText")
        val notes = json.optString("meaningNotes", "")

        return PageTranslationResult(
            extractedSourceText = extracted,
            translatedSomaliText = translated,
            meaningNotes = notes
        )
    }

    override suspend fun polishBookPage(
        request: PageTranslationRequest,
        currentSomaliText: String,
        currentMeaningNotes: String
    ): PageTranslationResult {
        val glossaryText = if (request.glossaryTerms.isNotEmpty()) {
            request.glossaryTerms.joinToString("\n") {
                "- \"${it.sourceTerm}\" => \"${it.somaliEquivalent}\" (${it.contextNote})"
            }
        } else {
            "Weli ereyo gaar ah lama qorin."
        }

        val promptText = buildString {
            appendLine("Waxaad tahay tifaftire sare iyo qoraa Af-Soomaali suugaaneed yaqaan.")
            appendLine("Ujeeddadu waa inaad QURXISO oo HABEESO boggan si uu u noqdo buug daabacan ama website tayo sare leh oo akhriskiisu macaan yahay.")
            appendLine("Buugga: ${request.bookTitle} — Bogga ${request.pageNumber}/${request.totalPages}")
            appendLine("Qaabka Buugga: ${request.style.titleSomali} (${request.style.descriptionSomali})")
            appendLine()
            appendLine("Qaamuuska Ereyada la Ilaalinayo:")
            appendLine(glossaryText)
            if (request.previousPageSummary.isNotBlank()) {
                appendLine()
                appendLine("Dulmarka boggii hore:")
                appendLine(request.previousPageSummary)
            }
            appendLine()
            appendLine("Hawlaha aad qabanayso:")
            appendLine("1. Ku qor 'translatedSomaliText' qoraalka Af-Soomaaliga oo la qurxiyey, la habeeyey baaragaraafyadiisa, la hagaajiyey naxwaha iyo higaadda, laguna daray cinwaan-hoosaadyo qurux badan oo ku bilaabma '## ' haddii boggu u baahan yahay qaybin.")
            appendLine("2. Ilaali micnaha asalka ah ee buugga iyo dhadhanka maahmaahyada iyadoon wax xaqiiqo ah laga tegin.")
            appendLine("3. Ku qor 'meaningNotes' xusuusin kooban oo cad oo sharraxaysa xikmadda iyo micnaha muhiimka ah ee bogga.")
            if (request.originalText.isNotBlank()) {
                appendLine()
                appendLine("Qoraalka Asalka ah (tixraac micnaha):")
                appendLine(request.originalText.take(6000))
            }
            appendLine()
            appendLine("Turjumaadda Af-Soomaaliga ee hadda jirta (qurxi oo habeey):")
            appendLine(currentSomaliText.ifBlank { request.originalText })
            if (currentMeaningNotes.isNotBlank()) {
                appendLine()
                appendLine("Xusuusintii hore:")
                appendLine(currentMeaningNotes)
            }
        }

        val promptContent: Content = content {
            request.pdfPageBitmap?.let { bitmap -> image(bitmap) }
            text(promptText)
        }

        val jsonString = runWithFallback(
            primary = primaryTranslationModel,
            fallback = fallbackTranslationModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini AI wax jawaab ah kama soo celin qurxinta boggan.")
        }

        val json = JSONObject(jsonString)
        val extracted = json.optString("extractedSourceText", request.originalText).ifBlank {
            request.originalText
        }
        val polished = json.getString("translatedSomaliText")
        val notes = json.optString("meaningNotes", currentMeaningNotes)

        return PageTranslationResult(
            extractedSourceText = extracted,
            translatedSomaliText = polished,
            meaningNotes = notes
        )
    }

    override suspend fun extractGlossarySuggestions(
        pageText: String,
        existingTerms: List<GlossaryTermDoc>
    ): List<SuggestedGlossaryTerm> {
        if (pageText.isBlank()) return emptyList()

        val existingList = existingTerms.joinToString(", ") { it.sourceTerm }
        val prompt = buildString {
            appendLine("Ka soo saar ilaa 5 erey ama fikradood oo muhiim ah qoraalkan si loogu kaydiyo qaamuuska joogtada ah ee buugga.")
            if (existingList.isNotBlank()) {
                appendLine("Ha ku soo celin ereyadan mar hore ku jira qaamuuska: $existingList")
            }
            appendLine()
            appendLine("Qoraalka:")
            appendLine(pageText.take(4000))
        }

        val jsonString = runWithFallback(
            primary = primaryGlossaryModel,
            fallback = fallbackGlossaryModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) return emptyList()

        val json = JSONObject(jsonString)
        val termsArray = json.optJSONArray("terms") ?: return emptyList()
        val existingLower = existingTerms.map { it.sourceTerm.lowercase() }.toSet()

        return buildList {
            for (i in 0 until termsArray.length()) {
                val obj = termsArray.optJSONObject(i) ?: continue
                val source = obj.optString("sourceTerm").trim()
                val somali = obj.optString("somaliEquivalent").trim()
                val note = obj.optString("contextNote").trim()
                if (source.isNotBlank() && somali.isNotBlank() && source.lowercase() !in existingLower) {
                    add(
                        SuggestedGlossaryTerm(
                            sourceTerm = source,
                            somaliEquivalent = somali,
                            contextNote = note
                        )
                    )
                }
            }
        }
    }
}
