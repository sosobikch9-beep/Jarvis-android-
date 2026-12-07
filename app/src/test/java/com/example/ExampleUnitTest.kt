package com.example

import com.example.ai.GeminiRestClient
import com.example.ai.InvalidApiKeyException
import com.example.ai.ModelNotFoundException
import com.example.ai.OfflineException
import com.example.ai.QuotaExceededException
import com.example.ai.TimeoutException
import com.example.core.GeminiApiKeyStore
import com.example.core.SecurityHelper
import com.example.data.prefs.JarvisLanguage
import com.example.data.prefs.JarvisMode
import com.example.tools.ResearchAndUtilityService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ExampleUnitTest {

    @Test
    fun math_parser_evaluates_expressions_accurately() {
        val service = ResearchAndUtilityService()
        assertEquals(20.0, service.evaluateMath("(2 + 3) * 4").getOrThrow(), 0.001)
        assertEquals(8.0, service.evaluateMath("2^3").getOrThrow(), 0.001)
        assertEquals(15.5, service.evaluateMath("31 / 2").getOrThrow(), 0.001)
    }

    @Test
    fun unit_conversion_computes_expected_values() {
        val service = ResearchAndUtilityService()
        assertTrue(service.convertUnits(100.0, "C", "F").contains("212.00"))
        assertTrue(service.convertUnits(5.0, "km", "miles").contains("3.10"))
    }

    @Test
    fun security_pin_hashing_and_verification() {
        val hash = SecurityHelper.hashPin("4289")
        assertTrue(SecurityHelper.verifyPin("4289", hash))
        assertFalse(SecurityHelper.verifyPin("0000", hash))
        assertFalse(SecurityHelper.verifyPin("", ""))
        assertFalse(SecurityHelper.verifyPin("4289", ""))
    }

    @Test
    fun language_and_mode_enums_resolve_correctly() {
        assertEquals(JarvisLanguage.SPANISH, JarvisLanguage.fromCode("es"))
        assertEquals(JarvisLanguage.AUTO, JarvisLanguage.fromCode("auto"))
        assertEquals(JarvisMode.GAMING, JarvisMode.fromId("gaming"))
        assertEquals(JarvisMode.STEALTH, JarvisMode.fromId("stealth"))
    }

    @Test
    fun gemini_rest_error_parser_maps_invalid_key_quota_and_not_found() {
        val err401 = GeminiRestClient.parseHttpError(401, """{"error":{"status":"UNAUTHENTICATED","message":"Invalid authentication"}}""", "gemini-3-flash-preview")
        assertTrue(err401 is InvalidApiKeyException)

        val err400Key = GeminiRestClient.parseHttpError(400, """{"error":{"status":"INVALID_ARGUMENT","message":"API key not valid. Please pass a valid API key."}}""", "gemini-3-flash-preview")
        assertTrue(err400Key is InvalidApiKeyException)

        val err429 = GeminiRestClient.parseHttpError(429, """{"error":{"status":"RESOURCE_EXHAUSTED","message":"Quota exceeded"}}""", "gemini-3-flash-preview")
        assertTrue(err429 is QuotaExceededException)

        val err404 = GeminiRestClient.parseHttpError(404, """{"error":{"status":"NOT_FOUND","message":"Model not found"}}""", "gemini-3-flash-preview")
        assertTrue(err404 is ModelNotFoundException)
    }

    @Test
    fun gemini_rest_network_mapper_maps_offline_and_timeout() {
        assertTrue(GeminiRestClient.mapNetworkThrowable(UnknownHostException("offline")) is OfflineException)
        assertTrue(GeminiRestClient.mapNetworkThrowable(SocketTimeoutException("timed out")) is TimeoutException)
    }

    @Test
    fun api_key_sanitization_strips_whitespace_and_newlines() {
        assertEquals("sample-key-value", GeminiApiKeyStore.sanitizeKeyInput("  sample-key-value\r\n "))
    }
}
