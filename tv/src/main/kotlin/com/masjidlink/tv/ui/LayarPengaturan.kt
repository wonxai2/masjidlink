package com.masjidlink.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.masjidlink.core.model.WaktuSholat
import com.masjidlink.core.model.ZonaWaktu
import com.masjidlink.core.prayer.TanggalHijriah
import com.masjidlink.tv.TvViewModel
import com.masjidlink.tv.data.PengaturanLokal

private data class Kota(val nama: String, val lat: Double, val lng: Double, val zona: ZonaWaktu)

private val KOTA = listOf(
    Kota("Jakarta", -6.2, 106.8166, ZonaWaktu.WIB),
    Kota("Bandung", -6.9175, 107.6191, ZonaWaktu.WIB),
    Kota("Semarang", -6.9667, 110.4167, ZonaWaktu.WIB),
    Kota("Yogyakarta", -7.7956, 110.3695, ZonaWaktu.WIB),
    Kota("Surabaya", -7.2575, 112.7521, ZonaWaktu.WIB),
    Kota("Medan", 3.5952, 98.6722, ZonaWaktu.WIB),
    Kota("Palembang", -2.9761, 104.7754, ZonaWaktu.WIB),
    Kota("Pontianak", -0.0263, 109.3425, ZonaWaktu.WIB),
    Kota("Denpasar", -8.65, 115.2167, ZonaWaktu.WITA),
    Kota("Makassar", -5.1477, 119.4327, ZonaWaktu.WITA),
    Kota("Banjarmasin", -3.3194, 114.5908, ZonaWaktu.WITA),
    Kota("Manado", 1.4748, 124.8421, ZonaWaktu.WITA),
    Kota("Ambon", -3.6954, 128.1814, ZonaWaktu.WIT),
    Kota("Jayapura", -2.5337, 140.7181, ZonaWaktu.WIT),
)

/** Baris yang bisa difokuskan; kiri/kanan di D-pad mengubah nilai. */
@Composable
private fun BarisAtur(
    judul: String,
    nilai: String,
    onKurang: () -> Unit,
    onTambah: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var fokus by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (fokus) Color(0xFF145C45) else Color(0xFF0F3F31))
            .border(if (fokus) 3.dp else 0.dp, if (fokus) Color(0xFFE8C468) else Color.Transparent, RoundedCornerShape(12.dp))
            .onFocusChanged { fokus = it.isFocused }
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionLeft -> { onKurang(); true }
                    Key.DirectionRight, Key.DirectionCenter, Key.Enter -> { onTambah(); true }
                    else -> false
                }
            }
            .focusable()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(judul, color = Color.White, fontSize = 24.sp, modifier = Modifier.weight(1f))
        Text("\u25C0  $nilai  \u25B6", color = Color(0xFFE8C468), fontSize = 26.sp, fontWeight = FontWeight.Bold)
    }
}

private fun format(menit: Int) = if (menit > 0) "+$menit mnt" else "$menit mnt"

private fun format(d: Double) = "%.4f".format(java.util.Locale.US, d)

@Composable
fun LayarPengaturan(vm: TvViewModel, onTutup: () -> Unit) {
    BackHandler(onBack = onTutup)
    val p by vm.pengaturan.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().background(Color(0xFF0B3D2E)).padding(horizontal = 64.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Pengaturan", color = Color(0xFFE8C468), fontSize = 36.sp, fontWeight = FontWeight.Bold)
        Text(
            "Gunakan panah atas/bawah untuk memilih, kiri/kanan untuk mengubah. Tombol Kembali untuk keluar.",
            color = Color.White, fontSize = 18.sp,
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Lokasi", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            BarisAtur(
                "Sumber lokasi",
                if (p.pakaiLokasiManual) "Manual" else "Dari data masjid",
                onKurang = { vm.setLokasiManual(!p.pakaiLokasiManual) },
                onTambah = { vm.setLokasiManual(!p.pakaiLokasiManual) },
            )
            val idx = KOTA.indexOfFirst { it.lat == p.lat && it.lng == p.lng }
            fun pilihKota(i: Int) {
                val k = KOTA[(i % KOTA.size + KOTA.size) % KOTA.size]
                vm.setLokasi(k.lat, k.lng, k.zona)
            }
            BarisAtur("Kota", if (idx >= 0) KOTA[idx].nama else "Kustom", { pilihKota(idx - 1) }, { pilihKota(idx + 1) })
            BarisAtur(
                "Lintang", format(p.lat),
                { vm.setLokasi((p.lat - 0.01).coerceIn(-90.0, 90.0), p.lng, p.zona) },
                { vm.setLokasi((p.lat + 0.01).coerceIn(-90.0, 90.0), p.lng, p.zona) },
            )
            BarisAtur(
                "Bujur", format(p.lng),
                { vm.setLokasi(p.lat, (p.lng - 0.01).coerceIn(-180.0, 180.0), p.zona) },
                { vm.setLokasi(p.lat, (p.lng + 0.01).coerceIn(-180.0, 180.0), p.zona) },
            )
            fun pilihZona(arah: Int) {
                val z = ZonaWaktu.entries
                vm.setLokasi(p.lat, p.lng, z[((p.zona.ordinal + arah) % z.size + z.size) % z.size])
            }
            BarisAtur("Zona waktu", p.zona.label, { pilihZona(-1) }, { pilihZona(1) })

            Spacer(Modifier.height(8.dp))
            Text("Koreksi waktu sholat (ditambahkan ke koreksi dari pengurus)", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            WaktuSholat.entries.forEach { w ->
                val sekarang = p.koreksiMenit[w]
                BarisAtur(
                    w.label, format(sekarang),
                    { vm.setKoreksiMenit(w, sekarang - 1) },
                    { vm.setKoreksiMenit(w, sekarang + 1) },
                )
            }

            Spacer(Modifier.height(8.dp))
            Text("Tanggal Hijriah", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            BarisAtur(
                "Koreksi hari", "${if (p.koreksiHijriah > 0) "+" else ""}${p.koreksiHijriah} hari",
                { vm.setKoreksiHijriah(p.koreksiHijriah - 1) },
                { vm.setKoreksiHijriah(p.koreksiHijriah + 1) },
            )
            Text(
                "Rentang koreksi ${TanggalHijriah.KOREKSI_MIN}..${TanggalHijriah.KOREKSI_MAKS} hari; koreksi menit ${PengaturanLokal.KOREKSI_MENIT_MIN}..${PengaturanLokal.KOREKSI_MENIT_MAKS}.",
                color = Color(0xFFB0C4BC), fontSize = 16.sp,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(onClick = vm::resetPengaturan) { Text("Reset", fontSize = 18.sp) }
            Button(onClick = onTutup) { Text("Selesai", fontSize = 18.sp) }
        }
    }
}
