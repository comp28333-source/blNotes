package com.blnotes.app.security
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.*
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

object SecurityManager {
    fun hashPin(str: String): String {
        if (str.isEmpty()) return ""
        var h1 = 0xdeadbeefL.toInt() xor str.length; var h2 = 0x41c6ce57 xor str.length
        for (i in str.indices) {
            val ch = str[i].code
            h1 = (h1 xor ch) * 2654435761L.toInt(); h2 = (h2 xor ch) * 1597334677
        }
        h1 = (((h1 ushr 16) xor h1) * 2246822507L.toInt()) xor (((h2 ushr 13) xor h2) * 3266489909L.toInt())
        h2 = (((h2 ushr 16) xor h2) * 2246822507L.toInt()) xor (((h1 ushr 13) xor h1) * 3266489909L.toInt())
        return (4294967296L * (2097151 and h2) + (h1.toLong() and 0xFFFFFFFFL)).toString(36)
    }
    fun verifyPin(pin: String, stored: String): Boolean {
        val target = stored.trim(); if (target.isEmpty()) return true
        val p = pin.trim(); if (p.isEmpty()) return false
        return hashPin(p).equals(target, true) || hashPin(pin).equals(target, true)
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
