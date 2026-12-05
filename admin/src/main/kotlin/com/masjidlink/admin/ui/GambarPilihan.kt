package com.masjidlink.admin.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.masjidlink.core.transfer.Protocol
import java.io.File
import java.net.InetAddress
import java.net.URI
import java.util.UUID

/** Gambar yang dipilih pengurus: salinan sementara di cache HP, siap dikirim ke TV. */
class GambarDipilih(val file: File, val fileName: String, val sizeBytes: Long, val sha256: String) {
    fun ukuranTeks(): String = "%.1f MB".format(sizeBytes / 1048576.0)
}

/** Alamat penerima di TV, dibaca dari QR layar "Terima file" (masjidlink://kirim?h=IP&p=PORT&t=TOKEN). */
data class TujuanTv(val host: String, val port: Int, val token: String) {
    companion object {
        private val IPV4 = Regex("^([0-9]{1,3}[.]){3}[0-9]{1,3}$")
        private val TOKEN = Regex("^[A-Za-z0-9]{4,64}$")

        /** Null bila QR bukan dari layar "Terima file" TV, atau alamatnya bukan jaringan lokal. */
        fun dariTautan(teks: String): TujuanTv? {
            val uri = runCatching { URI(teks.trim()) }.getOrNull() ?: return null
            if (uri.scheme != "masjidlink" || uri.host != "kirim") return null
            val q = (uri.rawQuery ?: return null).split('&')
                .mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }
                .toMap()
            val host = q["h"]?.takeIf { IPV4.matches(it) } ?: return null
            val port = q["p"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
            val token = q["t"]?.takeIf { TOKEN.matches(it) } ?: return null
            val lokal = runCatching { InetAddress.getByName(host).isSiteLocalAddress }.getOrDefault(false)
            return if (lokal) TujuanTv(host, port, token) else null
        }
    }
}

object GambarPilihan {
    const val MAKS_BYTES = 15L * 1024 * 1024

    class Hasil(val gambar: GambarDipilih?, val galat: String?)

    /** Menyalin gambar ke cache lalu menghitung ukuran dan SHA-256. Blocking: panggil dari Dispatchers.IO. */
    fun siapkan(context: Context, uri: Uri): Hasil {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri).orEmpty()
        if (!mime.startsWith("image/")) return Hasil(null, "File yang dipilih bukan gambar.")
        val salinan = File(context.cacheDir, "kirim-" + UUID.randomUUID().toString().replace("-", ""))
        var total = 0L
        var terlaluBesar = false
        try {
            val masuk = resolver.openInputStream(uri) ?: return Hasil(null, "Gambar tidak bisa dibuka.")
            masuk.use { src ->
                salinan.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = src.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAKS_BYTES) { terlaluBesar = true; break }
                        out.write(buf, 0, n)
                    }
                }
            }
            if (terlaluBesar) { salinan.delete(); return Hasil(null, "Gambar terlalu besar (maksimal 15 MB).") }
            if (total == 0L) { salinan.delete(); return Hasil(null, "Gambar kosong. Pilih gambar lain.") }
            return Hasil(GambarDipilih(salinan, namaFile(context, uri, mime), total, Protocol.sha256(salinan)), null)
        } catch (e: Exception) {
            salinan.delete()
            return Hasil(null, "Gambar tidak bisa dibaca. Coba pilih gambar lain.")
        }
    }

    private fun namaFile(context: Context, uri: Uri, mime: String): String {
        val dasar = context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            ?.takeIf { it.isNotBlank() } ?: "gambar"
        if (dasar.contains('.')) return dasar.takeLast(100)
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "jpg"
        return "$dasar.$ext".takeLast(100)
    }
}
