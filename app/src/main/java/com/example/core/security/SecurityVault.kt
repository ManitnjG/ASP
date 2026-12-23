package com.example.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.core.model.ScreenNode
import java.net.URI
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
private const val KEY_ALIAS = "freefall_api_key_master"
private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val GCM_TAG_BITS = 128
private const val IV_LENGTH_BYTES = 12

interface KeyVault {
    fun encrypt(plaintext: String): String
    fun decrypt(ciphertext: String): String
    fun isHardwareBacked(): Boolean
}

class AndroidKeyVault : KeyVault {
    @Volatile
    private var softwareFallbackKey: SecretKey? = null
    private var hardwareAvailable: Boolean = true

    private fun getOrCreateKey(): SecretKey {
        try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) {
                hardwareAvailable = true
                return existing
            }
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            generator.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            hardwareAvailable = true
            return generator.generateKey()
        } catch (_: Exception) {
            // Fallback strictly for JVM/Robolectric unit tests lacking AndroidKeyStore.
            hardwareAvailable = false
            return softwareFallbackKey ?: synchronized(this) {
                softwareFallbackKey ?: KeyGenerator.getInstance("AES").apply { init(256) }
                    .generateKey().also { softwareFallbackKey = it }
            }
        }
    }

    override fun encrypt(plaintext: String): String {
        if (plaintext.isBlank()) return ""
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        if (hardwareAvailable) {
            cipher.init(Cipher.ENCRYPT_MODE, key)
        } else {
            val iv = ByteArray(IV_LENGTH_BYTES).also { SecureRandom().nextBytes(it) }
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        }
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    override fun decrypt(ciphertext: String): String {
        if (ciphertext.isBlank()) return ""
        return try {
            val combined = Base64.decode(ciphertext, Base64.NO_WRAP)
            if (combined.size <= IV_LENGTH_BYTES) return ""
            val iv = combined.copyOfRange(0, IV_LENGTH_BYTES)
            val encrypted = combined.copyOfRange(IV_LENGTH_BYTES, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    override fun isHardwareBacked(): Boolean = hardwareAvailable
}

sealed interface UrlValidationResult {
    data class Valid(val normalizedUrl: String, val isCleartextLocal: Boolean) : UrlValidationResult
    data class Invalid(val reason: String) : UrlValidationResult
}

object EndpointSecurityValidator {
    fun validateBaseUrl(rawUrl: String, allowLocalHttp: Boolean): UrlValidationResult {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) return UrlValidationResult.Invalid("Base URL cannot be empty.")
        if (trimmed.startsWith("firebase://") || trimmed.startsWith("local://")) {
            return UrlValidationResult.Valid(trimmed, isCleartextLocal = false)
        }
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return UrlValidationResult.Invalid("Malformed URL.")
        }
        val scheme = uri.scheme?.lowercase() ?: ""
        val host = uri.host?.lowercase() ?: ""
        if (scheme != "https" && scheme != "http") {
            return UrlValidationResult.Invalid("Only https:// or http:// endpoints are allowed.")
        }
        if (host.isEmpty()) {
            return UrlValidationResult.Invalid("Endpoint host is missing.")
        }
        val isLocalHost = host == "localhost" ||
            host == "127.0.0.1" ||
            host.startsWith("10.") ||
            host.startsWith("192.168.") ||
            Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\..*").matches(host) ||
            host.endsWith(".local")

        if (scheme == "http") {
            if (!allowLocalHttp || !isLocalHost) {
                return UrlValidationResult.Invalid(
                    "HTTP is only permitted for local LAN inference servers (Ollama, LM Studio, vLLM)."
                )
            }
            return UrlValidationResult.Valid(trimmed, isCleartextLocal = true)
        }
        return UrlValidationResult.Valid(trimmed, isCleartextLocal = false)
    }

    fun redactSecretForDisplay(secret: String): String {
        if (secret.isBlank()) return "Not configured"
        return if (secret.length <= 8) "••••••••"
        else "${secret.take(4)}••••${secret.takeLast(4)}"
    }
}

object PrivacyRedactor {
    private val secretPatterns = listOf(
        Regex("(?i)(api[_-]?key|token|password|passwd|secret|bearer)\\s*[:=]\\s*\\S+"),
        Regex("\\b\\d{4}[ -]?\\d{4}[ -]?\\d{4}[ -]?\\d{4}\\b"),
        Regex("\\b\\d{3}-\\d{2}-\\d{4}\\b")
    )

    fun redactNodes(nodes: List<ScreenNode>, maskPasswords: Boolean): Pair<List<ScreenNode>, Int> {
        var redacted = 0
        val sanitized = nodes.map { node ->
            if (maskPasswords && node.isPassword) {
                redacted++
                node.copy(text = "[REDACTED_PASSWORD]", contentDescription = "Protected input field")
            } else {
                val cleanText = redactText(node.text)
                if (cleanText != node.text) redacted++
                node.copy(text = cleanText)
            }
        }
        return sanitized to redacted
    }

    fun redactText(input: String): String {
        var output = input
        secretPatterns.forEach { regex ->
            output = regex.replace(output, "[REDACTED]")
        }
        return output
    }
}
