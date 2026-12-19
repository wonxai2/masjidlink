package com.masjidlink.core.data

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.masjidlink.core.model.*
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Akses Firestore. Setiap Flow melepas listener saat tidak lagi dikoleksi.
 * Operasi tulis tidak menunggu server agar tetap berfungsi saat offline;
 * penolakan server dilaporkan lewat [onError].
 */
@Singleton
class MasjidRepository @Inject constructor(private val db: FirebaseFirestore) {

    private fun masjid(id: String) = db.collection("masjids").document(id)

    companion object {
        const val BATAS_MASJID_MONITORING = 50
        const val BATAS_PERANGKAT_MONITORING = BATAS_MASJID_MONITORING * 20
    }

    private fun Query.amati(): Flow<List<DocumentSnapshot>> = callbackFlow {
        val reg = addSnapshotListener { snap, e ->
            if (e != null) close(e) else if (snap != null) trySend(snap.documents)
        }
        awaitClose { reg.remove() }
    }

    private fun DocumentReference.amati(): Flow<DocumentSnapshot> = callbackFlow {
        val reg = addSnapshotListener { snap, e ->
            if (e != null) close(e) else if (snap != null) trySend(snap)
        }
        awaitClose { reg.remove() }
    }

    fun amatiMasjid(id: String): Flow<Masjid?> =
        masjid(id).amati().map { if (it.exists()) it.keMasjid() else null }

    fun amatiMasjidPengurus(uid: String): Flow<List<Masjid>> =
        db.collection("masjids").whereArrayContains("adminUids", uid).limit(10)
            .amati().map { d -> d.map { it.keMasjid() } }

    /** Dipakai TV untuk menemukan masjid yang sudah mendaftarkannya. */
    fun amatiMasjidPerangkat(deviceUid: String): Flow<Masjid?> =
        db.collection("masjids").whereArrayContains("deviceUids", deviceUid).limit(1)
            .amati().map { d -> d.firstOrNull()?.keMasjid() }

    fun amatiConfig(id: String): Flow<DisplayConfig> =
        masjid(id).collection("config").document("display").amati().map { it.keConfig() }

    /** Hanya yang belum berakhir sejak [sejak]. */
    fun amatiPengumuman(id: String, sejak: Instant): Flow<List<Announcement>> =
        masjid(id).collection("announcements")
            .whereGreaterThan("endAt", sejak.keTimestamp()).orderBy("endAt").limit(20)
            .amati().map { d -> d.map { it.keAnnouncement() }.sortedByDescending { it.priority } }

    /** Semua hadist masjid, terurut menurut [Hadist.urutan]. */
    fun amatiHadist(id: String): Flow<List<Hadist>> =
        masjid(id).collection("hadiths").limit(100)
            .amati().map { d -> d.map { it.keHadist() }.sortedBy { it.urutan } }

    fun amatiMedia(id: String, sejak: Instant): Flow<List<MediaItem>> =
        masjid(id).collection("media")
            .whereGreaterThan("endAt", sejak.keTimestamp()).orderBy("endAt").limit(50)
            .amati().map { d -> d.map { it.keMedia() }.sortedBy { it.order } }

    fun amatiPerangkat(id: String): Flow<List<Device>> =
        masjid(id).collection("devices").limit(20).amati().map { d -> d.map { it.keDevice() } }

    /**
     * Khusus superadmin (monitoring): semua masjid urut nama, maksimal [BATAS_MASJID_MONITORING].
     * Belum ada paginasi: bila masjid lebih dari batas ini, sisanya tidak tampil. Untuk jumlah besar,
     * pakai kursor (startAfter) atau agregasi lewat Cloud Function. Penolakan rules (bukan superadmin)
     * muncul sebagai galat pada Flow.
     */
    fun amatiSemuaMasjid(): Flow<List<Masjid>> =
        db.collection("masjids").orderBy("name").limit(BATAS_MASJID_MONITORING.toLong())
            .amati().map { d -> d.map { it.keMasjid() } }

    /**
     * Khusus superadmin (monitoring): semua dokumen devices lintas masjid lewat collection group.
     * Tanpa orderBy/filter sehingga tidak butuh indeks; urutan mengikuti path dokumen.
     * Batas = [BATAS_MASJID_MONITORING] masjid x 20 TV (batas deviceUids di rules). Tiap dokumen dihitung sebagai satu read.
     */
    fun amatiSemuaPerangkat(): Flow<List<PerangkatMasjid>> =
        db.collectionGroup("devices").limit(BATAS_PERANGKAT_MONITORING.toLong())
            .amati().map { d -> d.map { it.kePerangkatMasjid() } }

    /** Alamat penerima file semua TV masjid; dipantau admin untuk kirim gambar tanpa pindai QR. */
    fun amatiPenerima(id: String): Flow<List<Penerima>> =
        masjid(id).collection("receivers").limit(20).amati().map { d -> d.map { it.kePenerima() } }

    /** Dipanggil TV untuk mengumumkan alamat penerima file di jaringan lokal. */
    fun umumkanPenerima(id: String, uid: String, host: String, port: Int, token: String, onError: (Exception) -> Unit) {
        masjid(id).collection("receivers").document(uid).set(
            mapOf(
                "host" to host, "port" to port, "token" to token,
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        ).addOnFailureListener(onError)
    }

    /** Dipanggil TV saat penerima berhenti agar admin tidak mencoba alamat yang sudah mati. */
    fun cabutPenerima(id: String, uid: String, onError: (Exception) -> Unit) {
        masjid(id).collection("receivers").document(uid).delete().addOnFailureListener(onError)
    }

    fun amatiPesan(masjidId: String): Flow<List<Message>> {
        fun arah(field: String) = db.collection("messages").whereEqualTo(field, masjidId)
            .orderBy("createdAt", Query.Direction.DESCENDING).limit(30)
            .amati().map { d -> d.map { it.keMessage() } }
        return combine(arah("fromMasjidId"), arah("toMasjidId")) { keluar, masuk ->
            (keluar + masuk).distinctBy { it.id }.sortedByDescending { it.createdAt ?: Instant.now() }
        }
    }

    suspend fun buatMasjid(data: Masjid, adminUid: String): String {
        val ref = db.collection("masjids").document()
        ref.set(data.copy(adminUids = listOf(adminUid), deviceUids = emptyList()).keMap()).await()
        return ref.id
    }

    fun simpanProfil(m: Masjid, onError: (Exception) -> Unit) {
        masjid(m.id).update(
            mapOf(
                "name" to m.name, "address" to m.address, "city" to m.city,
                "lat" to m.lat, "lng" to m.lng, "timezone" to m.timezone,
            ),
        ).addOnFailureListener(onError)
    }

    fun simpanConfig(id: String, c: DisplayConfig, onError: (Exception) -> Unit) {
        masjid(id).collection("config").document("display")
            .set(c.keMap() + ("updatedAt" to FieldValue.serverTimestamp()))
            .addOnFailureListener(onError)
    }

    /** Hanya mengubah gambar latar bawaan TV; pengaturan lain di dokumen config tidak tersentuh. */
    fun simpanLatarMedia(id: String, mediaId: String, onError: (Exception) -> Unit) {
        masjid(id).collection("config").document("display")
            .set(
                mapOf("latarMediaId" to mediaId, "updatedAt" to FieldValue.serverTimestamp()),
                SetOptions.merge(),
            )
            .addOnFailureListener(onError)
    }

    fun simpanPengumuman(id: String, a: Announcement, onError: (Exception) -> Unit) {
        val col = masjid(id).collection("announcements")
        val ref = if (a.id.isBlank()) col.document() else col.document(a.id)
        ref.set(a.keMap()).addOnFailureListener(onError)
    }

    fun hapusPengumuman(id: String, announcementId: String, onError: (Exception) -> Unit) {
        masjid(id).collection("announcements").document(announcementId).delete().addOnFailureListener(onError)
    }

    fun simpanHadist(id: String, h: Hadist, onError: (Exception) -> Unit) {
        val col = masjid(id).collection("hadiths")
        val ref = if (h.id.isBlank()) col.document() else col.document(h.id)
        ref.set(h.keMap()).addOnFailureListener(onError)
    }

    fun hapusHadist(id: String, hadistId: String, onError: (Exception) -> Unit) {
        masjid(id).collection("hadiths").document(hadistId).delete().addOnFailureListener(onError)
    }

    fun simpanMedia(id: String, m: MediaItem, onError: (Exception) -> Unit) {
        masjid(id).collection("media").document(m.id).set(m.keMap()).addOnFailureListener(onError)
    }

    fun hapusMedia(id: String, mediaId: String, onError: (Exception) -> Unit) {
        masjid(id).collection("media").document(mediaId).delete().addOnFailureListener(onError)
    }

    fun tambahPerangkat(id: String, deviceUid: String, onError: (Exception) -> Unit) {
        masjid(id).update("deviceUids", FieldValue.arrayUnion(deviceUid)).addOnFailureListener(onError)
    }

    fun hapusPerangkat(id: String, deviceUid: String, onError: (Exception) -> Unit) {
        masjid(id).update("deviceUids", FieldValue.arrayRemove(deviceUid)).addOnFailureListener(onError)
    }

    fun tambahAdmin(masjidId: String, uid: String, onError: (Exception) -> Unit) {
        masjid(masjidId).update("adminUids", FieldValue.arrayUnion(uid)).addOnFailureListener(onError)
    }

    fun hapusAdmin(masjidId: String, uid: String, onError: (Exception) -> Unit) {
        masjid(masjidId).update("adminUids", FieldValue.arrayRemove(uid)).addOnFailureListener(onError)
    }

    fun amatiPengurus(masjidId: String): Flow<List<Pengurus>> =
        masjid(masjidId).collection("pengurus").limit(10).amati().map { d -> d.map { it.kePengurus() } }

    /** Undangan yang menunggu untuk [email] (huruf kecil). */
    fun amatiUndanganUntuk(email: String): Flow<List<Undangan>> =
        db.collection("invites").whereEqualTo("email", email.trim().lowercase()).limit(10)
            .amati().map { d -> d.map { it.keUndangan() } }

    /** Undangan yang sedang menunggu untuk satu masjid (dilihat pengurus). */
    fun amatiUndanganMasjid(masjidId: String): Flow<List<Undangan>> =
        db.collection("invites").whereEqualTo("masjidId", masjidId).limit(20)
            .amati().map { d -> d.map { it.keUndangan() } }

    /** Mencatat email dan nama pengurus agar layar pengurus tidak menampilkan UID mentah. */
    suspend fun catatPengurus(masjidId: String, uid: String, email: String, nama: String) {
        masjid(masjidId).collection("pengurus").document(uid).set(
            mapOf(
                "email" to email.trim().lowercase(), "nama" to nama.trim(),
                "joinedAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    suspend fun undangPengurus(masjidId: String, masjidName: String, email: String, oleh: String) {
        val e = email.trim().lowercase()
        db.collection("invites").document("${masjidId}_$e").set(
            mapOf(
                "masjidId" to masjidId, "masjidName" to masjidName, "email" to e,
                "invitedBy" to oleh, "createdAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    suspend fun batalkanUndangan(undanganId: String) {
        db.collection("invites").document(undanganId).delete().await()
    }

    /** Bergabung sebagai pengurus: tambah UID, catat profil, lalu hapus undangan. */
    suspend fun terimaUndangan(u: Undangan, uid: String, email: String, nama: String) {
        masjid(u.masjidId).update("adminUids", FieldValue.arrayUnion(uid)).await()
        catatPengurus(u.masjidId, uid, email, nama)
        db.collection("invites").document(u.id).delete().await()
    }

    /** Mencabut pengurus; entri profil dan UID dihapus dalam satu batch (rules membaca kondisi sebelum tulis). */
    suspend fun cabutPengurus(masjidId: String, uid: String) {
        val batch = db.batch()
        batch.delete(masjid(masjidId).collection("pengurus").document(uid))
        batch.update(masjid(masjidId), "adminUids", FieldValue.arrayRemove(uid))
        batch.commit().await()
    }

    suspend fun daftarkanPerangkat(masjidId: String, deviceUid: String) {
        masjid(masjidId).update("deviceUids", FieldValue.arrayUnion(deviceUid)).await()
    }

    suspend fun cabutPerangkat(masjidId: String, deviceUid: String) {
        val batch = db.batch()
        batch.update(masjid(masjidId), "deviceUids", FieldValue.arrayRemove(deviceUid))
        batch.delete(masjid(masjidId).collection("devices").document(deviceUid))
        batch.delete(masjid(masjidId).collection("receivers").document(deviceUid))
        batch.commit().await()
    }

    fun lapor(id: String, d: Device, onError: (Exception) -> Unit) {
        masjid(id).collection("devices").document(d.uid).set(
            mapOf(
                "name" to d.name, "lastSeenAt" to FieldValue.serverTimestamp(),
                "freeBytes" to d.freeBytes, "appVersion" to d.appVersion,
            ),
        ).addOnFailureListener(onError)
    }

    /** Dokumen global update aplikasi TV; dibaca TV dan superadmin. */
    fun amatiUpdateTv(): Flow<UpdateTv> =
        db.collection("app_config").document("tv_update").amati().map { it.keUpdateTv() }

    /** Hanya superadmin yang diterima server (lihat firestore.rules); penolakan dilaporkan lewat [onError]. */
    fun simpanUpdateTv(u: UpdateTv, oleh: String, onError: (Exception) -> Unit) {
        db.collection("app_config").document("tv_update").set(
            mapOf(
                "linkDrive" to u.linkDrive.trim(), "versionCode" to u.versionCode,
                "versionName" to u.versionName.trim(), "sha256" to u.sha256.trim().lowercase(),
                "catatan" to u.catatan.trim(), "updatedBy" to oleh,
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        ).addOnFailureListener(onError)
    }

    /** Dokumen global update aplikasi admin; dibaca semua pengurus yang masuk dan superadmin. */
    fun amatiUpdateAdmin(): Flow<UpdateAdmin> =
        db.collection("app_config").document("admin_update").amati().map { it.keUpdateAdmin() }

    /** Hanya superadmin yang diterima server (lihat firestore.rules); penolakan dilaporkan lewat [onError]. */
    fun simpanUpdateAdmin(u: UpdateAdmin, oleh: String, onError: (Exception) -> Unit) {
        db.collection("app_config").document("admin_update").set(
            mapOf(
                "linkDrive" to u.linkDrive.trim(), "versionCode" to u.versionCode,
                "versionName" to u.versionName.trim(), "sha256" to u.sha256.trim().lowercase(),
                "catatan" to u.catatan.trim(), "updatedBy" to oleh,
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        ).addOnFailureListener(onError)
    }

    fun kirimPesan(m: Message, onError: (Exception) -> Unit) {
        val data = buildMap<String, Any> {
            put("fromMasjidId", m.fromMasjidId); put("toMasjidId", m.toMasjidId)
            put("participants", m.participants); put("body", m.body)
            put("createdAt", FieldValue.serverTimestamp())
            m.link?.let { put("link", it) }
        }
        db.collection("messages").add(data).addOnFailureListener(onError)
    }
}
