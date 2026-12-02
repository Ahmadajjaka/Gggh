package com.example.utils

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

enum class BiometricAvailability {
    READY_BIOMETRIC,
    READY_DEVICE_CREDENTIAL_ONLY,
    UNAVAILABLE
}

object BiometricUnlockHelper {

    fun checkAvailability(context: Context): BiometricAvailability {
        val manager = BiometricManager.from(context)
        val biometricOnly = manager.canAuthenticate(BIOMETRIC_STRONG or BIOMETRIC_WEAK)
        if (biometricOnly == BiometricManager.BIOMETRIC_SUCCESS) {
            return BiometricAvailability.READY_BIOMETRIC
        }
        val withCredential = manager.canAuthenticate(BIOMETRIC_STRONG or BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
        return if (withCredential == BiometricManager.BIOMETRIC_SUCCESS) {
            BiometricAvailability.READY_DEVICE_CREDENTIAL_ONLY
        } else {
            BiometricAvailability.UNAVAILABLE
        }
    }

    fun findFragmentActivity(context: Context): FragmentActivity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is FragmentActivity) return current
            current = current.baseContext
        }
        return current as? FragmentActivity
    }

    fun authenticate(
        context: Context,
        title: String = "فتح تطبيق خردوات المامو",
        subtitle: String = "استخدم بصمة الجهاز للتحقق والدخول السريع",
        negativeButtonText: String = "استخدام كلمة المرور",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val activity = findFragmentActivity(context)
        if (activity == null) {
            onError("تعذر تشغيل مصادقة البصمة من هذه الشاشة.")
            return
        }

        val availability = checkAvailability(activity)
        if (availability == BiometricAvailability.UNAVAILABLE) {
            onError("البصمة أو قفل الجهاز غير مفعّل في إعدادات الهاتف.")
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    val isUserCancel = errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_CANCELED
                    if (!isUserCancel) {
                        onError(errString.toString())
                    }
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    onError("لم تتطابق البصمة. حاول مرة أخرى أو استخدم كلمة المرور.")
                }
            }
        )

        // IMPORTANT AndroidX Biometric constraint:
        // Never set setNegativeButtonText when DEVICE_CREDENTIAL is included in setAllowedAuthenticators.
        val promptInfo = if (availability == BiometricAvailability.READY_BIOMETRIC) {
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(BIOMETRIC_STRONG or BIOMETRIC_WEAK)
                .setNegativeButtonText(negativeButtonText)
                .build()
        } else {
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(BIOMETRIC_STRONG or BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
                .build()
        }

        prompt.authenticate(promptInfo)
    }
}
