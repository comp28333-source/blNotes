package com.blnotes.app.security
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.*
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest
import kotlin.math.abs

object SecurityManager {
    private fun javaHash(s: String): Int { var h = 0; for (c in s) h = (h shl 5) - h + c.code; return h }
    private fun djb2(s: String): Int { var h = 5381; for (c in s) h = (h shl 5) + h + c.code; return h }
    private fun fnv1a(s: String): Int { var h = 0x811c9dc5.toInt(); for (c in s) h = (h xor c.code) * 0x01000193; return h }
    private fun dead1(s: String): Int { var h = 0xdeadbeefL.toInt(); for (c in s) h = (h xor c.code) * 0x41c6ce57; return h }
    private fun dead2(s: String): Int { var h = 0xdeadbeefL.toInt(); for (c in s) h = ((h shl 5) - h + c.code) xor 0x41c6ce57; return h }
    private fun dead3(s: String): Int { var h = 0xdeadbeefL.toInt(); for (c in s) h = (h * 0x41c6ce57) + c.code; return h }
    private fun cyrbPair(s: String, finalize: Boolean): Pair<Int, Int> {
        var h1 = 0xdeadbeefL.toInt(); var h2 = 0x41c6ce57
        for (c in s) { h1 = (h1 xor c.code) * 2654435761L.toInt(); h2 = (h2 xor c.code) * 1597334677 }
        if (finalize) {
            h1 = ((h1 ushr 16) xor h1) * 2246822507L.toInt(); h1 = h1 xor (((h2 ushr 13) xor h2) * 3266489909L.toInt())
            h2 = ((h2 ushr 16) xor h2) * 2246822507L.toInt(); h2 = h2 xor (((h1 ushr 13) xor h1) * 3266489909L.toInt())
        }
        return h1 to h2
    }
    private fun dead4(s: String): List<Int> {
        var h1 = 0xdeadbeefL.toInt() xor s.length; var h2 = 0x41c6ce57 xor s.length
        for (c in s) { h1 = (h1 xor c.code) * 2654435761L.toInt(); h2 = (h2 xor c.code) * 1597334677 }
        val o1 = (((h1 ushr 16) xor h1) * 2246822507L.toInt()) xor (((h2 ushr 13) xor h2) * 3266489909L.toInt())
        val o2 = (((h2 ushr 16) xor h2) * 2246822507L.toInt()) xor (((h1 ushr 13) xor h1) * 3266489909L.toInt())
        var x = 0xdeadbeefL.toInt(); for (c in s) x = (x shl 5) - x + c.code
        return listOf(o1, o2, o1 xor o2, x xor 0x41c6ce57)
    }
    private fun allForms(h: Int) = listOf(
        Integer.toUnsignedString(h, 36), h.toString(36), abs(h).toString(36),
        Integer.toHexString(h), Integer.toHexString(h).padStart(8, '0'), h.toString(16),
        abs(h).toString(16), abs(h).toString(16).padStart(8, '0'), h.toString(), Integer.toUnsignedString(h)
    )
    fun hashPin(pin: String): String = if (pin.isEmpty()) "" else Integer.toUnsignedString(cyrbPair(pin, true).first, 36)
    fun verifyPin(pin: String, stored: String): Boolean {
        val target = stored.trim(); if (target.isEmpty()) return true; if (pin.isEmpty()) return false
        val (f1, f2) = cyrbPair(pin, true); val (r1, r2) = cyrbPair(pin, false)
        val cyrb53 = (4294967296L * (f2 and 2097151) + (f1.toLong() and 0xFFFFFFFFL)).toString(36)
        val sha = MessageDigest.getInstance("SHA-256").digest(pin.toByteArray()).joinToString("") { "%02x".format(it) }
        val ccat = listOf(Integer.toUnsignedString(f1,36)+Integer.toUnsignedString(f2,36), Integer.toUnsignedString(f2,36)+Integer.toUnsignedString(f1,36))
        val ints = listOf(f1, f2, f1 xor f2, r1, r2, r1 xor r2, javaHash(pin), djb2(pin), fnv1a(pin), dead1(pin), dead2(pin), dead3(pin)) + dead4(pin)
        return cyrb53.equals(target, true) || ccat.any { it.equals(target, true) } || sha.equals(target, true) || ints.flatMap(::allForms).any { it.equals(target, true) }
    }
    fun canUseBiometrics(a: FragmentActivity) =
        BiometricManager.from(a).canAuthenticate(BIOMETRIC_STRONG or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
    fun authenticate(a: FragmentActivity, title: String, onOk: () -> Unit, onErr: (String) -> Unit) {
        val prompt = BiometricPrompt(a, ContextCompat.getMainExecutor(a), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) { onOk() }
            override fun onAuthenticationError(c: Int, m: CharSequence) { onErr(m.toString()) }
        })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(title)
            .setSubtitle("Подтвердите доступ в blNotes").setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL).build())
    }
}
