package com.blnotes.app.security
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.*
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

object SecurityManager {
    fun hashPin(pin: String): String {
        if (pin.isEmpty()) return ""
        var h = 0
        for (ch in pin) { h = (h shl 5) - h + ch.code }
        return Integer.toHexString(h)
    }
    fun canUseBiometrics(activity: FragmentActivity): Boolean =
        BiometricManager.from(activity).canAuthenticate(BIOMETRIC_STRONG or DEVICE_CREDENTIAL) ==
            BiometricManager.BIOMETRIC_SUCCESS
    fun authenticate(activity: FragmentActivity, title: String, onOk: () -> Unit, onErr: (String) -> Unit) {
        val ex = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(activity, ex, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(res: BiometricPrompt.AuthenticationResult) { onOk() }
            override fun onAuthenticationError(code: Int, msg: CharSequence) { onErr(msg.toString()) }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title).setSubtitle("Подтвердите доступ в blNotes")
            .setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL).build()
        prompt.authenticate(info)
    }
}
