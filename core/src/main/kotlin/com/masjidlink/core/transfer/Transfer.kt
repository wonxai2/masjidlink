package com.masjidlink.core.transfer

import com.masjidlink.core.transfer.Protocol.hex
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object LocalMedia {
    /** Lokasi file media di perangkat. Nama diturunkan dari ID agar aman dari path traversal. */
    fun file(dir: File, mediaId: String, fileName: String): File {
        require(mediaId.matches(Regex("[A-Za-z0-9_-]{1,64}"))) { "ID media tidak valid" }
        val ext = fileName.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }.take(5)
        return File(dir, if (ext.isEmpty()) mediaId else "$mediaId.$ext")
    }
}

class LanReceiver(private val dir: File, private val token: String) {

    /** Melayani sampai coroutine dibatalkan atau 5 kali token salah. */
    suspend fun layani(server: ServerSocket, onHasil: (FileOffer?, Reply) -> Unit) = withContext(Dispatchers.IO) {
        // Menutup server saat dibatalkan agar accept() yang memblokir ikut berhenti.
        val penjaga = launch {
            try {
                awaitCancellation()
            } finally {
                server.close()
            }
        }
        var gagal = 0
        try {
            while (gagal < 5) {
                val socket = try {
                    server.accept()
                } catch (e: IOException) {
                    this@withContext.ensureActive()
                    throw e
                }
                try {
                    socket.use { terima(it, { gagal++ }, onHasil) }
                } catch (e: IOException) {
                    onHasil(null, Reply(false, e.message ?: "Koneksi terputus"))
                } catch (e: IllegalArgumentException) {
                    onHasil(null, Reply(false, "Data tidak dikenali"))
                }
            }
            onHasil(null, Reply(false, "Terlalu banyak percobaan gagal. Mulai ulang penerimaan."))
        } finally {
            penjaga.cancel()
            server.close()
        }
    }

    private fun terima(socket: Socket, onTokenSalah: () -> Unit, onHasil: (FileOffer?, Reply) -> Unit) {
        socket.soTimeout = Protocol.TIMEOUT_MS
        val input = DataInputStream(socket.getInputStream().buffered())
        val output = DataOutputStream(socket.getOutputStream())
        fun balas(r: Reply) {
            output.writeUTF(Protocol.json.encodeToString(Reply.serializer(), r))
            output.flush()
        }

        val nonce = Protocol.tokenBaru(24)
        output.writeUTF(nonce)
        output.flush()
        val offerJson = input.readUTF()
        val tanda = input.readUTF()
        if (!MessageDigest.isEqual(tanda.toByteArray(), Protocol.tanda(token, nonce, offerJson).toByteArray())) {
            onTokenSalah()
            balas(Reply(false, "Token salah"))
            return
        }
        val offer = Protocol.json.decodeFromString(FileOffer.serializer(), offerJson)
        dir.mkdirs()
        val alasan = offer.masalah()
            ?: "Penyimpanan TV tidak cukup".takeIf { dir.usableSpace < offer.sizeBytes + 50L * 1024 * 1024 }
        if (alasan != null) {
            balas(Reply(false, alasan))
            onHasil(offer, Reply(false, alasan))
            return
        }
        balas(Reply(true))

        val tujuan = LocalMedia.file(dir, offer.mediaId, offer.fileName)
        val sementara = File(dir, tujuan.name + ".part")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            sementara.outputStream().use { out ->
                val buf = ByteArray(Protocol.BUFFER)
                var sisa = offer.sizeBytes
                while (sisa > 0) {
                    val n = input.read(buf, 0, minOf(sisa, buf.size.toLong()).toInt())
                    if (n < 0) throw IOException("File terpotong")
                    out.write(buf, 0, n)
                    digest.update(buf, 0, n)
                    sisa -= n
                }
            }
            val hasil = if (digest.digest().hex() != offer.sha256) {
                Reply(false, "Verifikasi SHA-256 gagal")
            } else if ((tujuan.exists() && !tujuan.delete()) || !sementara.renameTo(tujuan)) {
                Reply(false, "File tidak dapat disimpan")
            } else {
                Reply(true, "Tersimpan")
            }
            balas(hasil)
            onHasil(offer, hasil)
        } finally {
            sementara.delete()
        }
    }
}

object LanSender {
    suspend fun kirim(
        host: String,
        port: Int,
        token: String,
        file: File,
        offer: FileOffer,
        onProgres: (Float) -> Unit = {},
    ): Reply = withContext(Dispatchers.IO) {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), 10_000)
            socket.soTimeout = Protocol.TIMEOUT_MS
            val input = DataInputStream(socket.getInputStream().buffered())
            val output = DataOutputStream(socket.getOutputStream())
            fun baca() = Protocol.json.decodeFromString(Reply.serializer(), input.readUTF())

            val nonce = input.readUTF()
            val offerJson = Protocol.json.encodeToString(FileOffer.serializer(), offer)
            output.writeUTF(offerJson)
            output.writeUTF(Protocol.tanda(token.trim().uppercase(), nonce, offerJson))
            output.flush()
            val izin = baca()
            if (!izin.ok) return@withContext izin

            file.inputStream().use { src ->
                val buf = ByteArray(Protocol.BUFFER)
                var terkirim = 0L
                while (true) {
                    ensureActive()
                    val n = src.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    terkirim += n
                    onProgres(terkirim.toFloat() / offer.sizeBytes)
                }
            }
            output.flush()
            baca()
        }
    }
}
