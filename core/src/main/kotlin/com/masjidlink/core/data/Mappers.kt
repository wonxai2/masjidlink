package com.masjidlink.core.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.masjidlink.core.model.*
import java.time.Instant

internal fun Instant.keTimestamp() = Timestamp(epochSecond, nano)
private fun Timestamp.keInstant(): Instant = Instant.ofEpochSecond(seconds, nanoseconds.toLong())

private fun DocumentSnapshot.teks(f: String) = get(f) as? String ?: ""
private fun DocumentSnapshot.angka(f: String, d: Long = 0) = (get(f) as? Number)?.toLong() ?: d
private fun DocumentSnapshot.desimal(f: String) = (get(f) as? Number)?.toDouble() ?: 0.0
private fun DocumentSnapshot.waktu(f: String) = getTimestamp(f)?.keInstant()
private fun DocumentSnapshot.daftar(f: String) = (get(f) as? List<*>)?.filterIsInstance<String>().orEmpty()

internal fun DocumentSnapshot.keMasjid() = Masjid(
    id = id, name = teks("name"), address = teks("address"), city = teks("city"),
    lat = desimal("lat"), lng = desimal("lng"), timezone = teks("timezone"),
    adminUids = daftar("adminUids"), deviceUids = daftar("deviceUids"),
)

internal fun Masjid.keMap(): Map<String, Any> = mapOf(
    "name" to name, "address" to address, "city" to city, "lat" to lat, "lng" to lng,
    "timezone" to timezone, "adminUids" to adminUids, "deviceUids" to deviceUids,
)

private fun MenitPerWaktu.keMap() = mapOf(
    "subuh" to subuh, "dzuhur" to dzuhur, "ashar" to ashar, "maghrib" to maghrib, "isya" to isya,
)

private fun DocumentSnapshot.menit(f: String, d: MenitPerWaktu): MenitPerWaktu {
    val m = get(f) as? Map<*, *> ?: return d
    fun n(k: String, x: Int) = (m[k] as? Number)?.toInt() ?: x
    return MenitPerWaktu(
        n("subuh", d.subuh), n("dzuhur", d.dzuhur), n("ashar", d.ashar),
        n("maghrib", d.maghrib), n("isya", d.isya),
    )
}

internal fun DocumentSnapshot.keConfig(): DisplayConfig {
    val d = DisplayConfig()
    if (!exists()) return d
    return DisplayConfig(
        koreksiMenit = menit("koreksiMenit", d.koreksiMenit),
        jedaIqomahMenit = menit("jedaIqomahMenit", d.jedaIqomahMenit),
        durasiSholatMenit = angka("durasiSholatMenit", d.durasiSholatMenit.toLong()).toInt(),
        menjelangAdzanMenit = angka("menjelangAdzanMenit", d.menjelangAdzanMenit.toLong()).toInt(),
        runningText = teks("runningText"),
        tema = teks("tema").ifBlank { d.tema },
        updatedAt = waktu("updatedAt"),
        pesanSholat = teks("pesanSholat").ifBlank { d.pesanSholat },
        latarMediaId = teks("latarMediaId"),
        template = teks("template").ifBlank { d.template },
        eventNama = teks("eventNama"),
        eventTanggal = teks("eventTanggal"),
    )
}

/** updatedAt diisi server oleh repository. */
internal fun DisplayConfig.keMap(): Map<String, Any> = mapOf(
    "koreksiMenit" to koreksiMenit.keMap(), "jedaIqomahMenit" to jedaIqomahMenit.keMap(),
    "durasiSholatMenit" to durasiSholatMenit, "runningText" to runningText, "tema" to tema,
    "menjelangAdzanMenit" to menjelangAdzanMenit, "pesanSholat" to pesanSholat,
    "latarMediaId" to latarMediaId,
    "template" to template, "eventNama" to eventNama, "eventTanggal" to eventTanggal,
)

internal fun DocumentSnapshot.keHadist() = Hadist(
    id = id, teks = teks("teks"), sumber = teks("sumber"),
    aktif = get("aktif") as? Boolean ?: true,
    urutan = angka("urutan").toInt(),
)

internal fun Hadist.keMap(): Map<String, Any> = mapOf(
    "teks" to teks, "sumber" to sumber, "aktif" to aktif, "urutan" to urutan,
)

internal fun DocumentSnapshot.keAnnouncement() = Announcement(
    id = id, title = teks("title"), body = teks("body"),
    startAt = waktu("startAt") ?: Instant.EPOCH, endAt = waktu("endAt") ?: Instant.EPOCH,
    priority = angka("priority").toInt(), mediaId = get("mediaId") as? String,
    imageUrl = (get("imageUrl") as? String)?.takeIf { it.isNotBlank() },
    videoUrl = (get("videoUrl") as? String)?.takeIf { it.isNotBlank() },
)

internal fun Announcement.keMap(): Map<String, Any> = buildMap {
    put("title", title); put("body", body); put("priority", priority)
    put("startAt", startAt.keTimestamp()); put("endAt", endAt.keTimestamp())
    mediaId?.let { put("mediaId", it) }
    imageUrl?.let { put("imageUrl", it) }
    videoUrl?.let { put("videoUrl", it) }
}

internal fun DocumentSnapshot.keMedia() = MediaItem(
    id = id, fileName = teks("fileName"),
    type = TipeMedia.entries.firstOrNull { it.name.equals(teks("type"), true) } ?: TipeMedia.IMAGE,
    sizeBytes = angka("sizeBytes"), sha256 = teks("sha256"),
    durationSec = angka("durationSec", 10).toInt(),
    startAt = waktu("startAt") ?: Instant.EPOCH, endAt = waktu("endAt") ?: Instant.EPOCH,
    order = angka("order").toInt(),
)

internal fun MediaItem.keMap(): Map<String, Any> = mapOf(
    "fileName" to fileName, "type" to type.name.lowercase(), "sizeBytes" to sizeBytes,
    "sha256" to sha256, "durationSec" to durationSec,
    "startAt" to startAt.keTimestamp(), "endAt" to endAt.keTimestamp(), "order" to order,
)

internal fun DocumentSnapshot.keDevice() = Device(
    uid = id, name = teks("name"), lastSeenAt = waktu("lastSeenAt"),
    freeBytes = angka("freeBytes"), appVersion = teks("appVersion"),
)

/** Hanya untuk dokumen dari collection group "devices"; masjidId = ID dokumen induk (masjids/{id}). */
internal fun DocumentSnapshot.kePerangkatMasjid() = PerangkatMasjid(
    masjidId = reference.parent.parent?.id.orEmpty(), device = keDevice(),
)

internal fun DocumentSnapshot.kePenerima() = Penerima(
    uid = id, host = teks("host"), port = angka("port").toInt(),
    token = teks("token"), updatedAt = waktu("updatedAt"),
)

internal fun DocumentSnapshot.kePengurus() = Pengurus(
    uid = id, email = teks("email"), nama = teks("nama"), joinedAt = waktu("joinedAt"),
)

internal fun DocumentSnapshot.keUndangan() = Undangan(
    masjidId = teks("masjidId"), masjidName = teks("masjidName"), email = teks("email"),
    invitedBy = teks("invitedBy"), createdAt = waktu("createdAt"),
)

internal fun DocumentSnapshot.keUpdateTv(): UpdateTv {
    if (!exists()) return UpdateTv()
    return UpdateTv(
        linkDrive = teks("linkDrive"), versionCode = angka("versionCode"),
        versionName = teks("versionName"), sha256 = teks("sha256"),
        catatan = teks("catatan"), updatedBy = teks("updatedBy"), updatedAt = waktu("updatedAt"),
    )
}

internal fun DocumentSnapshot.keUpdateAdmin(): UpdateAdmin {
    if (!exists()) return UpdateAdmin()
    return UpdateAdmin(
        linkDrive = teks("linkDrive"), versionCode = angka("versionCode"),
        versionName = teks("versionName"), sha256 = teks("sha256"),
        catatan = teks("catatan"), updatedBy = teks("updatedBy"), updatedAt = waktu("updatedAt"),
    )
}

internal fun DocumentSnapshot.keMessage() = Message(
    id = id, fromMasjidId = teks("fromMasjidId"), toMasjidId = teks("toMasjidId"),
    body = teks("body"), link = get("link") as? String, createdAt = waktu("createdAt"),
)
