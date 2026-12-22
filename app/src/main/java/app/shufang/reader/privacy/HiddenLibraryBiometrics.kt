package app.shufang.reader.privacy

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Thin wrapper over the platform BiometricPrompt. The app activities are not
 * FragmentActivity, so androidx.biometric is not used. Biometric unlock needs API 29+;
 * on older devices the option is hidden and the passcode is the only way in.
 *
 * Biometric authentication is bound to an auth-per-use Android Keystore key (AES-GCM,
 * AUTH_BIOMETRIC_STRONG). The success callback only unlocks after the system-authorized
 * Cipher actually performs a cryptographic operation, so a spoofed success callback
 * without a real biometric prompt cannot open the hidden library.
 */
object HiddenLibraryBiometrics {

    private const val BIOMETRIC_KEY_ALIAS = "shufang_hidden_library_biometric_gate"
    private const val BIOMETRIC_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val CHALLENGE_BYTES = 32

    fun isAvailable(context: Context): Boolean {
        val manager = context.getSystemService(BiometricManager::class.java) ?: return false
        val result = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        return result == BiometricManager.BIOMETRIC_SUCCESS
    }

    /** True when the device has a PIN, pattern or password that can confirm its owner. */
    fun isDeviceSecure(context: Context): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    private fun loadOrCreateBiometricKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = runCatching { keyStore.getKey(BIOMETRIC_KEY_ALIAS, null) as? SecretKey }.getOrNull()
        if (existing != null) return existing
        if (keyStore.containsAlias(BIOMETRIC_KEY_ALIAS)) {
            runCatching { keyStore.deleteEntry(BIOMETRIC_KEY_ALIAS) }
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                BIOMETRIC_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                .setInvalidatedByBiometricEnrollment(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun deleteBiometricKey() {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (keyStore.containsAlias(BIOMETRIC_KEY_ALIAS)) keyStore.deleteEntry(BIOMETRIC_KEY_ALIAS)
    }

    /**
     * Shows the system biometric sheet. [onFallback] runs once when the user cancels, taps
     * "use passcode" or the sensor is locked out; [lockoutMessage] is set only in the last case.
     */
    fun authenticate(
        context: Context,
        title: String,
        negativeText: String,
        onSuccess: () -> Unit,
        onFallback: (lockoutMessage: CharSequence?) -> Unit
    ): CancellationSignal {
        val executor = context.mainExecutor
        var finished = false
        fun finish(block: () -> Unit) {
            if (finished) return
            finished = true
            block()
        }
        val cipher = runCatching {
            val key = loadOrCreateBiometricKey()
            Cipher.getInstance(BIOMETRIC_TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key) }
        }.getOrElse {
            // 密钥被新指纹/面容失效或 Keystore 不可用：清掉旧密钥，回退密码输入。
            runCatching { deleteBiometricKey() }
            null
        }
        if (cipher == null) {
            onFallback(null)
            return CancellationSignal()
        }
        val challenge = ByteArray(CHALLENGE_BYTES).also(SecureRandom()::nextBytes)
        val builder = BiometricPrompt.Builder(context)
            .setTitle(title)
            .setConfirmationRequired(false)
            .setNegativeButton(negativeText, executor) { _, _ -> finish { onFallback(null) } }
        builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        val signal = CancellationSignal()
        builder.build().authenticate(
            BiometricPrompt.CryptoObject(cipher),
            signal,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    // 只有系统认证真正授权了这次 Keystore 密钥操作，doFinal 才会成功。
                    val authorizedCipher = result.cryptoObject?.cipher
                    val verified = authorizedCipher != null &&
                        runCatching { authorizedCipher.doFinal(challenge).isNotEmpty() }.getOrDefault(false)
                    if (verified) {
                        finish(onSuccess)
                    } else {
                        runCatching { deleteBiometricKey() }
                        finish { onFallback(null) }
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    val lockout = errorCode == BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT ||
                        errorCode == BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT_PERMANENT
                    finish { onFallback(if (lockout) errString else null) }
                }
            }
        )
        return signal
    }

    /** Confirms the device owner with the system lock screen (API 30+). */
    fun confirmDeviceCredential(
        context: Context,
        title: String,
        onSuccess: () -> Unit,
        onCancel: () -> Unit
    ): CancellationSignal {
        val executor = context.mainExecutor
        val signal = CancellationSignal()
        BiometricPrompt.Builder(context)
            .setTitle(title)
            .setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()
            .authenticate(signal, executor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    // 仅接受系统锁屏凭据认证；其他认证类型一律拒绝。
                    if (result.authenticationType == BiometricPrompt.AUTHENTICATION_RESULT_TYPE_DEVICE_CREDENTIAL) {
                        onSuccess()
                    } else {
                        onCancel()
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onCancel()
                }
            })
        return signal
    }
}
