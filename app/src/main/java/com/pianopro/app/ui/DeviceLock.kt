package com.pianopro.app.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Pedir el bloqueo de la propia tablet (huella, cara, PIN, patrón o contraseña) antes de algo que no se puede deshacer.
 * Lo comprueba Android: la app no ve ni guarda nada.
 */
object DeviceLock {
    /** ¿Tiene la tablet PIN, patrón o contraseña? (sin eso Android tampoco deja usar la huella) */
    fun available(ctx: Context): Boolean = ctx.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    /** Devuelve true solo si se ha validado. Si la pantalla se cierra o se gira a medias, se cancela y no vale. */
    suspend fun confirm(ctx: Context, title: String, subtitle: String): Boolean {
        val activity = ctx.activity() ?: return false
        return suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            val prompt = BiometricPrompt.Builder(activity).setTitle(title).setSubtitle(subtitle).apply {
                if (Build.VERSION.SDK_INT >= 30)
                    setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                else @Suppress("DEPRECATION") setDeviceCredentialAllowed(true)
            }.build()
            prompt.authenticate(signal, activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) { if (cont.isActive) cont.resume(true) }
                // Cancelado, demasiados intentos… (un dedo que no coincide no llega aquí: Android deja repetir)
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) { if (cont.isActive) cont.resume(false) }
            })
        }
    }

    private tailrec fun Context.activity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.activity()
        else -> null
    }
}
