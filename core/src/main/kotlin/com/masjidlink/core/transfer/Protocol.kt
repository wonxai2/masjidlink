package com.masjidlink.core.transfer

import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Protokol transfer LAN versi 1 (TCP, string memakai DataOutputStream.writeUTF):
 * 1. TV -> pengirim : nonce
 * 2. pengirim -> TV : JSON FileOffer, lalu HMAC-SHA256(token, nonce + JSON)
 * 3. TV -> pengirim : JSON Reply (boleh kirim atau ditolak)
 * 4. pengirim -> TV : tepat sizeBytes byte
 * 5. TV -> pengirim : JSON Reply setelah SHA-256 diverifikasi
 * Token tidak pernah dikirim lewat jaringan. Isi file tidak dienkripsi.
 */
object Protocol {
    const val VERSION = 1
    const val MAX_FILE_BYTES = 500L * 1024 * 1024
    const val BUFFER = 64 * 1024
    const val TIMEOUT_MS = 30_000
    val json = Json { ignoreUnknownKeys = true }

    private const val ALFABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val random = SecureRandom()

    fun tokenBaru(panjang: Int = 10) = buildString { repeat(panjang) { append(ALFABET[random.nextInt(ALFABET.length)]) } }

    fun tanda(token: String, nonce: String, offerJson: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(token.toByteArray(), "HmacSHA256"))
        return mac.doFinal((nonce + offerJson).toByteArray()).hex()
    }

    fun ByteArray.hex() = joinToString("") { "%02x".format(it.toInt() and 0xff) }

    fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(BUFFER)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            digest.update(buf, 0, n)
        }
        return digest.digest().hex()
    }

    fun sha256(file: File): String = file.inputStream().use { sha256(it) }
}

@Serializable
data class FileOffer(
    val mediaId: String,
    val fileName: String,
    val type: String,
    val sizeBytes: Long,
    val sha256: String,
    val version: Int = Protocol.VERSION,
) {
    /** Mengembalikan alasan penolakan, atau null bila sah. */
    fun masalah(): String? = when {
        version != Protocol.VERSION -> "Versi protokol tidak didukung"
        !mediaId.matches(Regex("[A-Za-z0-9_-]{1,64}")) -> "ID media tidak valid"
        fileName.isBlank() || fileName.length > 200 -> "Nama file tidak valid"
        type != "image" && type != "video" -> "Tipe file tidak didukung"
        sizeBytes !in 1..Protocol.MAX_FILE_BYTES -> "Ukuran file di luar batas"
        !sha256.matches(Regex("[0-9a-f]{64}")) -> "SHA-256 tidak valid"
        else -> null
    }
}

@Serializable
data class Reply(val ok: Boolean, val message: String = "")
