package com.example.domain

import com.example.data.model.StaffMember
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

sealed class StaffLoginResult {
    data class Success(val member: StaffMember) : StaffLoginResult()
    data class Error(val message: String) : StaffLoginResult()
}

/**
 * Cryptographic password hashing helper for shop staff credentials.
 * Uses a per-user 16-byte random salt and PBKDF2 key stretching so plaintext
 * passwords are never stored in memory models, logs, or Firestore documents.
 */
object PasswordHasher {
    private const val SALT_BYTES = 16
    private const val ITERATIONS = 65_536
    private const val KEY_LENGTH_BITS = 256
    private const val MIN_LENGTH = 6
    private const val MAX_LENGTH = 64

    private val secureRandom = SecureRandom()

    /**
     * Returns an error message if [password] fails validation, or null if valid.
     */
    fun validatePassword(password: String): String? {
        if (password.isBlank()) return "Password cannot be empty."
        if (password.length < MIN_LENGTH) return "Password must be at least $MIN_LENGTH characters."
        if (password.length > MAX_LENGTH) return "Password must be at most $MAX_LENGTH characters."
        return null
    }

    /**
     * Generates a random salt and computes a salted PBKDF2 password hash.
     * Returns a pair of (storedHashWithAlgPrefix, saltHex).
     */
    fun hashPassword(password: String): Pair<String, String> {
        val validationError = validatePassword(password)
        require(validationError == null) { validationError ?: "Invalid password." }

        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val (algTag, factory) = resolveFactory()
        val derived = deriveKey(factory, password.toCharArray(), salt)
        return "$algTag:${derived.toHex()}" to salt.toHex()
    }

    /**
     * Constant-time verification of a candidate password against stored hash and salt.
     */
    fun verifyPassword(password: String, storedHash: String, saltHex: String): Boolean {
        if (storedHash.isBlank() || saltHex.isBlank()) return false
        val parts = storedHash.split(":", limit = 2)
        if (parts.size != 2) return false
        val algTag = parts[0]
        val expectedHex = parts[1]
        val salt = saltHex.fromHexOrNull() ?: return false
        val expectedBytes = expectedHex.fromHexOrNull() ?: return false
        val factory = when (algTag) {
            "sha256" -> try {
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            } catch (_: NoSuchAlgorithmException) {
                return false
            }
            "sha1" -> SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
            else -> return false
        }
        val actualBytes = deriveKey(factory, password.toCharArray(), salt)
        return MessageDigest.isEqual(actualBytes, expectedBytes)
    }

    /**
     * Normalizes phone numbers to digits only, aligning Bangladesh +880/880 prefixes to local 01... form
     * so users can sign in with +880 17..., 88017..., or 017... seamlessly.
     */
    fun normalizePhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length == 13 && digits.startsWith("880") -> "0" + digits.substring(3)
            digits.length == 10 && digits.startsWith("1") -> "0$digits"
            else -> digits
        }
    }

    fun matchesEmailOrPhone(member: StaffMember, rawIdentifier: String): Boolean {
        val id = rawIdentifier.trim()
        if (id.isBlank()) return false
        val emailMatch = member.email.isNotBlank() && member.email.trim().equals(id, ignoreCase = true)
        if (emailMatch) return true

        val inputPhone = normalizePhone(id)
        val memberPhone = normalizePhone(member.phone)
        return inputPhone.length >= 6 && memberPhone.length >= 6 && inputPhone == memberPhone
    }

    /**
     * Authenticates a shop user by Email OR Phone number plus Password against the shop's staff list.
     */
    fun authenticateStaff(
        staffList: List<StaffMember>,
        rawIdentifier: String,
        password: String
    ): StaffLoginResult {
        val id = rawIdentifier.trim()
        if (id.isBlank()) return StaffLoginResult.Error("Please enter your email or phone number.")
        if (password.isBlank()) return StaffLoginResult.Error("Please enter your password.")

        val matches = staffList.filter { matchesEmailOrPhone(it, id) }
        if (matches.isEmpty()) {
            return StaffLoginResult.Error("No shop user found with that email or phone number.")
        }
        val activeMatches = matches.filter { it.active }
        if (activeMatches.isEmpty()) {
            return StaffLoginResult.Error("This user account is deactivated. Contact your Shop Admin.")
        }
        val withPassword = activeMatches.filter {
            it.passwordHash.isNotBlank() && it.passwordSalt.isNotBlank()
        }
        if (withPassword.isEmpty()) {
            return StaffLoginResult.Error("No password is set for this user yet. Ask your Shop Admin to set a password in User & Role Access.")
        }
        val verified = withPassword.firstOrNull { member ->
            verifyPassword(password, member.passwordHash, member.passwordSalt)
        }
        return if (verified != null) {
            StaffLoginResult.Success(verified)
        } else {
            StaffLoginResult.Error("Incorrect password. Please try again.")
        }
    }

    private fun resolveFactory(): Pair<String, SecretKeyFactory> = try {
        "sha256" to SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    } catch (_: NoSuchAlgorithmException) {
        "sha1" to SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
    }

    private fun deriveKey(factory: SecretKeyFactory, chars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    private fun ByteArray.toHex(): String = buildString(size * 2) {
        for (b in this@toHex) {
            val v = b.toInt() and 0xFF
            append(HEX_CHARS[v ushr 4])
            append(HEX_CHARS[v and 0x0F])
        }
    }

    private fun String.fromHexOrNull(): ByteArray? {
        if (length % 2 != 0) return null
        return try {
            ByteArray(length / 2) { idx ->
                substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
        } catch (_: NumberFormatException) {
            null
        }
    }

    private val HEX_CHARS = "0123456789abcdef".toCharArray()
}
