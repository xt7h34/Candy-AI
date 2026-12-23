package com.candyai

import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal

/** Chats that open only after the phone's fingerprint or screen lock. Protection on this phone, not encryption on the server. */
object ChatLock {
    val supported = Build.VERSION.SDK_INT >= 29
    private fun sp() = Store.context().getSharedPreferences("candy_chat_lock", android.content.Context.MODE_PRIVATE)
    fun locked(id: String): Boolean = sp().getBoolean(id, false)
    fun set(id: String, on: Boolean) = sp().edit().apply { if (on) putBoolean(id, true) else remove(id) }.apply()

    fun ask(onPass: () -> Unit) {
        if (!supported) return
        val ctx = Store.context()
        val b = BiometricPrompt.Builder(ctx).setTitle(ctx.getString(R.string.lock_title))
        if (Build.VERSION.SDK_INT >= 30) {
            b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        } else {
            @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
        }
        b.build().authenticate(CancellationSignal(), ctx.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onPass()
        })
    }
}
