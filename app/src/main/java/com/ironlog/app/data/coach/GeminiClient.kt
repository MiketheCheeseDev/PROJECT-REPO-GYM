package com.ironlog.app.data.coach

import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
const val DEFAULT_COACH_MODEL = "gemini-3.8-flash"

private const val MaxOutputTokens = 8192
private const val ModelPageSize = 1000
private const val MaxModelPages = 10
private const val KeyHeader = "x-goog-api-key"

enum class ChatRole { USER, MODEL }

data class ChatTurn(val role: ChatRole, val text: String)

data class CoachReply(val text: String, val inputTokens: Int, val outputTokens: Int, val truncated: Boolean)

/** Why a question got no answer. The message is for logs; the screen words each case itself. */
sealed class CoachError(message: String) : Exception(message) {
    object MissingKey : CoachError("No API key saved")
    object InvalidKey : CoachError("API key rejected")
    object RateLimited : CoachError("Rate limit reached")
    object Offline : CoachError("Network unreachable")
    object Timeout : CoachError("Answer took too long")
    object KeyNotSaved : CoachError("Key could not be stored")
    object EmptyAnswer : CoachError("Answer had no text")
    class UnknownModel(val model: String) : CoachError("Model not available: $model")
    class Blocked(val reason: String) : CoachError("Blocked: $reason")
    class Server(val code: Int, val detail: String) : CoachError("HTTP $code: $detail")
}

private val BlockReasons = setOf("SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "SPII", "RECITATION")

/**
 * Google's Gemini API over plain REST: one generateContent call per question, and the list of
 * models a key can use. The key travels in a header, never in the URL.
 */
class GeminiClient(private val transport: HttpTransport, private val baseUrl: String = GEMINI_BASE_URL) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    /** With a [schema], the answer is JSON that follows it (Gemini's structured output). */
    suspend fun generate(
        apiKey: String,
        model: String,
        system: String,
        turns: List<ChatTurn>,
        schema: JsonObject? = null,
        maxOutputTokens: Int = MaxOutputTokens,
    ): CoachReply {
        val request = GenerateRequest(
            systemInstruction = Content(parts = listOf(Part(text = system))),
            contents = turns.map { Content(role = if (it.role == ChatRole.USER) "user" else "model", parts = listOf(Part(text = it.text))) },
            generationConfig = GenerationConfig(
                maxOutputTokens = maxOutputTokens,
                responseMimeType = schema?.let { "application/json" },
                responseJsonSchema = schema,
            ),
        )
        val response = call(HttpRequest("POST", "$baseUrl/models/$model:generateContent", mapOf(KeyHeader to apiKey), json.encodeToString(request)))
        if (response.code == 404) throw CoachError.UnknownModel(model)
        val body = decode<GenerateResponse>(response)

        body.promptFeedback?.blockReason?.let { throw CoachError.Blocked(it) }
        val candidate = body.candidates.firstOrNull()
        val text = candidate?.content?.parts.orEmpty().filter { it.thought != true }.mapNotNull { it.text }.joinToString("")
        if (text.isBlank()) {
            val reason = candidate?.finishReason
            if (reason in BlockReasons) throw CoachError.Blocked(reason!!)
            throw CoachError.EmptyAnswer
        }
        val usage = body.usageMetadata ?: Usage()
        return CoachReply(
            text = text,
            inputTokens = usage.promptTokenCount,
            outputTokens = usage.candidatesTokenCount + usage.thoughtsTokenCount,
            truncated = candidate?.finishReason == "MAX_TOKENS",
        )
    }

    /** Gemini models the key can call generateContent on, without the "models/" prefix. */
    suspend fun listModels(apiKey: String): List<String> {
        val names = mutableListOf<String>()
        var token: String? = null
        repeat(MaxModelPages) {
            val page = token?.let { "&pageToken=" + URLEncoder.encode(it, "UTF-8") }.orEmpty()
            val response = call(HttpRequest("GET", "$baseUrl/models?pageSize=$ModelPageSize$page", mapOf(KeyHeader to apiKey), null))
            val list = decode<ModelList>(response)
            names += list.models
                .filter { "generateContent" in it.supportedGenerationMethods }
                .map { it.name.removePrefix("models/") }
                .filter { it.startsWith("gemini") }
            token = list.nextPageToken?.takeIf { it.isNotBlank() } ?: return names
        }
        return names
    }

    private suspend fun call(request: HttpRequest): HttpResponse {
        val response = try {
            transport.send(request)
        } catch (e: SocketTimeoutException) {
            throw CoachError.Timeout
        } catch (e: IOException) {
            throw CoachError.Offline
        }
        if (response.code in 200..299 || response.code == 404) return response
        val message = errorMessage(response.body)
        throw when {
            response.code == 400 && message.contains("API key", ignoreCase = true) -> CoachError.InvalidKey
            response.code == 401 || response.code == 403 -> CoachError.InvalidKey
            response.code == 429 -> CoachError.RateLimited
            else -> CoachError.Server(response.code, message)
        }
    }

    private inline fun <reified T> decode(response: HttpResponse): T {
        if (response.code !in 200..299) throw CoachError.Server(response.code, errorMessage(response.body))
        return try {
            json.decodeFromString<T>(response.body)
        } catch (e: SerializationException) {
            throw CoachError.Server(response.code, "Unreadable answer")
        } catch (e: IllegalArgumentException) {
            throw CoachError.Server(response.code, "Unreadable answer")
        }
    }

    private fun errorMessage(body: String): String =
        runCatching { json.decodeFromString<ApiErrorBody>(body).error?.message }.getOrNull().orEmpty()
}

@Serializable private data class Part(val text: String? = null, val thought: Boolean? = null)

@Serializable private data class Content(val role: String? = null, val parts: List<Part> = emptyList())

@Serializable
private data class GenerationConfig(
    val maxOutputTokens: Int,
    val responseMimeType: String? = null,
    val responseJsonSchema: JsonObject? = null,
)

@Serializable
private data class GenerateRequest(val systemInstruction: Content, val contents: List<Content>, val generationConfig: GenerationConfig)

@Serializable private data class Candidate(val content: Content? = null, val finishReason: String? = null)

@Serializable private data class PromptFeedback(val blockReason: String? = null)

@Serializable
private data class Usage(val promptTokenCount: Int = 0, val candidatesTokenCount: Int = 0, val thoughtsTokenCount: Int = 0)

@Serializable
private data class GenerateResponse(
    val candidates: List<Candidate> = emptyList(),
    val promptFeedback: PromptFeedback? = null,
    val usageMetadata: Usage? = null,
)

@Serializable private data class ApiError(val code: Int = 0, val message: String = "", val status: String = "")

@Serializable private data class ApiErrorBody(val error: ApiError? = null)

@Serializable private data class ModelInfo(val name: String = "", val supportedGenerationMethods: List<String> = emptyList())

@Serializable private data class ModelList(val models: List<ModelInfo> = emptyList(), val nextPageToken: String? = null)
