package com.masjidlink.admin.ui

import com.masjidlink.core.model.Device
import com.masjidlink.core.transfer.PairingPayload
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PesanGalatTest {
    @Test fun emailValid() {
        assertTrue(PesanGalat.emailValid("nama@gmail.com"))
        assertTrue(PesanGalat.emailValid("  nama@gmail.com  "))
    }

    @Test fun emailTidakValid() {
        listOf("", "nama", "nama@", "@gmail.com", "nama@gmail", "na ma@gmail.com").forEach {
            assertTrue(!PesanGalat.emailValid(it), "harus ditolak: '$it'")
        }
    }

    @Test fun periksaLogin() {
        assertEquals("Email belum diisi.", PesanGalat.periksaLogin("", "abcdef"))
        assertNotNull(PesanGalat.periksaLogin("salah", "abcdef"))
        assertEquals("Sandi belum diisi.", PesanGalat.periksaLogin("a@b.co", ""))
        assertEquals("Sandi minimal 6 karakter.", PesanGalat.periksaLogin("a@b.co", "12345"))
        assertNull(PesanGalat.periksaLogin("a@b.co", "123456"))
    }

    @Test fun resetSandiTidakButuhSandi() {
        assertNull(PesanGalat.periksaLogin("a@b.co", "", perluSandi = false))
        assertNotNull(PesanGalat.periksaLogin("", "", perluSandi = false))
    }

    @Test fun periksaProfil() {
        assertEquals("Nama masjid belum diisi.", PesanGalat.periksaProfil(" ", -6.9, 107.6))
        assertNotNull(PesanGalat.periksaProfil("Al-Ikhlas", null, 107.6))
        assertNotNull(PesanGalat.periksaProfil("Al-Ikhlas", -6.9, null))
        assertNotNull(PesanGalat.periksaProfil("Al-Ikhlas", 91.0, 107.6))
        assertNotNull(PesanGalat.periksaProfil("Al-Ikhlas", -6.9, 181.0))
        assertNull(PesanGalat.periksaProfil("Al-Ikhlas", -6.9175, 107.6191))
    }

    @Test fun galatTakDikenalMemakaiCadangan() {
        assertEquals("cadangan", PesanGalat.dari(RuntimeException("english error"), "cadangan"))
    }
}

class KoordinatParserTest {
    @Test fun titikDanKoma() {
        assertEquals(-6.9175, KoordinatParser.angka("-6.9175"))
        assertEquals(-6.9175, KoordinatParser.angka("-6,9175"))
        assertEquals(107.6191, KoordinatParser.angka(" 107,6191 "))
    }

    @Test fun bukanAngka() {
        assertNull(KoordinatParser.angka(""))
        assertNull(KoordinatParser.angka("abc"))
        assertNull(KoordinatParser.angka("NaN"))
        assertNull(KoordinatParser.angka("Infinity"))
    }
}

class PeriksaQrTest {
    private val sekarang = Instant.parse("2026-12-04T10:00:00Z")
    private fun payload(uid: String = "tv1", kedaluwarsa: Instant = sekarang.plusSeconds(300)) =
        PairingPayload(deviceUid = uid, service = "masjidlink-tv1", token = "tok", expiresAt = kedaluwarsa.toEpochMilli())

    @Test fun qrBukanMilikMasjidLink() {
        val salah = PairingViewModel.periksaQr(PairingPayload.dariJson("https://contoh.com"), emptyList(), sekarang)
        assertEquals("QR ini bukan dari TV MasjidLink. Pindai QR yang tampil di layar TV.", salah)
    }

    @Test fun qrKedaluwarsa() {
        val salah = PairingViewModel.periksaQr(payload(kedaluwarsa = sekarang.minusSeconds(1)), emptyList(), sekarang)
        assertNotNull(salah)
        assertTrue(salah.contains("kedaluwarsa"))
    }

    @Test fun tvSudahTerpasang() {
        val salah = PairingViewModel.periksaQr(payload("tv1"), listOf("tv1"), sekarang)
        assertEquals("TV ini sudah terpasang di masjid Anda.", salah)
    }

    @Test fun batasDuaPuluhPerangkat() {
        val penuh = (1..20).map { "tv-lain-$it" }
        assertNotNull(PairingViewModel.periksaQr(payload("baru"), penuh, sekarang))
    }

    @Test fun qrValid() {
        assertNull(PairingViewModel.periksaQr(payload(), listOf("tv-lain"), sekarang))
    }

    @Test fun jsonRusakDitolak() {
        assertNull(PairingPayload.dariJson("{bukan json"))
        assertNull(PairingPayload.dariJson(""))
    }

    @Test fun jsonBolakBalik() {
        val p = payload()
        assertEquals(p, PairingPayload.dariJson(p.keJson()))
    }
}

class StatusPerangkatTest {
    private val sekarang = Instant.parse("2026-12-04T10:00:00Z")

    @Test fun belumPernahTersambung() {
        assertEquals("Belum pernah tersambung", statusTerakhir(null, sekarang))
        assertEquals("Belum pernah tersambung", statusTerakhir(Device(uid = "x"), sekarang))
    }

    @Test fun rentangWaktu() {
        fun s(detikLalu: Long) = statusTerakhir(Device(uid = "x", lastSeenAt = sekarang.minusSeconds(detikLalu)), sekarang)
        assertEquals("Terakhir tersambung: baru saja", s(30))
        assertEquals("Terakhir tersambung: 5 menit lalu", s(5 * 60))
        assertEquals("Terakhir tersambung: 3 jam lalu", s(3 * 3600))
        assertEquals("Terakhir tersambung: 2 hari lalu", s(2 * 86400))
    }

    @Test fun waktuDiMasaDepanTidakNegatif() {
        val d = Device(uid = "x", lastSeenAt = sekarang.plusSeconds(120))
        assertEquals("Terakhir tersambung: baru saja", statusTerakhir(d, sekarang))
    }

    @Test fun formatUkuran() {
        assertEquals("512 KB", formatUkuran(512L * 1024))
        assertEquals("300 MB", formatUkuran(300L * 1024 * 1024))
        assertEquals("1.5 GB", formatUkuran((1.5 * (1L shl 30)).toLong()))
    }
}
