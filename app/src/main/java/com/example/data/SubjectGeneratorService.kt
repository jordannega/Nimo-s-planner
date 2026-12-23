package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max

private const val TAG = "SubjectGenerator"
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

private val TOKYO_PALETTE_HEX = listOf(
    "#F7768E", // Red
    "#FF79C6", // Pink
    "#BB9AF7", // Purple
    "#7AA2F7", // Blue
    "#FF9E64", // Orange
    "#E0AF68", // Yellow
    "#9ECE6A", // Green
    "#7DCFFF"  // Cyan
)

data class GeneratedSection(
    val title: String,
    val tag: String,
    val colorHex: String,
    val side: MindMapSide,
    val note: String,
    val topics: List<String>
)

data class GeneratedSubjectPlan(
    val name: String,
    val subtitle: String,
    val accentHex: String,
    val sourceLabel: String,
    val sections: List<GeneratedSection>
)

class SubjectGeneratorService {

    private val subjectPlanSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(description = "Short subject name (1-40 chars), e.g. Physics, Biology, Linear Algebra"),
            "subtitle" to Schema.string(description = "Short scope label (1-30 chars), e.g. Ch. 1–8 or Mechanics"),
            "accentHex" to Schema.enumeration(
                values = TOKYO_PALETTE_HEX,
                description = "Primary accent hex color for the subject"
            ),
            "sections" to Schema.array(
                description = "4 to 10 ordered chapters/branches matching the user's mind map image or syllabus outline",
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Section/chapter title (1-80 chars), e.g. Ch 1 · Kinematics"),
                        "tag" to Schema.string(description = "Short hashtag pill (1-24 chars), e.g. #Strategy, #Week 1, #Ongoing"),
                        "colorHex" to Schema.enumeration(
                            values = TOKYO_PALETTE_HEX,
                            description = "Branch accent hex color"
                        ),
                        "side" to Schema.enumeration(
                            values = listOf("RIGHT", "LEFT"),
                            description = "Balanced mind map placement: put first half on RIGHT, second half on LEFT"
                        ),
                        "note" to Schema.string(description = "Concise focus summary or page range (max 300 chars). Empty string if none."),
                        "topics" to Schema.array(
                            items = Schema.string(description = "Specific subtopic/lesson title (1-140 chars)"),
                            description = "3 to 15 ordered subtopics in this section"
                        )
                    ),
                    optionalProperties = listOf("note")
                )
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = subjectPlanSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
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
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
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
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun generateSubjectPlan(
        subjectHint: String,
        subtitleHint: String,
        outlineText: String,
        imageBitmap: Bitmap?
    ): Result<GeneratedSubjectPlan> {
        return try {
            val sourceLabel = when {
                imageBitmap != null && outlineText.isNotBlank() -> "Mind Map + Outline"
                imageBitmap != null -> "Mind Map Image"
                outlineText.contains("#") || outlineText.contains("\n") -> "Syllabus / Outline"
                else -> "Topic Plan"
            }

            val instruction = buildString {
                appendLine("You are building a structured study plan modeled after a Calculus Ch. 1-6 study tracker and mind map.")
                appendLine("Rules:")
                appendLine("- Extract EVERY chapter, branch, and subtopic accurately if an image (mind map, diagram, or table of contents) or Markdown/syllabus outline is provided.")
                appendLine("- If only a subject name or brief prompt is given, design a thorough, textbook-quality 6 to 8 section study plan including a '#Strategy' section ('How to Study') and an '#Ongoing' section ('Self-Check & Review') plus numbered chapters tagged '#Week 1', '#Week 2', etc.")
                appendLine("- Format chapter titles cleanly like 'Ch 1 · Kinematics' or match the source branch names.")
                appendLine("- Keep section count between 2 and 10, and each section's topics between 1 and 25.")
                appendLine("- Balance 'side' evenly: put the first half of sections on 'RIGHT' and the second half on 'LEFT'.")
                appendLine("- Give each section a concise focus 'note' (like page range or exam focus) under 240 chars.")
                appendLine("- Choose vibrant hex colors exclusively from the allowed Tokyo Night enum.")
                if (subjectHint.isNotBlank()) {
                    appendLine("Preferred Subject Name: ${subjectHint.trim().take(40)}")
                }
                if (subtitleHint.isNotBlank()) {
                    appendLine("Preferred Subtitle/Scope: ${subtitleHint.trim().take(30)}")
                }
                if (outlineText.isNotBlank()) {
                    appendLine("User Input (outline, syllabus, chapters, or notes):")
                    appendLine(outlineText.trim().take(12_000))
                }
            }

            val promptContent = content {
                if (imageBitmap != null) {
                    image(imageBitmap)
                }
                text(instruction)
            }

            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(promptContent).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty response. Please try again."))
            }

            val parsed = parsePlanJson(
                rawJson = jsonString,
                fallbackName = subjectHint,
                fallbackSubtitle = subtitleHint,
                sourceLabel = sourceLabel
            )
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Subject generation timed out after fallback", e)
            Result.failure(Exception("Generation timed out. Try a shorter outline or smaller image and retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate subject study plan", e)
            Result.failure(e)
        }
    }

    private fun parsePlanJson(
        rawJson: String,
        fallbackName: String,
        fallbackSubtitle: String,
        sourceLabel: String
    ): GeneratedSubjectPlan {
        val json = JSONObject(rawJson)
        val name = fallbackName.trim().ifBlank {
            json.optString("name", "Study Plan")
        }.trim().take(40).ifBlank { "Study Plan" }

        val subtitle = fallbackSubtitle.trim().ifBlank {
            json.optString("subtitle", "Custom Plan")
        }.trim().take(30).ifBlank { "Custom Plan" }

        val accentHex = sanitizeHex(json.optString("accentHex"), TOKYO_PALETTE_HEX[3])
        val sectionsArr = json.optJSONArray("sections")
            ?: throw IllegalStateException("Generated plan had no sections.")

        val sections = mutableListOf<GeneratedSection>()
        val count = sectionsArr.length().coerceAtMost(12)
        for (i in 0 until count) {
            val obj = sectionsArr.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim().take(80)
            if (title.isBlank()) continue
            val rawTag = obj.optString("tag").trim().ifBlank { "#Week ${i + 1}" }
            val tag = (if (rawTag.startsWith("#")) rawTag else "#$rawTag").take(24)
            val colorHex = sanitizeHex(obj.optString("colorHex"), TOKYO_PALETTE_HEX[i % TOKYO_PALETTE_HEX.size])
            val side = if (obj.optString("side").equals("LEFT", ignoreCase = true)) {
                MindMapSide.LEFT
            } else {
                MindMapSide.RIGHT
            }
            val note = obj.optString("note", "").trim().take(400)
            val topicsArr = obj.optJSONArray("topics")
            val topics = mutableListOf<String>()
            if (topicsArr != null) {
                for (j in 0 until topicsArr.length().coerceAtMost(40)) {
                    val t = topicsArr.optString(j).trim().take(180)
                    if (t.isNotBlank()) topics.add(t)
                }
            }
            if (topics.isEmpty()) topics.add("Core concepts & practice")
            sections.add(
                GeneratedSection(
                    title = title,
                    tag = tag,
                    colorHex = colorHex,
                    side = side,
                    note = note,
                    topics = topics
                )
            )
        }

        if (sections.isEmpty()) {
            throw IllegalStateException("No valid chapters could be extracted. Try adding a clearer image or outline.")
        }

        // Guarantee balanced left/right layout if model put everything on one side
        val balanced = if (sections.size >= 2 &&
            (sections.all { it.side == MindMapSide.RIGHT } || sections.all { it.side == MindMapSide.LEFT })
        ) {
            val mid = (sections.size + 1) / 2
            sections.mapIndexed { idx, s ->
                s.copy(side = if (idx < mid) MindMapSide.RIGHT else MindMapSide.LEFT)
            }
        } else {
            sections
        }

        return GeneratedSubjectPlan(
            name = name,
            subtitle = subtitle,
            accentHex = accentHex,
            sourceLabel = sourceLabel,
            sections = balanced
        )
    }

    private fun sanitizeHex(raw: String?, fallback: String): String {
        val candidate = raw?.trim().orEmpty()
        return if (candidate.matches(Regex("^#[0-9A-Fa-f]{6}$"))) candidate.uppercase() else fallback
    }

    companion object {
        /** Decodes and downsamples a Photo Picker URI to a compact Bitmap safe for inline Gemini vision (<2MB). */
        suspend fun loadScaledBitmap(context: Context, uri: Uri, maxEdgePx: Int = 1440): Bitmap? =
            withContext(Dispatchers.IO) {
                try {
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, boundsOpts)
                    } ?: return@withContext null

                    val largest = max(boundsOpts.outWidth, boundsOpts.outHeight)
                    if (largest <= 0) return@withContext null

                    var sampleSize = 1
                    while (largest / sampleSize > maxEdgePx) {
                        sampleSize *= 2
                    }

                    val decodeOpts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, decodeOpts)
                    } ?: return@withContext null

                    val currentMax = max(decoded.width, decoded.height)
                    if (currentMax > maxEdgePx) {
                        val ratio = maxEdgePx.toFloat() / currentMax.toFloat()
                        val w = (decoded.width * ratio).toInt().coerceAtLeast(1)
                        val h = (decoded.height * ratio).toInt().coerceAtLeast(1)
                        Bitmap.createScaledBitmap(decoded, w, h, true).also {
                            if (it != decoded) decoded.recycle()
                        }
                    } else {
                        decoded
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to decode picked image", e)
                    null
                }
            }
    }
}
