package com.masjidlink.tv.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.masjidlink.core.model.TautanGambar
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Mengambil gambar dari tautan Google Photos (halaman berbagi atau URL gambar langsung). */
internal object PemuatGambarUrl {
    private const val UA = "Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"
    private const val MAKS_BYTE = 15 * 1024 * 1024
    private const val LEBAR_MAKS = 1920
    private const val MAKS_CACHE = 4
    private val kunciUnduh = Mutex()

    private val cache = object : LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?) = size > MAKS_CACHE
    }

    private fun buka(alamat: String): HttpURLConnection =
        (URL(alamat).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept-Language", "id,en;q=0.8")
        }

    private fun unduh(alamat: String, batas: Int): ByteArray {
        val k = buka(alamat)
        try {
            if (k.responseCode !in 200..299) error("HTTP ${k.responseCode}")
            val keluar = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            k.inputStream.use { masuk ->
                while (true) {
                    val n = masuk.read(buf)
                    if (n < 0) break
                    keluar.write(buf, 0, n)
                    if (keluar.size() > batas) error("Berkas terlalu besar")
                }
            }
            return keluar.toByteArray()
        } finally { k.disconnect() }
    }

    private fun dekode(entity: String) = entity
        .replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"")
        .replace("&#x3D;", "=").replace("&#61;", "=")

    /** Mencari alamat gambar asli (og:image) di halaman berbagi Google Photos. */
    private fun cariGambar(halaman: String): String? {
        val html = String(unduh(halaman, 3 * 1024 * 1024), Charsets.UTF_8)
        val pola = listOf(
            Regex("""<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:image["']""", RegexOption.IGNORE_CASE),
        )
        for (p in pola) {
            val u = p.find(html)?.groupValues?.get(1)?.let(::dekode) ?: continue
            if (TautanGambar.langsung(u)) return u
        }
        return null
    }

    /** Meminta ukuran layar penuh dari server Google (akhiran =wNNN-hNNN). */
    private fun ukuranPenuh(u: String): String {
        val i = u.lastIndexOf('=')
        val dasar = if (i > 0 && i > u.lastIndexOf('/')) u.substring(0, i) else u
        return "$dasar=w$LEBAR_MAKS-h1080"
    }

    private fun urai(data: ByteArray): Bitmap? {
        val batas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, batas)
        var sample = 1
        while (batas.outWidth / sample > LEBAR_MAKS * 2) sample *= 2
        val opsi = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(data, 0, data.size, opsi)
    }

    private fun berkas(context: Context, tautan: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(tautan.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return File(File(context.filesDir, "gambar_pengumuman"), "$hash.img")
    }

    suspend fun muat(context: Context, tautan: String): Bitmap = withContext(Dispatchers.IO) {
        val t = tautan.trim()
        if (!TautanGambar.valid(t)) error("Tautan tidak valid")
        synchronized(cache) { cache[t] }?.let { return@withContext it }
        kunciUnduh.withLock {
            synchronized(cache) { cache[t] }?.let { return@withLock it }
            val file = berkas(context, t)
            if (file.isFile) {
                val tersimpan = runCatching {
                    if (file.length() > MAKS_BYTE) error("Berkas terlalu besar")
                    urai(file.readBytes()) ?: error("Berkas bukan gambar")
                }.getOrNull()
                if (tersimpan != null) {
                    synchronized(cache) { cache[t] = tersimpan }
                    return@withLock tersimpan
                }
                file.delete()
            }

            val alamat = if (TautanGambar.langsung(t)) ukuranPenuh(t)
            else ukuranPenuh(cariGambar(t) ?: error("Gambar tidak ditemukan di tautan. Pastikan dibagikan lewat link."))
            val data = unduh(alamat, MAKS_BYTE)
            val bmp = urai(data) ?: error("Berkas bukan gambar")
            check(file.parentFile?.mkdirs() == true || file.parentFile?.isDirectory == true) {
                "Tidak dapat membuat direktori gambar"
            }
            val sementara = File.createTempFile("gambar-", ".tmp", file.parentFile)
            try {
                sementara.writeBytes(data)
                check(sementara.renameTo(file)) { "Tidak dapat menyimpan gambar" }
            } finally {
                sementara.delete()
            }
            synchronized(cache) { cache[t] = bmp }
            bmp
        }
    }
}

/** Menampilkan gambar dari tautan Google Photos; mencoba lagi tiap 30 detik bila gagal (misalnya internet putus). */
@Composable
internal fun GambarUrl(tautan: String, modifier: Modifier, skala: ContentScale = ContentScale.Fit) {
    val context = LocalContext.current.applicationContext
    val bmp by produceState<Bitmap?>(initialValue = null, tautan) {
        while (value == null) {
            value = try { PemuatGambarUrl.muat(context, tautan) } catch (e: kotlin.coroutines.cancellation.CancellationException) { throw e } catch (e: Exception) { null }
            if (value == null) delay(30_000L)
        }
    }
    bmp?.let { Image(it.asImageBitmap(), null, modifier, contentScale = skala) }
}
