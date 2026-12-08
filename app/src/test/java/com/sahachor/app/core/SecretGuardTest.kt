package com.sahachor.app.core

import org.junit.Assert.*
import org.junit.Test

class SecretGuardTest {
    @Test fun passwordsAndSecretsAreCaught() {
        assertTrue(SecretGuard.looksSecret("*Lamia101476#\nএইটা মনে রাখো ভল্টে রাখো। এইটা টিন এর পাসওয়ার্ড"))
        assertTrue(SecretGuard.looksSecret("my wifi password is abc"))
        assertTrue(SecretGuard.looksSecret("OTP 4821"))
        assertTrue(SecretGuard.looksSecret("Xy9#kLm2qP"))
        assertTrue(SecretGuard.looksSecret("কার্ড 4111 1111 1111 1111"))
    }

    @Test fun ordinaryMessagesPass() {
        assertFalse(SecretGuard.looksSecret("কাল সকাল ৯টায় মিটিংয়ের রিমাইন্ডার দাও"))
        assertFalse(SecretGuard.looksSecret("https://Example.com/Path?Id=42&Q=Ab এই লিংকটা পড়ো"))
        assertFalse(SecretGuard.looksSecret("Hello World 2026."))
        assertFalse(SecretGuard.looksSecret("ফোন 01712345678 আর 1234 5678 9012 3456"))
    }
}
