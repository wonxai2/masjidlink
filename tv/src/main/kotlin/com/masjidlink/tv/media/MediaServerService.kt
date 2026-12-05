package com.masjidlink.tv.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.masjidlink.core.model.MediaItem
import com.masjidlink.core.model.TipeMedia
import com.masjidlink.core.transfer.LocalMedia
import com.masjidlink.core.transfer.Protocol
import com.masjidlink.tv.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.ServerSocket
import java.security.MessageDigest
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/**
 * Foreground service yang menjalankan server HTTP sederhana (raw socket, kompatibel TV)
 * untuk menerima file media dari aplikasi pengurus melalui jaringan lokal.
 *
 * Endpoint (diakhiri dengan \r\n):
 *   PAIR <token>                    -> verifikasi token pairing
 *   UPLOAD <mediaId> <fileName> <size> <sha256> <type>  -> terima file bertahap
 *   LIST                            -> daftar media tersimpan
 *   DELETE <mediaId>                -> hapus file media
 *   SPACE                           -> sisa ruang penyimpanan
 *
 * Semua endpoint selain PAIR wajib terautentikasi (token aktif).
 * File disimpan di getExternalFilesDir() tanpa path traversal.
 */
@AndroidEntryPoint
class MediaServerService : Service() {

    private lateinit var notificationManager: NotificationManagerCompat
    private lateinit var channelId: String

    private var serverJob: Job? = null
    private var serverSocket: ServerSocket? = null
    private var port = 0

    @Inject lateinit var pairingManager: PairingManager

    private val tokenAktif = ConcurrentHashMap<String, Long>() // token -> expiry epoch ms
    private val mediaDiterima = ConcurrentHashMap<String, MediaItem>() // mediaId -> item

    override fun onCreate() {
        super.onCreate()
        notificationManager = NotificationManagerCompat.from(this)
        channelId = "masjidlink_media_server"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notificationManager.createNotificationChannel(
                NotificationChannel(channelId, "Media Server", android.app.NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        mulaiServer()
        startForeground(1, buatNotifikasi())
        return START_STICKY
    }

    private fun mulaiServer() {
        serverJob = CoroutineScope(Dispatchers.IO).launch {
            try {
                serverSocket = ServerSocket(0)
                port = serverSocket!!.localPort
                while (true) {
                    val socket = serverSocket!!.accept()
                    launch { tanganiKoneksi(socket) }
                }
            } catch (e: IOException) {
                // Server ditutup
            }
        }
    }

    private fun tanganiKoneksi(socket: java.net.Socket) = CoroutineScope(Dispatchers.IO).launch {
        socket.use {
            val input = java.io.DataInputStream(socket.getInputStream().buffered())
            val output = java.io.DataOutputStream(socket.getOutputStream())
            try {
                while (true) {
                    val perintah = input.readUTF()
                    val bagian = perintah.split(" ")
                    when (bagian[0]) {
                        "PAIR" -> {
                            if (bagian.size >= 2) {
                                val token = bagian[1]
                                val sah = pairingManager.verifikasiToken(token)
                                if (sah) {
                                    val expiry = Instant.now().plusSeconds(600).toEpochMilli() // 10 menit
                                    tokenAktif[token] = expiry
                                    output.writeUTF("OK")
                                } else {
                                    output.writeUTF("GAGAL: Token tidak valid atau kedaluwarsa")
                                }
                            } else {
                                output.writeUTF("GAGAL: Format PAIR salah")
                            }
                            output.flush()
                        }
                        "UPLOAD" -> {
                            if (!terautentikasi(input, output)) return@launch
                            if (bagian.size < 6) {
                                output.writeUTF("GAGAL: Format UPLOAD salah")
                                output.flush()
                                return@launch
                            }
                            val mediaId = bagian[1]
                            val fileName = bagian[2]
                            val sizeBytes = bagian[3].toLong()
                            val sha256 = bagian[4]
                            val tipe = bagian[5]

                            if (!mediaId.matches(Regex("[A-Za-z0-9_-]{1,64}"))) {
                                output.writeUTF("GAGAL: ID media tidak valid")
                                output.flush()
                                return@launch
                            }
                            if (sizeBytes !in 1L..(500L * 1024 * 1024)) {
                                output.writeUTF("GAGAL: Ukuran file di luar batas")
                                output.flush()
                                return@launch
                            }

                            val file = LocalMedia.file(pairingManager.direktoriMedia(), mediaId, fileName)
                            val sementara = File(file.parentFile, file.name + ".part")

                            try {
                                file.parentFile.mkdirs()
                                val digest = MessageDigest.getInstance("SHA-256")
                                var terima = 0L
                                FileOutputStream(sementara).use { out ->
                                    val buf = ByteArray(64 * 1024)
                                    while (terima < sizeBytes) {
                                        val n = input.read(buf, 0, minOf(sizeBytes - terima, buf.size.toLong()).toInt())
                                        if (n < 0) throw IOException("File terpotong")
                                        out.write(buf, 0, n)
                                        digest.update(buf, 0, n)
                                        terima += n
                                    }
                                }
                                val valid = digest.digest().joinToString("") { "%02x".format(it) } == sha256
                                if (!valid || !sementara.renameTo(file)) {
                                    output.writeUTF("GAGAL: Verifikasi SHA-256 gagal")
                                } else {
                                    val item = MediaItem(
                                        id = mediaId,
                                        fileName = fileName,
                                        type = if (tipe.equals("video", ignoreCase = true)) TipeMedia.VIDEO else TipeMedia.IMAGE,
                                        sizeBytes = file.length(),
                                        sha256 = sha256,
                                    )
                                    mediaDiterima[mediaId] = item
                                    output.writeUTF("OK: ${item.id} tersimpan")
                                }
                            } catch (e: Exception) {
                                output.writeUTF("GAGAL: ${e.message}")
                            } finally {
                                sementara.delete()
                            }
                            output.flush()
                        }
                        "LIST" -> {
                            if (!terautentikasi(input, output)) return@launch
                            val daftar = mediaDiterima.values.joinToString("\n") { "${it.id}|${it.fileName}|${it.type.name}|${it.sizeBytes}" }
                            output.writeUTF(daftar)
                            output.flush()
                        }
                        "DELETE" -> {
                            if (!terautentikasi(input, output)) return@launch
                            if (bagian.size < 2) {
                                output.writeUTF("GAGAL: Format DELETE salah")
                                output.flush()
                                return@launch
                            }
                            val mediaId = bagian[1]
                            mediaDiterima.remove(mediaId)
                            val dir = pairingManager.direktoriMedia()
                            val file = LocalMedia.file(dir, mediaId, "")
                            if (file.delete()) {
                                output.writeUTF("OK: Dihapus")
                            } else {
                                output.writeUTF("GAGAL: File tidak ditemukan")
                            }
                            output.flush()
                        }
                        "SPACE" -> {
                            if (!terautentikasi(input, output)) return@launch
                            val dir = pairingManager.direktoriMedia()
                            output.writeUTF("${dir.usableSpace}")
                            output.flush()
                        }
                        else -> {
                            output.writeUTF("GAGAL: Perintah tidak dikenal")
                            output.flush()
                        }
                    }
                }
            } catch (e: IOException) {
                // Koneksi ditutup klien
            }
        }
    }

    private fun terautentikasi(input: java.io.DataInputStream, output: java.io.DataOutputStream): Boolean {
        val token = input.readUTF()
        val expiry = tokenAktif[token] ?: return false
        if (Instant.now().toEpochMilli() > expiry) {
            tokenAktif.remove(token)
            output.writeUTF("GAGAL: Token kedaluwarsa")
            output.flush()
            return false
        }
        output.writeUTF("OK")
        output.flush()
        return true
    }

    private fun buatNotifikasi(): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("MasjidLink Media Server")
            .setContentText("Server HTTP berjalan di port $port")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(pending)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        serverJob?.cancel()
        try { serverSocket?.close() } catch (_: Exception) {}
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
