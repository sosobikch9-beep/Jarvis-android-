package com.example

import com.example.core.SecurityHelper
import com.example.data.prefs.JarvisLanguage
import com.example.data.prefs.JarvisMode
import com.example.tools.ResearchAndUtilityService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
