package com.ironlog.app.data.coach

import java.io.IOException

/** Records every request and answers from a queue; an [IOException] in the queue is thrown instead. */
class FakeTransport : HttpTransport {
    val requests = mutableListOf<HttpRequest>()
    private val answers = ArrayDeque<Any>()

    fun reply(code: Int, body: String) = apply { answers.addLast(HttpResponse(code, body)) }
    fun fail(error: IOException = IOException("offline")) = apply { answers.addLast(error) }

    override suspend fun send(request: HttpRequest): HttpResponse {
        requests += request
        return when (val next = answers.removeFirstOrNull() ?: error("No answer queued for ${request.url}")) {
            is IOException -> throw next
            else -> next as HttpResponse
        }
    }
}

/** A generateContent answer with [text] split over its parts. */
fun geminiAnswer(
    vararg parts: String,
    finishReason: String = "STOP",
    prompt: Int = 100,
    candidates: Int = 20,
    thoughts: Int = 0,
): String {
    val json = parts.joinToString(",") { "{\"text\":${kotlinx.serialization.json.JsonPrimitive(it)}}" }
    return """
        {"candidates":[{"content":{"role":"model","parts":[$json]},"finishReason":"$finishReason","index":0}],
         "usageMetadata":{"promptTokenCount":$prompt,"candidatesTokenCount":$candidates,"thoughtsTokenCount":$thoughts,"totalTokenCount":${prompt + candidates + thoughts}},
         "modelVersion":"x"}
    """.trimIndent()
}
