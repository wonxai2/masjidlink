package com.masjidlink.tv

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masjidlink.core.data.AuthRepository
import com.masjidlink.core.data.MasjidRepository
import com.masjidlink.core.model.*
import com.masjidlink.core.prayer.AlurLayar
import com.masjidlink.core.prayer.FaseLayar
import com.masjidlink.core.prayer.JadwalHarian
import com.masjidlink.core.prayer.PrayerCalculator
import com.masjidlink.core.prayer.TanggalHijriah
import com.masjidlink.tv.data.PengaturanLokal
import com.masjidlink.tv.data.PengaturanLokalRepository
import com.masjidlink.core.transfer.LanReceiver
import com.masjidlink.core.transfer.LocalMedia
import com.masjidlink.core.transfer.Protocol
import com.masjidlink.tv.media.MediaServerService
import com.masjidlink.tv.media.PairingManager
import com.masjidlink.tv.update.TvUpdater
import com.masjidlink.tv.update.UpdateSiap
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class MediaSiap(val item: MediaItem, val file: File)

data class Data(
    val uid: String? = null,
    val masjid: Masjid? = null,
    val config: DisplayConfig = DisplayConfig(),
    val pengumuman: List<Announcement> = emptyList(),
    val media: List<MediaItem> = emptyList(),
    val hadist: List<Hadist> = emptyList(),
    val galat: String? = null,
)

data class TvState(
    val data: Data = Data(),
    val sekarang: Instant = Instant.now(),
    val jadwal: JadwalHarian? = null,
    val fase: FaseLayar? = null,
    val zona: ZonaWaktu = ZonaWaktu.WIB,
    val hijriah: TanggalHijriah? = null,
    val pengaturan: PengaturanLokal = PengaturanLokal(),
    val pengumuman: List<Announcement> = emptyList(),
    val media: List<MediaSiap> = emptyList(),
)

data class TerimaState(val alamat: String, val port: Int, val token: String, val pesan: String = "Menunggu kiriman...") {
    val tautan get() = "masjidlink://kirim?h=$alamat&p=$port&t=$token"
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TvViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val repo: MasjidRepository,
    private val pengaturanRepo: PengaturanLokalRepository,
    private val pairingManager: PairingManager,
    private val updater: TvUpdater,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private companion object {
        const val TENGGANG_YATIM_MS = 6L * 60 * 60 * 1000
        const val ULANG_AUDIO_IQOMAH = 5
    }

    private val dirMedia = pairingManager.direktoriMedia()
    private val calculator = PrayerCalculator()
    private val versiFile = MutableStateFlow(0)
    private val hashCache = ConcurrentHashMap<String, String>()

    private val detik = flow {
        while (true) {
            emit(Instant.now())
            delay(1000 - System.currentTimeMillis() % 1000)
        }
    }

    /** Berganti sekali sehari agar filter query ikut diperbarui. */
    private val awalHari = detik.map { LocalDate.now() }.distinctUntilChanged()
        .map { it.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant() }

    private val data: Flow<Data> = flow { emit(auth.masukAnonim()) }
        .flatMapLatest { uid ->
            repo.amatiMasjidPerangkat(uid).flatMapLatest { masjid ->
                if (masjid == null) flowOf(Data(uid = uid)) else isiMasjid(uid, masjid)
            }
        }
        .retryWhen { e, _ ->
            emit(Data(galat = e.message ?: "Gagal memuat data"))
            delay(15_000)
            true
        }
        // Satu langganan bersama untuk layar, pembersih media, dan penerima file otomatis.
        .shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    private fun isiMasjid(uid: String, masjid: Masjid): Flow<Data> = awalHari.flatMapLatest { sejak ->
        combine(
            repo.amatiConfig(masjid.id),
            repo.amatiPengumuman(masjid.id, sejak),
            repo.amatiMedia(masjid.id, sejak),
            repo.amatiHadist(masjid.id).catch { emit(emptyList()) },
            detakPerangkat(uid, masjid.id),
        ) { config, pengumuman, media, hadist, _ ->
            Data(uid, masjid, config, pengumuman, media, hadist.filter { it.aktif })
        }
    }

    /** Melaporkan keberadaan perangkat ke Firestore paling sering tiap 6 jam (21600 detik). */
    private fun detakPerangkat(uid: String, masjidId: String): Flow<Unit> = flow {
        while (true) {
            val versi = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
            val ruang = dirMedia.usableSpace
            repo.lapor(masjidId, Device(uid, Build.MODEL.take(80), null, ruang, versi)) {}
            emit(Unit)
            delay(6 * 60 * 60_000L) // 6 jam
        }
    }

    /** Denyut tiap menit agar berkas yang masa aktifnya habis segera dihapus, tanpa menunggu data berubah. */
    private val denyutMenit = flow {
        while (true) {
            emit(Unit)
            delay(60_000L)
        }
    }

    private val mediaLokal: Flow<Pair<Data, List<MediaSiap>>> =
        combine(data, versiFile, denyutMenit) { d, _, _ -> d }
            .mapLatest { d ->
                // Jangan hapus apa pun bila data belum termuat atau sedang galat (daftar media kosong palsu).
                d to withContext(Dispatchers.IO) { siapkan(d.media, bersih = d.masjid != null && d.galat == null) }
            }

    val pengaturan: StateFlow<PengaturanLokal> = pengaturanRepo.pengaturan
        .stateIn(viewModelScope, SharingStarted.Eagerly, PengaturanLokal())

    val state: StateFlow<TvState> = combine(mediaLokal, detik, pengaturan) { (d, media), now, p -> susun(d, media, now, p) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TvState())

    /** Non-null bila update APK sudah diunduh dan siap dipasang; dipakai UI untuk menampilkan info update. */
    val updateSiap: StateFlow<UpdateSiap?> = updater.siap

    /** Dipanggil saat info update diklik: memasang APK yang sudah diunduh. */
    fun pasangUpdate() = updater.pasangUpdate()

    fun setLokasiManual(aktif: Boolean) = viewModelScope.launch { pengaturanRepo.setLokasiManual(aktif) }
    fun setLokasi(lat: Double, lng: Double, zona: ZonaWaktu) = viewModelScope.launch { pengaturanRepo.setLokasi(lat, lng, zona) }
    fun setKoreksiMenit(w: WaktuSholat, menit: Int) = viewModelScope.launch { pengaturanRepo.setKoreksiMenit(w, menit) }
    fun setKoreksiHijriah(hari: Int) = viewModelScope.launch { pengaturanRepo.setKoreksiHijriah(hari) }
    fun resetPengaturan() = viewModelScope.launch { pengaturanRepo.reset() }

    private fun siapkan(items: List<MediaItem>, bersih: Boolean): List<MediaSiap> {
        if (bersih) bersihkan(items)
        return items.mapNotNull { item ->
            val f = runCatching { LocalMedia.file(dirMedia, item.id, item.fileName) }.getOrNull() ?: return@mapNotNull null
            if (!f.isFile || f.length() != item.sizeBytes) return@mapNotNull null
            val hash = hashCache.getOrPut("${f.path}:${f.lastModified()}") { Protocol.sha256(f) }
            MediaSiap(item, f).takeIf { hash == item.sha256 }
        }
    }

    /**
     * Menghapus berkas media dari penyimpanan TV:
     * - masa aktif sudah berakhir: dihapus langsung;
     * - metadatanya sudah tidak ada (misalnya pengumuman dihapus pengurus): dihapus setelah masa tenggang
     *   [TENGGANG_YATIM_MS], supaya berkas yang baru diterima tidak terhapus sebelum metadatanya sampai.
     */
    private fun bersihkan(items: List<MediaItem>) {
        val sekarang = Instant.now()
        val perId = items.associateBy { it.id }
        val batasYatim = System.currentTimeMillis() - TENGGANG_YATIM_MS
        dirMedia.listFiles()?.forEach { f ->
            val item = perId[f.name.substringBefore('.')]
            val hapus = if (item != null) !sekarang.isBefore(item.endAt) else f.lastModified() < batasYatim
            if (hapus) f.delete()
        }
    }

    private fun susun(d: Data, media: List<MediaSiap>, now: Instant, p: PengaturanLokal): TvState {
        val m = d.masjid ?: return TvState(data = d, sekarang = now, pengaturan = p)
        val zonaWaktu = if (p.pakaiLokasiManual) p.zona else ZonaWaktu.dari(m.timezone)
        val lat = if (p.pakaiLokasiManual) p.lat else m.lat
        val lng = if (p.pakaiLokasiManual) p.lng else m.lng
        val zona = zonaWaktu.zone
        val k = d.config.koreksiMenit
        val koreksi = MenitPerWaktu(
            subuh = k.subuh + p.koreksiMenit.subuh,
            dzuhur = k.dzuhur + p.koreksiMenit.dzuhur,
            ashar = k.ashar + p.koreksiMenit.ashar,
            maghrib = k.maghrib + p.koreksiMenit.maghrib,
            isya = k.isya + p.koreksiMenit.isya,
        )
        val hariIni = now.atZone(zona).toLocalDate()
        val jadwal = (-1L..1L).map { calculator.hitung(hariIni.plusDays(it), lat, lng, zona, koreksi) }
        val setelahMaghrib = !now.isBefore(jadwal[1][WaktuSholat.MAGHRIB].toInstant())
        return TvState(
            data = d,
            sekarang = now,
            jadwal = jadwal[1],
            zona = zonaWaktu,
            hijriah = TanggalHijriah.dari(hariIni, p.koreksiHijriah, setelahMaghrib),
            pengaturan = p,
            fase = AlurLayar.tentukan(
                now, jadwal, d.config.jedaIqomahMenit, d.config.durasiSholatMenit,
                menjelang = java.time.Duration.ofMinutes(d.config.menjelangAdzanMenit.toLong()),
            ),
            pengumuman = d.pengumuman.filter { it.aktifPada(now) },
            media = media.filter { it.item.aktifPada(now) },
        )
    }

    /** Memulai foreground service media server dan pengumuman pairing melalui NSD. */
    fun mulaiServerMedia() {
        val intent = Intent(context, MediaServerService::class.java)
        intent.action = "com.masjidlink.tv.media.MEDIA_SERVER"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
        pairingManager.mulaiPairing(portServerMedia(), dataUidSekarang())
    }

    private fun portServerMedia(): Int {
        // Port akan ditentukan oleh service; disimpan sederhana di sini.
        return 0
    }

    private fun dataUidSekarang(): String = "tv-" + context.packageName

    /** Teks JSON untuk QR pairing (token sekali pakai, berlaku 10 menit). Dipindai aplikasi pengurus. */
    fun buatQrPairing(uid: String): String = pairingManager.buatPayload(uid).keJson()

    /** Mematikan foreground service media server. */
    fun hentikanServerMedia() {
        val intent = Intent(context, MediaServerService::class.java)
        context.stopService(intent)
        pairingManager.hentikanPairing()
    }

    init {
        mulaiPenerimaOtomatis()
        mulaiPemantauIqomah()
    }

    private var jobAudioIqomah: Job? = null

    /** Memantau perpindahan fase; saat jeda iqomah berakhir (Iqomah -> Sholat), putar audio iqomah. */
    private fun mulaiPemantauIqomah() {
        viewModelScope.launch {
            var sebelumnya: FaseLayar? = null
            state.map { it.fase }.collect { fase ->
                val prev = sebelumnya
                sebelumnya = fase
                if (prev is FaseLayar.Iqomah && fase is FaseLayar.Sholat && fase.waktu == prev.waktu) {
                    mainkanAudioIqomah(ULANG_AUDIO_IQOMAH)
                }
            }
        }
    }

    /** Memutar res/raw/audio_1.wav sebanyak [ulang] kali berurutan. */
    private fun mainkanAudioIqomah(ulang: Int) {
        jobAudioIqomah?.cancel()
        jobAudioIqomah = viewModelScope.launch {
            repeat(ulang) {
                val selesai = CompletableDeferred<Unit>()
                val mp = MediaPlayer.create(context, R.raw.audio_1) ?: return@launch
                try {
                    mp.setOnCompletionListener { selesai.complete(Unit) }
                    mp.setOnErrorListener { _, _, _ -> selesai.complete(Unit); true }
                    mp.start()
                    selesai.await()
                } finally {
                    mp.release()
                }
            }
        }
    }

    /**
     * Penerima file yang selalu aktif selama TV terpasang ke masjid. Port dan token dibuat otomatis, lalu
     * alamatnya (IP lokal, port, token) diumumkan ke Firestore agar aplikasi pengurus bisa mengirim gambar
     * tanpa menekan tombol apa pun di TV. Berhenti dan alamatnya dicabut bila TV dilepas dari masjid.
     */
    private fun mulaiPenerimaOtomatis() {
        viewModelScope.launch {
            data.filter { it.galat == null }
                .map { it.uid to it.masjid?.id }
                .distinctUntilChanged()
                .collectLatest { (uid, masjidId) ->
                    if (uid == null || masjidId == null) return@collectLatest
                    try {
                        jalankanPenerima(uid, masjidId)
                    } finally {
                        repo.cabutPenerima(masjidId, uid) {}
                    }
                }
        }
    }

    private suspend fun jalankanPenerima(uid: String, masjidId: String) {
        while (currentCoroutineContext().isActive) {
            try {
                val server = withContext(Dispatchers.IO) { ServerSocket(0) }
                val token = Protocol.tokenBaru()
                coroutineScope {
                    val pengumuman = launch {
                        var hostTerakhir = ""
                        var waktuTerakhir = 0L
                        while (true) {
                            val host = alamatLokal()
                            val sekarang = System.currentTimeMillis()
                            val punyaIp = host.firstOrNull()?.isDigit() == true
                            if (punyaIp && (host != hostTerakhir || sekarang - waktuTerakhir >= 5 * 60_000L)) {
                                repo.umumkanPenerima(masjidId, uid, host, server.localPort, token) {}
                                hostTerakhir = host
                                waktuTerakhir = sekarang
                            }
                            delay(30_000L)
                        }
                    }
                    try {
                        // Selesai bila 5 kali token salah; lalu diulang dengan port dan token baru.
                        LanReceiver(dirMedia, token).layani(server) { _, reply ->
                            if (reply.ok) versiFile.update { it + 1 }
                        }
                    } finally {
                        pengumuman.cancel()
                    }
                }
            } catch (e: IOException) {
                // Gagal membuka port atau jaringan terputus; coba lagi sebentar lagi.
            }
            delay(2_000L)
        }
    }

    private val _terima = MutableStateFlow<TerimaState?>(null)
    val terima: StateFlow<TerimaState?> = _terima.asStateFlow()
    private var jobTerima: Job? = null

    fun mulaiTerima() {
        if (jobTerima?.isActive == true) return
        jobTerima = viewModelScope.launch {
            try {
                val server = withContext(Dispatchers.IO) {
                    try { ServerSocket(8765) } catch (e: IOException) { ServerSocket(0) }
                }
                val token = Protocol.tokenBaru()
                _terima.value = TerimaState(alamatLokal(), server.localPort, token)
                LanReceiver(dirMedia, token).layani(server) { offer, reply ->
                    _terima.update { it?.copy(pesan = listOfNotNull(offer?.fileName, reply.message).joinToString(": ")) }
                    if (reply.ok) versiFile.update { it + 1 }
                }
            } catch (e: IOException) {
                _terima.value = TerimaState("-", 0, "-", "Gagal membuka penerimaan: ${e.message}")
            }
        }
    }

    fun tutupTerima() {
        jobTerima?.cancel()
        jobTerima = null
        _terima.value = null
    }

    private suspend fun alamatLokal(): String = withContext(Dispatchers.IO) {
        NetworkInterface.getNetworkInterfaces().asSequence()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.asSequence() }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
            ?.hostAddress ?: "tidak ada Wi-Fi"
    }
}
