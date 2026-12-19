package com.masjidlink.core.model

import java.net.URI

/** Aturan tautan video YouTube / TikTok untuk pengumuman (dipakai admin untuk validasi dan TV untuk memutar). */
object TautanVideo {
    const val MAKS_PANJANG = 500

    enum class Jenis { YOUTUBE, TIKTOK }

    private val HOST_YOUTUBE = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be", "www.youtu.be")
    private val HOST_TIKTOK = setOf("tiktok.com", "www.tiktok.com", "m.tiktok.com")

    /** Tautan pendek TikTok (vm./vt.tiktok.com) harus diikuti redirect-nya oleh TV untuk mendapat ID video. */
    private val HOST_TIKTOK_PENDEK = setOf("vm.tiktok.com", "vt.tiktok.com")

    private val ID_YOUTUBE = Regex("^[A-Za-z0-9_-]{11}$")
    private val ID_TIKTOK = Regex("^[0-9]{8,25}$")

    private fun uri(link: String): URI? = try {
        val u = URI(link.trim())
        if (u.scheme.equals("https", ignoreCase = true) && u.host != null) u else null
    } catch (e: Exception) { null }

    private fun host(link: String): String? = uri(link)?.host?.lowercase()

    private fun parameter(query: String?, nama: String): String? =
        query?.split('&')?.firstOrNull { it.startsWith("$nama=") }?.substringAfter('=')

    /** ID video YouTube dari berbagai bentuk tautan (watch, youtu.be, shorts, embed, live); null bila bukan. */
    fun idYoutube(link: String): String? {
        val u = uri(link) ?: return null
        val h = u.host.lowercase()
        if (h !in HOST_YOUTUBE) return null
        val bagian = u.path.orEmpty().split('/').filter { it.isNotEmpty() }
        val id = if (h.endsWith("youtu.be")) bagian.firstOrNull()
        else when (bagian.firstOrNull()) {
            "watch" -> parameter(u.rawQuery, "v")
            "shorts", "embed", "live", "v" -> bagian.getOrNull(1)
            else -> null
        }
        return id?.takeIf { ID_YOUTUBE.matches(it) }
    }

    /** ID video TikTok dari tautan panjang (.../@user/video/123...); null bila bukan atau tautan pendek. */
    fun idTiktok(link: String): String? {
        val u = uri(link) ?: return null
        if (u.host.lowercase() !in HOST_TIKTOK) return null
        val bagian = u.path.orEmpty().split('/').filter { it.isNotEmpty() }
        val i = bagian.indexOf("video")
        val id = if (i >= 0) bagian.getOrNull(i + 1) else if (bagian.firstOrNull() == "embed") bagian.lastOrNull() else null
        return id?.takeIf { ID_TIKTOK.matches(it) }
    }

    fun tiktokPendek(link: String): Boolean = host(link) in HOST_TIKTOK_PENDEK

    fun jenis(link: String): Jenis? = when {
        idYoutube(link) != null -> Jenis.YOUTUBE
        idTiktok(link) != null || tiktokPendek(link) -> Jenis.TIKTOK
        else -> null
    }

    /** Valid bila HTTPS, tidak terlalu panjang, dan berupa tautan video YouTube atau TikTok. */
    fun valid(link: String): Boolean {
        val t = link.trim()
        return t.isNotEmpty() && t.length <= MAKS_PANJANG && jenis(t) != null
    }

    /** Alamat pemutar TikTok untuk satu video (diputar otomatis, mengirim kejadian lewat postMessage). */
    fun embedTiktok(id: String): String =
        "https://www.tiktok.com/player/v1/$id?autoplay=1&loop=0&music_info=0&description=0&rel=0&native_context_menu=0&closed_captions=0"

    const val PESAN_TIDAK_VALID =
        "Tautan video harus dari YouTube (youtube.com atau youtu.be) atau TikTok (tiktok.com), diawali https://. " +
            "Buka videonya, tekan Bagikan, lalu salin tautannya."
}
