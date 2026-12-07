package com.masjidlink.core.model

import java.net.URI

/** Aturan tautan gambar Google Photos untuk pengumuman (dipakai admin untuk validasi dan TV untuk memuat). */
object TautanGambar {
    const val MAKS_PANJANG = 500

    /** Tautan berbagi album/foto Google Photos (halaman web, bukan berkas gambar). */
    private val HOST_HALAMAN = setOf("photos.app.goo.gl", "photos.google.com", "goo.gl")

    private fun host(link: String): String? = try {
        val u = URI(link.trim())
        if (u.scheme.equals("https", ignoreCase = true)) u.host?.lowercase() else null
    } catch (e: Exception) { null }

    /** Tautan langsung ke berkas gambar di server Google (lh3.googleusercontent.com dan sejenisnya). */
    fun langsung(link: String): Boolean {
        val h = host(link) ?: return false
        return h == "googleusercontent.com" || h.endsWith(".googleusercontent.com")
    }

    /** Tautan halaman Google Photos yang perlu dibuka TV untuk mengambil alamat gambar aslinya. */
    fun halaman(link: String): Boolean {
        val h = host(link) ?: return false
        return h in HOST_HALAMAN
    }

    /** Valid bila HTTPS, tidak terlalu panjang, dan berasal dari Google Photos. */
    fun valid(link: String): Boolean {
        val t = link.trim()
        return t.isNotEmpty() && t.length <= MAKS_PANJANG && (halaman(t) || langsung(t))
    }

    const val PESAN_TIDAK_VALID =
        "Tautan harus berupa link Google Photos (https://photos.app.goo.gl/... atau https://photos.google.com/...). " +
            "Di Google Photos pilih foto, tekan Bagikan, lalu salin tautannya."
}
