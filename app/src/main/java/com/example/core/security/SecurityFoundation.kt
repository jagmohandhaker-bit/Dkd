package com.example.core.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class SecurityStatus(
  val isPinLockConfigured: Boolean,
  val isPinLockEnabled: Boolean,
  val isDatabaseEncryptionActive: Boolean,
  val isBackupEncryptionReady: Boolean,
)

/**
 * Security foundation for future PIN lock and encrypted backups.
 * Uses pure-JVM hex encoding + PBKDF2WithHmacSHA256 so it works identically on API 24+ and JVM tests.
 * Honest reporting: database encryption is explicitly marked inactive until SQLCipher
 * or file-level encryption is enabled in a later stage.
 */
class SecurityFoundation {
  private val secureRandom = SecureRandom()

  fun generateSaltHex(): String {
    val bytes = ByteArray(16)
    secureRandom.nextBytes(bytes)
    return bytes.toHex()
  }

  fun hashPin(pin: String, saltHex: String): String {
    require(pin.length in 4..6 && pin.all { it.isDigit() }) {
      "PIN must be 4 to 6 digits"
    }
    val salt = hexToBytes(saltHex)
    val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
    val factory = SecretKeyFactory.getInstance(ALGORITHM)
    val derived = factory.generateSecret(spec).encoded
    spec.clearPassword()
    return derived.toHex()
  }

  fun verifyPin(pin: String, saltHex: String, expectedHashHex: String): Boolean {
    if (pin.length !in 4..6 || !pin.all { it.isDigit() }) return false
    val candidate = hexToBytes(hashPin(pin, saltHex))
    val expected = hexToBytes(expectedHashHex)
    return MessageDigest.isEqual(candidate, expected)
  }

  fun currentStatus(pinConfigured: Boolean, pinEnabled: Boolean): SecurityStatus {
    return SecurityStatus(
      isPinLockConfigured = pinConfigured,
      isPinLockEnabled = pinEnabled,
      isDatabaseEncryptionActive = false,
      isBackupEncryptionReady = true,
    )
  }

  private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

  private fun hexToBytes(hex: String): ByteArray {
    require(hex.length % 2 == 0) { "Invalid hex string length" }
    return ByteArray(hex.length / 2) { index ->
      hex.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
  }

  companion object {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
  }
}
