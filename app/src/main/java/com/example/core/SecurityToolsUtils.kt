package com.example.core

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.math.log2

data class PasswordResult(
    val password: String,
    val entropyBits: Int
)

data class FileHashResult(
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val md5: String
)

object SecurityToolsUtils {

    private const val UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val LOWER = "abcdefghijklmnopqrstuvwxyz"
    private const val DIGITS = "0123456789"
    private const val SYMBOLS = "!@#$%^&*()-_=+[]{}:;,.?/"

    private val random = SecureRandom()

    fun generatePassword(
        length: Int,
        includeUpper: Boolean,
        includeLower: Boolean,
        includeDigits: Boolean,
        includeSymbols: Boolean
    ): PasswordResult {
        val pool = buildString {
            if (includeUpper) append(UPPER)
            if (includeLower) append(LOWER)
            if (includeDigits) append(DIGITS)
            if (includeSymbols) append(SYMBOLS)
            if (isEmpty()) append(LOWER).append(DIGITS)
        }
        val safeLength = length.coerceIn(6, 64)
        val chars = CharArray(safeLength) { pool[random.nextInt(pool.length)] }
        val entropy = (safeLength * log2(pool.length.toDouble())).toInt()
        return PasswordResult(
            password = String(chars),
            entropyBits = entropy
        )
    }

    suspend fun computeFileHashes(context: Context, uri: Uri): Result<FileHashResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val meta = queryUriMetadata(context, uri)
                val shaDigest = MessageDigest.getInstance("SHA-256")
                val md5Digest = MessageDigest.getInstance("MD5")

                val stream = context.contentResolver.openInputStream(uri)
                    ?: error("Cannot open file stream")
                var totalBytes = 0L
                stream.use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        shaDigest.update(buf, 0, read)
                        md5Digest.update(buf, 0, read)
                        totalBytes += read
                    }
                }

                FileHashResult(
                    fileName = meta.name,
                    sizeBytes = if (meta.sizeBytes > 0) meta.sizeBytes else totalBytes,
                    sha256 = shaDigest.digest().joinToString("") { "%02x".format(it) },
                    md5 = md5Digest.digest().joinToString("") { "%02x".format(it) }
                )
            }
        }
}
