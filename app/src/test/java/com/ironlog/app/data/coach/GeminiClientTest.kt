package com.ironlog.app.data.coach

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.SocketTimeoutException

class GeminiClientTest {
    private val transport = FakeTransport()
    private val client = GeminiClient(transport, baseUrl = "https://example.test/v1beta")
    private val turns = listOf(
        ChatTurn(ChatRole.USER, "How is my bench?"),
        ChatTurn(ChatRole.MODEL, "Up 5 kg."),
        ChatTurn(ChatRole.USER, "And squat?"),
    )

    private fun ask(): CoachReply = runBlocking { client.generate("key-123", "gemini-3.8-flash", "SYSTEM", turns) }

    private inline fun <reified E : CoachError> assertThrows(block: () -> Unit): E {
        try {
            block()
        } catch (e: CoachError) {
            if (e is E) return e
            fail("Expected ${E::class.simpleName}, got ${e::class.simpleName}")
        }
        fail("Expected ${E::class.simpleName}, nothing was thrown")
        error("unreachable")
    }

    @Test fun sendsKeyInHeaderAndModelInUrl() {
        transport.reply(200, geminiAnswer("ok"))
        ask()
        val request = transport.requests.single()
        assertEquals("POST", request.method)
        assertEquals("https://example.test/v1beta/models/gemini-3.8-flash:generateContent", request.url)
        assertEquals("key-123", request.headers["x-goog-api-key"])
        assertFalse(request.url.contains("key-123"))
    }

    @Test fun requestHasSystemInstructionAndRoles() {
        transport.reply(200, geminiAnswer("ok"))
        ask()
        val body = Json.parseToJsonElement(transport.requests.single().body!!).jsonObject
        val system = body["systemInstruction"]!!.jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertEquals("SYSTEM", system)
        val roles = body["contents"]!!.jsonArray.map { it.jsonObject["role"]!!.jsonPrimitive.content }
        assertEquals(listOf("user", "model", "user"), roles)
        val last = body["contents"]!!.jsonArray[2].jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertEquals("And squat?", last)
        assertEquals(8192, body["generationConfig"]!!.jsonObject["maxOutputTokens"]!!.jsonPrimitive.int)
    }

    @Test fun parsesTextJoiningPartsAndSkippingThoughts() {
        transport.reply(
            200,
            """
            {"candidates":[{"content":{"role":"model","parts":[
               {"text":"x","thought":true},{"text":"Hello "},{"text":"there"}]},"finishReason":"STOP"}],
             "usageMetadata":{"promptTokenCount":1,"candidatesTokenCount":1,"totalTokenCount":2}}
            """.trimIndent(),
        )
        assertEquals("Hello there", ask().text)
    }

    @Test fun reportsTokenUsage() {
        transport.reply(200, geminiAnswer("ok", prompt = 1200, candidates = 300, thoughts = 100))
        val reply = ask()
        assertEquals(1200, reply.inputTokens)
        assertEquals(400, reply.outputTokens)
    }

    @Test fun maxTokensMarksTruncated() {
        transport.reply(200, geminiAnswer("Half an ans", finishReason = "MAX_TOKENS"))
        val reply = ask()
        assertTrue(reply.truncated)
        assertEquals("Half an ans", reply.text)
    }

    @Test fun blockedPromptThrowsBlocked() {
        transport.reply(200, """{"promptFeedback":{"blockReason":"SAFETY"},"usageMetadata":{"promptTokenCount":5,"totalTokenCount":5}}""")
        val e = assertThrows<CoachError.Blocked> { ask() }
        assertEquals("SAFETY", e.reason)
    }

    @Test fun invalidKeyThrowsInvalidKey() {
        transport.reply(
            400,
            """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT"}}""",
        )
        assertThrows<CoachError.InvalidKey> { ask() }
    }

    @Test fun rateLimitThrowsRateLimited() {
        transport.reply(429, """{"error":{"code":429,"message":"Resource has been exhausted","status":"RESOURCE_EXHAUSTED"}}""")
        assertThrows<CoachError.RateLimited> { ask() }
    }

    @Test fun unknownModelThrowsUnknownModel() {
        transport.reply(404, """{"error":{"code":404,"message":"models/gemini-3.8-flash is not found","status":"NOT_FOUND"}}""")
        val e = assertThrows<CoachError.UnknownModel> { ask() }
        assertEquals("gemini-3.8-flash", e.model)
    }

    @Test fun serverErrorKeepsCodeAndMessage() {
        transport.reply(500, """{"error":{"code":500,"message":"Internal error encountered.","status":"INTERNAL"}}""")
        val e = assertThrows<CoachError.Server> { ask() }
        assertEquals(500, e.code)
        assertEquals("Internal error encountered.", e.detail)
    }

    @Test fun schemaGoesIntoGenerationConfig() {
        transport.reply(200, geminiAnswer("{}"))
        val schema = buildJsonObject { put("type", JsonPrimitive("object")) }
        runBlocking { client.generate("key-123", "gemini-3.8-flash", "SYSTEM", turns, schema = schema, maxOutputTokens = 16384) }
        val config = Json.parseToJsonElement(transport.requests.single().body!!).jsonObject["generationConfig"]!!.jsonObject
        assertEquals("application/json", config["responseMimeType"]!!.jsonPrimitive.content)
        assertEquals(schema, config["responseJsonSchema"])
        assertEquals(16384, config["maxOutputTokens"]!!.jsonPrimitive.int)
    }

    @Test fun noSchemaSendsNoMimeType() {
        transport.reply(200, geminiAnswer("ok"))
        ask()
        val config = Json.parseToJsonElement(transport.requests.single().body!!).jsonObject["generationConfig"]!!.jsonObject
        assertEquals(setOf("maxOutputTokens"), config.keys)
    }

    @Test fun timeoutIsNotOffline() {
        transport.fail(SocketTimeoutException("Read timed out"))
        assertThrows<CoachError.Timeout> { ask() }
    }

    @Test fun networkFailureThrowsOffline() {
        transport.fail()
        assertThrows<CoachError.Offline> { ask() }
    }

    @Test fun listModelsFiltersToGenerateContentAndFollowsPages() {
        transport.reply(
            200,
            """
            {"models":[
              {"name":"models/gemini-a","displayName":"A","supportedGenerationMethods":["generateContent","countTokens"]},
              {"name":"models/embedding-x","supportedGenerationMethods":["embedContent"]}],
             "nextPageToken":"p2"}
            """.trimIndent(),
        )
        transport.reply(200, """{"models":[{"name":"models/gemini-b","supportedGenerationMethods":["generateContent"]}]}""")

        val models = runBlocking { client.listModels("key-123") }

        assertEquals(listOf("gemini-a", "gemini-b"), models)
        assertEquals("GET", transport.requests[0].method)
        assertEquals("key-123", transport.requests[0].headers["x-goog-api-key"])
        assertTrue(transport.requests[1].url, transport.requests[1].url.contains("pageToken=p2"))
    }
}
