package dev.coollauncher.system

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal

/** Asks for your fingerprint or face, or the phone's PIN if that fails. Android does the checking. */
object VaultLock {
    private const val HOW = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    /** False on a phone with no screen lock: there is nothing to check against. */
    fun available(context: Context): Boolean =
        context.getSystemService(BiometricManager::class.java)?.canAuthenticate(HOW) == BiometricManager.BIOMETRIC_SUCCESS

    fun ask(context: Context, why: String, onOpen: () -> Unit) {
        if (!available(context)) return onOpen()
        BiometricPrompt.Builder(context).setTitle("Vault").setSubtitle(why).setAllowedAuthenticators(HOW).build()
            .authenticate(CancellationSignal(), context.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = onOpen()
            })
    }
}
