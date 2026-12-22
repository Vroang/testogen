package com.testogen.app.ai

import com.testogen.app.data.db.AiRequestDao
import com.testogen.app.data.db.AiRequestEntity
import com.testogen.app.data.db.AiSpend
import com.testogen.app.data.prefs.ApiKeys
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.UnknownHostException

/** Выбор между DeepSeek и OpenRouter и понятные ошибки. Сети нет: ответы подставляет перехватчик OkHttp. */
class AiClientTest {
    private class Keys(deepSeek: String, openRouter: String) : ApiKeys {
        override val deepSeekKey = flowOf(deepSeek)
        override val openRouterKey = flowOf(openRouter)
    }

    private class Log : AiRequestDao {
        val entries = mutableListOf<AiRequestEntity>()
        override suspend fun insert(entry: AiRequestEntity): Long { entries += entry; return entries.size.toLong() }
        override fun observeLatest(limit: Int): Flow<List<AiRequestEntity>> = flowOf(entries)
        override fun observeSpendSince(since: Long): Flow<AiSpend> = error("не нужно")
        override suspend fun deleteOlderThan(before: Long) = Unit
    }

    private val log = Log()
    private val hosts = mutableListOf<String>()
    private val bodies = mutableListOf<JsonObject>()

    /** [answer] по адресу сервера даёт код и тело ответа (или бросает ошибку сети). */
    private fun client(deepSeek: String, openRouter: String, answer: (host: String) -> Pair<Int, String>): AiClient {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            hosts += request.url.host
            request.body?.let { b -> bodies += Json.parseToJsonElement(Buffer().also(b::writeTo).readUtf8()).jsonObject }
            val (code, text) = answer(request.url.host)
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("test")
                .body(text.toResponseBody("application/json".toMediaType())).build()
        }.build()
        return AiClient(http, Keys(deepSeek, openRouter), log)
    }

    private val request = ChatRequest("topic", "system", "user", 100)
    private val ok = """{"choices":[{"message":{"content":"{}"},"finish_reason":"stop"}],"usage":{"prompt_tokens":10,"completion_tokens":5,"cost":0.0042}}"""

    private fun errorOf(ai: AiClient): AiException {
        try {
            runBlocking { ai.complete(request) }
        } catch (e: AiException) {
            return e
        }
        fail("ожидалась ошибка")
        error("")
    }

    @Test
    fun rejectedOpenRouterKeyWithoutDeepSeekAsksForDeepSeekKey() {
        for (code in listOf(401, 403)) {
            val e = errorOf(client("", "old") { code to """{"error":{"message":"User not found."}}""" })
            assertTrue(e.message!!, "Откройте «Настройки» и вставьте ключ DeepSeek" in e.message!!)
            assertFalse(e.retryable)
        }
    }

    @Test
    fun rejectedDeepSeekKeyIsShownAsIs() {
        val e = errorOf(client("bad", "good") { 401 to "{}" })
        assertEquals("Ключ DeepSeek не подходит — проверьте его в настройках", e.message)
        assertEquals(listOf("api.deepseek.com"), hosts)
    }

    @Test
    fun switchesToOpenRouterWhenDeepSeekIsUnavailable() {
        val failures = listOf<() -> Pair<Int, String>>({ 503 to "" }, { 402 to "{}" }, { throw UnknownHostException() })
        for (failure in failures) {
            hosts.clear()
            val ai = client("ds", "or") { host -> if (host == "api.deepseek.com") failure() else 200 to ok }
            val result = runBlocking { ai.complete(request) }
            assertEquals(Provider.OPENROUTER, result.provider)
            assertEquals(0.0042, result.costUsd, 1e-9)
            assertEquals(listOf("api.deepseek.com", "openrouter.ai"), hosts)
        }
        assertEquals(listOf("error", "ok"), log.entries.takeLast(2).map { it.status })
    }

    @Test
    fun bothUnavailableKeepsBothReasons() {
        val e = errorOf(client("ds", "or") { host -> if (host == "api.deepseek.com") 503 to "" else 401 to "{}" })
        assertTrue(e.message!!, "Сервер DeepSeek перегружен" in e.message!! && "Ключ OpenRouter не подходит" in e.message!!)
    }

    @Test
    fun openRouterPrefersDeepSeekButAllowsOthers() {
        runBlocking { client("", "or") { 200 to ok }.complete(request) }
        val body = bodies.single()
        assertEquals("deepseek/deepseek-v4.1-flash-1214", body["model"]!!.jsonPrimitive.content)
        val provider = body["provider"]!!.jsonObject
        assertEquals(listOf("deepseek"), provider["order"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertTrue(provider["allow_fallbacks"]!!.jsonPrimitive.boolean)
        assertFalse(body["reasoning"]!!.jsonObject["enabled"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun deepSeekRequestHasNoOpenRouterFields() {
        runBlocking { client("ds", "") { 200 to ok }.complete(request) }
        assertEquals("deepseek-flash", bodies.single()["model"]!!.jsonPrimitive.content)
        assertNull(bodies.single()["provider"])
    }
}
