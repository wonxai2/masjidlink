package com.masjidlink.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.masjidlink.core.model.DisplayConfig
import com.masjidlink.core.model.WaktuSholat
import com.masjidlink.core.prayer.FaseLayar
import com.masjidlink.tv.R
import com.masjidlink.tv.TvState
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

// Semua ukuran di file ini mengikuti kanvas desain 1704 x 960.
private const val LEBAR_DESAIN = 1704f
private const val TINGGI_DESAIN = 960f

private data class Palet(val sisiGelap: Color, val sisi: Color, val kartu: Color, val kartuAktif: Color, val aksen: Color)

private fun palet(tema: String) =
    if (tema == DisplayConfig.TEMA_GELAP) {
        Palet(Color(0xFF0A0A0A), Color(0xFF242424), Color(0xFF303030), Color(0xFF000000), Color(0xFFFFE94A))
    } else {
        Palet(Color(0xFF123A68), Color(0xFF2263BA), Color(0xFF1C5196), Color(0xFF14355F), Color(0xFFFFE94A))
    }

private val formatJam = DateTimeFormatter.ofPattern("HH:mm")
private val formatJamDetik = DateTimeFormatter.ofPattern("HH:mm:ss")
private val formatTanggal = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.forLanguageTag("id-ID"))

/** Pola geser piksel untuk mencegah burn-in; berganti tiap 5 menit. */
private val GESERAN = listOf(0 to 0, 6 to 0, 6 to 6, 0 to 6, -6 to 6, -6 to 0, -6 to -6, 0 to -6, 6 to -6)

private enum class Ikon { SUBUH, SYURUQ, DZUHUR, ASHAR, MAGHRIB, ISYA }

private data class Baris(val label: String, val waktu: ZonedDateTime, val kunci: WaktuSholat?, val ikon: Ikon)

private fun hitungMundur(d: Duration): String {
    val s = (d.toMillis() + 999) / 1000
    return "%02d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60)
}

@Composable
private fun Huruf(
    teks: String,
    ukuran: Int,
    modifier: Modifier = Modifier,
    warna: Color = Color.White,
    tebal: FontWeight = FontWeight.Normal,
    rata: TextAlign = TextAlign.Start,
    baris: Int = 1,
) = Text(
    teks, modifier, color = warna, fontSize = ukuran.sp, lineHeight = (ukuran * 1.25f).sp,
    fontWeight = tebal, textAlign = rata, maxLines = baris, overflow = TextOverflow.Ellipsis,
)

@Composable
fun LayarUtama(s: TvState, onTerima: () -> Unit, onMulaiServer: () -> Unit, onPengaturan: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val skala = minOf(constraints.maxWidth / LEBAR_DESAIN, constraints.maxHeight / TINGGI_DESAIN)
        CompositionLocalProvider(LocalDensity provides Density(skala, 1f)) {
            IsiLayar(s, onTerima, onMulaiServer, onPengaturan)
        }
    }
}

@Composable
private fun IsiLayar(s: TvState, onTerima: () -> Unit, onMulaiServer: () -> Unit, onPengaturan: () -> Unit) {
    val masjid = s.data.masjid ?: return
    val p = palet(s.data.config.tema)
    val lokal = s.sekarang.atZone(s.zona.zone)
    val fase = s.fase
    val jumat = lokal.dayOfWeek == DayOfWeek.FRIDAY
    val (gx, gy) = GESERAN[((s.sekarang.epochSecond / 300) % GESERAN.size).toInt()]
    val geser = Modifier.offset(gx.dp, gy.dp)

    // Layar tenang selama sholat: gelap, redup, tanpa slideshow.
    if (fase is FaseLayar.Sholat) {
        val nama = if (fase.waktu == WaktuSholat.DZUHUR && jumat) "Jumat" else fase.waktu.label
        Column(
            Modifier.fillMaxSize().background(Color.Black).padding(96.dp).then(geser),
            verticalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Huruf("Sholat $nama sedang berlangsung", 72, warna = Color(0xFFB0B0B0), tebal = FontWeight.Bold, rata = TextAlign.Center, baris = 2)
            Huruf(
                s.data.config.pesanSholat.ifBlank { DisplayConfig.PESAN_SHOLAT_BAWAAN },
                50, warna = Color(0xFF8A8A8A), rata = TextAlign.Center, baris = 4,
            )
        }
        return
    }

    fun nama(x: WaktuSholat) = if (x == WaktuSholat.DZUHUR && jumat) "Jumat" else x.label

    val daftar = s.jadwal?.let { j ->
        listOf(
            Baris("Subuh", j[WaktuSholat.SUBUH], WaktuSholat.SUBUH, Ikon.SUBUH),
            Baris("Shuruq", j.terbit, null, Ikon.SYURUQ),
            Baris(if (jumat) "Jumat" else "Dzuhur", j[WaktuSholat.DZUHUR], WaktuSholat.DZUHUR, Ikon.DZUHUR),
            Baris("Ashar", j[WaktuSholat.ASHAR], WaktuSholat.ASHAR, Ikon.ASHAR),
            Baris("Maghrib", j[WaktuSholat.MAGHRIB], WaktuSholat.MAGHRIB, Ikon.MAGHRIB),
            Baris("Isya", j[WaktuSholat.ISYA], WaktuSholat.ISYA, Ikon.ISYA),
        )
    }.orEmpty()

    // Sorot waktu yang sedang berjalan; sebelum Subuh berarti masih waktu Isya.
    val aktif = when (fase) {
        is FaseLayar.Adzan -> daftar.indexOfFirst { it.kunci == fase.waktu }
        is FaseLayar.Iqomah -> daftar.indexOfFirst { it.kunci == fase.waktu }
        else -> daftar.indexOfLast { !it.waktu.toInstant().isAfter(s.sekarang) }.let { if (it < 0) daftar.lastIndex else it }
    }

    // Menu tersembunyi: muncul saat tombol remote ditekan, hilang sendiri setelah 10 detik.
    var menu by remember { mutableStateOf(false) }
    val fokusLayar = remember { FocusRequester() }
    val fokusMenu = remember { FocusRequester() }
    LaunchedEffect(menu) {
        if (menu) {
            fokusMenu.requestFocus()
            delay(10_000L)
            menu = false
        } else {
            fokusLayar.requestFocus()
        }
    }
    BackHandler(enabled = menu) { menu = false }
    val tombolBuka = listOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Menu, Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight)

    Box(
        Modifier.fillMaxSize()
            .focusRequester(fokusLayar)
            .onKeyEvent { e ->
                if (!menu && e.key in tombolBuka) {
                    if (e.type == KeyEventType.KeyUp) menu = true
                    true
                } else false
            }
            .focusable(),
    ) {
        // Sedikit diperbesar agar tepi tidak kosong saat digeser.
        Box(Modifier.fillMaxSize().then(geser).scale(1.015f)) {
            // Area foto / video
            Box(Modifier.fillMaxSize().padding(start = 443.dp, bottom = 241.dp).clipToBounds()) {
                LatarMedia(s, p)
                when (fase) {
                    is FaseLayar.Menjelang -> PanelFase(p, "Menjelang adzan ${nama(fase.berikutnya)}", hitungMundur(fase.sisa))
                    is FaseLayar.Adzan -> PanelFase(p, "Waktu ${nama(fase.waktu)} telah masuk", "Iqomah ${hitungMundur(fase.sisaIqomah)}")
                    is FaseLayar.Iqomah -> PanelFase(p, "Menuju iqomah ${nama(fase.waktu)}", hitungMundur(fase.sisa))
                    else -> KartuPengumuman(s, p, Modifier.align(Alignment.CenterEnd).padding(top = 156.dp, end = 27.dp))
                }
            }

            if (fase is FaseLayar.Normal) {
                Row(
                    Modifier.align(Alignment.TopEnd).padding(top = 51.dp).width(470.dp).height(66.dp)
                        .background(p.sisi, RoundedCornerShape(topStart = 33.dp, bottomStart = 33.dp))
                        .padding(end = 50.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Huruf(nama(fase.berikutnya), 36)
                    Huruf("-${hitungMundur(fase.sisa)}", 36, tebal = FontWeight.Bold)
                }
            }

            // Nama masjid
            Box(
                Modifier.align(Alignment.BottomStart).padding(start = 443.dp, bottom = 78.dp)
                    .fillMaxWidth().height(163.dp).background(Color(0xFFFEFEFC)).clipToBounds(),
            ) {
                PolaGeometris(Modifier.fillMaxSize())
                Column(
                    Modifier.fillMaxSize().padding(start = 32.dp, end = 27.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.End,
                ) {
                    Huruf(masjid.name.uppercase(), if (masjid.name.length > 30) 38 else 52, warna = Color(0xFF0E0E0E), tebal = FontWeight.Black)
                    Huruf(
                        listOf(masjid.address, masjid.city).filter { it.isNotBlank() }.joinToString(", "),
                        26, warna = Color(0xFF1A1A1A),
                    )
                }
            }

            // Running text
            Box(
                Modifier.align(Alignment.BottomStart).padding(start = 443.dp).fillMaxWidth().height(78.dp)
                    .background(Color(0xFF1E1E1E)).clipToBounds(),
                contentAlignment = Alignment.CenterStart,
            ) {
                val pesan = s.data.config.runningText.ifBlank { "Selamat datang di ${masjid.name}" }
                Text(
                    List(4) { pesan }.joinToString(" - "),
                    color = Color.White, fontSize = 31.sp, maxLines = 1, softWrap = false,
                    modifier = Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 0, repeatDelayMillis = 0, velocity = 60.dp),
                )
            }

            // Sisi kiri: jam, tanggal, jadwal
            BoxWithConstraints(
                Modifier.width(443.dp).fillMaxHeight()
                    .background(Brush.horizontalGradient(listOf(p.sisiGelap, p.sisi, p.sisi))),
            ) {
                Column(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Huruf(lokal.format(formatJamDetik), 82, tebal = FontWeight.Black)
                    Huruf(
                        listOfNotNull(lokal.format(formatTanggal), s.hijriah?.teks()).joinToString("  |  "),
                        if ((s.hijriah?.namaBulan?.length ?: 0) > 12) 17 else 19, tebal = FontWeight.Bold,
                    )
                }
                // Layar yang lebih tinggi dari 16:9 membagi sisa tinggi secara merata ke enam kartu.
                val jarak = ((maxHeight.value - 162f - 18f) / 6f).coerceAtLeast(131f)
                daftar.forEachIndexed { i, b -> KartuWaktu(b, i == aktif, p, (162f + i * jarak).dp, (jarak - 6f).dp) }
            }
        }

        if (menu) {
            Row(
                Modifier.align(Alignment.TopCenter).padding(top = 140.dp)
                    .background(Color(0xE6000000), RoundedCornerShape(24.dp)).padding(24.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Button(onClick = onPengaturan, modifier = Modifier.focusRequester(fokusMenu)) { Text("Pengaturan", fontSize = 28.sp) }
                Button(onClick = onTerima) { Text("Terima file", fontSize = 28.sp) }
                Button(onClick = onMulaiServer) { Text("Mulai Server Media", fontSize = 28.sp) }
            }
        }
    }
}

@Composable
private fun KartuWaktu(b: Baris, aktif: Boolean, p: Palet, atas: Dp, tinggi: Dp) {
    val warna = if (aktif) p.aksen else Color.White
    val bentuk = RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp)
    Row(
        Modifier.offset(y = atas).requiredWidthIn(min = 0.dp)
            .wrapContentWidth(Alignment.Start, unbounded = true)
            .width(if (aktif) 501.dp else 420.dp).height(tinggi)
            .shadow(8.dp, bentuk).background(if (aktif) p.kartuAktif else p.kartu, bentuk),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(42.dp))
        IkonWaktu(b.ikon, warna, Modifier.size(62.dp))
        Spacer(Modifier.width(39.dp))
        Column {
            Huruf(b.label, 30, warna = warna)
            Text(b.waktu.format(formatJam), color = warna, fontSize = 62.sp, lineHeight = 64.sp, fontWeight = FontWeight.Black, maxLines = 1)
        }
    }
}

@Composable
private fun IkonWaktu(ikon: Ikon, warna: Color, modifier: Modifier) = Canvas(modifier) {
    val u = size.width / 62f
    fun garis(x1: Float, y1: Float, x2: Float, y2: Float) =
        drawLine(warna, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), 3.5f * u, StrokeCap.Round)
    fun busur(cx: Float, cy: Float, r: Float, mulai: Float, sapu: Float) = drawArc(
        warna, mulai, sapu, false, Offset((cx - r) * u, (cy - r) * u), Size(2 * r * u, 2 * r * u),
        style = Stroke(3.5f * u, cap = StrokeCap.Round),
    )
    fun sinar(cx: Float, cy: Float, dari: Float, sampai: Float, sudut: List<Int>) = sudut.forEach {
        val a = Math.toRadians(it.toDouble())
        val c = cos(a).toFloat()
        val n = sin(a).toFloat()
        garis(cx + c * dari, cy + n * dari, cx + c * sampai, cy + n * sampai)
    }
    when (ikon) {
        Ikon.DZUHUR -> {
            busur(31f, 31f, 13f, 0f, 360f)
            sinar(31f, 31f, 21f, 29f, (0 until 360 step 45).toList())
        }
        Ikon.ASHAR -> {
            busur(37f, 27f, 11f, 135f, 290f)
            sinar(37f, 27f, 18f, 25f, listOf(225, 270, 315, 0, 45))
            garis(5f, 35f, 28f, 35f)
            garis(2f, 44f, 34f, 44f)
            garis(9f, 53f, 28f, 53f)
        }
        Ikon.ISYA -> {
            busur(31f, 31f, 24f, 0f, 360f)
            busur(29f, 31f, 13f, -75f, 150f)
        }
        else -> {
            busur(31f, 41f, 13f, 180f, 180f)
            sinar(31f, 41f, 20f, 27f, listOf(180, 225, 270, 315, 0))
            when (ikon) {
                Ikon.SUBUH -> garis(4f, 52f, 58f, 52f)
                Ikon.SYURUQ -> {
                    garis(4f, 52f, 22f, 52f)
                    garis(22f, 52f, 31f, 43f)
                    garis(31f, 43f, 40f, 52f)
                    garis(40f, 52f, 58f, 52f)
                }
                else -> {
                    garis(4f, 50f, 22f, 50f)
                    garis(22f, 50f, 31f, 58f)
                    garis(31f, 58f, 40f, 50f)
                    garis(40f, 50f, 58f, 50f)
                }
            }
        }
    }
}

/** Motif bintang delapan sebagai latar pita nama masjid. */
@Composable
private fun PolaGeometris(modifier: Modifier) = Canvas(modifier) {
    val sel = 150.dp.toPx()
    val sisi = sel * 0.62f
    val warna = Color(0x30C8A27A)
    val gaya = Stroke(2.dp.toPx())
    var y = 0f
    while (y <= size.height + sel) {
        var x = 0f
        while (x <= size.width + sel) {
            val pusat = Offset(x, y)
            listOf(0f, 45f).forEach { sudut ->
                rotate(sudut, pusat) { drawRect(warna, Offset(x - sisi / 2, y - sisi / 2), Size(sisi, sisi), style = gaya) }
            }
            listOf(0f, 45f, 90f, 135f).forEach { sudut ->
                rotate(sudut, pusat) { drawLine(warna, Offset(x + sisi * 0.7f, y), Offset(x + sel - sisi * 0.3f, y), gaya.width) }
            }
            x += sel
        }
        y += sel
    }
}

/** Foto/video memenuhi area utama. Gambar milik pengumuman yang sedang tampil didahulukan. */
@Composable
private fun LatarMedia(s: TvState, p: Palet) {
    val terikat = s.pengumuman.mapNotNull { it.mediaId }.toSet()
    val latarId = s.data.config.latarMediaId
    val bebas = s.media.filter { it.item.id !in terikat && it.item.id != latarId }
    val latar = if (latarId.isBlank()) null else s.media.firstOrNull { it.item.id == latarId }
    var indeks by remember { mutableIntStateOf(0) }
    val giliran = if (bebas.isEmpty()) null else bebas[indeks % bebas.size]
    LaunchedEffect(giliran?.item?.id, indeks) {
        if (giliran != null) {
            delay(giliran.item.durationSec.coerceIn(5, 600) * 1000L)
            indeks++
        }
    }
    val milikPengumuman = pengumumanTampil(s)?.mediaId?.let { id -> s.media.firstOrNull { it.item.id == id } }
    val tampil = milikPengumuman ?: giliran ?: latar
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(p.sisi, p.sisiGelap)))) {
        if (tampil != null) {
            key(tampil.item.id) { Berkas(tampil, Modifier.fillMaxSize(), ContentScale.Crop) }
        } else {
            // Gambar bawaan bila belum ada foto/video yang diunggah.
            Image(
                painter = painterResource(R.drawable.masjid_bg_tv),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/** Pengumuman bergiliran tiap 12 detik, dihitung dari jam agar kartu dan latar selalu sinkron. */
private fun pengumumanTampil(s: TvState) =
    if (s.pengumuman.isEmpty()) null else s.pengumuman[((s.sekarang.epochSecond / 12) % s.pengumuman.size).toInt()]

@Composable
private fun KartuPengumuman(s: TvState, p: Palet, modifier: Modifier) {
    val a = pengumumanTampil(s) ?: return
    val panjang = a.title.length + a.body.length
    val ukuran = when {
        panjang <= 220 -> 25
        panjang <= 380 -> 21
        else -> 18
    }
    Column(
        modifier.width(405.dp).heightIn(max = 400.dp)
            .background(p.kartu.copy(alpha = 0.88f), RoundedCornerShape(24.dp)).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.End,
    ) {
        if (a.title.isNotBlank()) Huruf(a.title, ukuran, warna = p.aksen, tebal = FontWeight.Bold, rata = TextAlign.End, baris = 2)
        if (a.body.isNotBlank()) Huruf(a.body, ukuran, tebal = FontWeight.Bold, rata = TextAlign.End, baris = 12)
    }
}

@Composable
private fun PanelFase(p: Palet, judul: String, isi: String) = Column(
    Modifier.fillMaxSize().background(p.kartuAktif.copy(alpha = 0.92f)).padding(48.dp),
    verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Huruf(judul, 58, tebal = FontWeight.Bold, rata = TextAlign.Center, baris = 2)
    Huruf(isi, 110, warna = p.aksen, tebal = FontWeight.Black, rata = TextAlign.Center)
}
