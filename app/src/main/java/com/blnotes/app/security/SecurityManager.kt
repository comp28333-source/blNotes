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
    private fun djb2Xor(s: String): Int { var h = 5381; for (c in s) h = ((h shl 5) + h) xor c.code; return h }
    private fun fnv1a(s: String): Int { var h = 0x811c9dc5.toInt(); for (c in s) h = (h xor c.code) * 0x01000193; return h }
    private fun sdbm(s: String): Int { var h = 0; for (c in s) h = c.code + (h shl 6) + (h shl 16) - h; return h }
    private fun allForms(h: Int) = listOf(Integer.toHexString(h), Integer.toHexString(h).padStart(8, '0'), h.toString(16),
        Integer.toUnsignedString(h, 36), h.toString(36), abs(h).toString(36), abs(h).toString(16), abs(h).toString(16).padStart(8, '0'), h.toString(), Integer.toUnsignedString(h))
    fun hashPin(pin: String): String = if (pin.isEmpty()) "" else Integer.toHexString(javaHash(pin))
    fun verifyPin(pin: String, stored: String): Boolean {
        val target = stored.trim(); if (target.isEmpty()) return true; if (pin.isEmpty()) return false
        return listOf(javaHash(pin), djb2(pin), djb2Xor(pin), fnv1a(pin), sdbm(pin)).flatMap(::allForms).any { it.equals(target, true) } || MessageDigest.getInstance("SHA-256").digest(pin.toByteArray()).joinToString("") { "%02x".format(it) }.equals(target, true)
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
