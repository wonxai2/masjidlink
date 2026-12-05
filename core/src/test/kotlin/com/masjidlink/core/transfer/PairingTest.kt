package com.masjidlink.core.transfer

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingTest {
    private val t0 = Instant.parse("2026-12-04T03:00:00Z")
    private val uid = "AbC123xyZ789uid"

    @Test
    fun payloadMemuatDeviceUidLayananDanTokenBerkedaluwarsa() {
        val store = PairingTokenStore(Pairing.MASA_BERLAKU)
        val p = store.terbitkan(t0, uid)
        assertEquals(uid, p.deviceUid)
        assertEquals("masjidlink-abc123xy", p.service)
        assertEquals(10, p.token.length)
        assertEquals(t0.plus(Pairing.MASA_BERLAKU).toEpochMilli(), p.expiresAt)
    }

    @Test
    fun tokenHanyaBisaDipakaiSekali() {
        val store = PairingTokenStore(Pairing.MASA_BERLAKU)
        val p = store.terbitkan(t0, uid)
        assertTrue(store.pakai(p.token, t0.plusSeconds(5)))
        assertFalse(store.pakai(p.token, t0.plusSeconds(6)))
    }

    @Test
    fun tokenSalahDitolakDanTidakMenghanguskanTokenAsli() {
        val store = PairingTokenStore(Pairing.MASA_BERLAKU)
        val p = store.terbitkan(t0, uid)
        assertFalse(store.pakai("SALAH-SALAH", t0.plusSeconds(1)))
        assertTrue(store.pakai(p.token, t0.plusSeconds(2)))
    }

    @Test
    fun tokenKedaluwarsaTepatDiBatas() {
        val store = PairingTokenStore(Duration.ofMinutes(10))
        val p = store.terbitkan(t0, uid)
        assertTrue(store.adaTokenAktif(t0.plusSeconds(10 * 60 - 1)))
        assertFalse(store.pakai(p.token, t0.plusSeconds(10 * 60)))
        assertFalse(store.adaTokenAktif(t0.plusSeconds(10 * 60)))
    }

    @Test
    fun tokenBaruMembatalkanTokenLama() {
        val store = PairingTokenStore(Pairing.MASA_BERLAKU)
        val lama = store.terbitkan(t0, uid)
        val baru = store.terbitkan(t0.plusSeconds(30), uid)
        assertNotEquals(lama.token, baru.token)
        assertFalse(store.pakai(lama.token, t0.plusSeconds(31)))
        assertTrue(store.pakai(baru.token, t0.plusSeconds(32)))
    }

    @Test
    fun batalkanMenghapusToken() {
        val store = PairingTokenStore(Pairing.MASA_BERLAKU)
        val p = store.terbitkan(t0, uid)
        store.batalkan()
        assertFalse(store.pakai(p.token, t0.plusSeconds(1)))
    }

    @Test
    fun tanpaTokenDiterbitkanSelaluDitolak() {
        assertFalse(PairingTokenStore(Pairing.MASA_BERLAKU).pakai("APAPUN", t0))
    }

    @Test
    fun jsonBolakBalik() {
        val p = PairingTokenStore(Pairing.MASA_BERLAKU).terbitkan(t0, uid)
        assertEquals(p, PairingPayload.dariJson(p.keJson()))
    }

    @Test
    fun jsonRusakAtauBukanMilikKitaMengembalikanNull() {
        assertNull(PairingPayload.dariJson("bukan json"))
        assertNull(PairingPayload.dariJson("{\"foo\":1}"))
        assertNull(PairingPayload.dariJson("{\"v\":2,\"deviceUid\":\"a\",\"service\":\"b\",\"token\":\"c\",\"expiresAt\":1}"))
        assertNull(PairingPayload.dariJson("{\"deviceUid\":\"\",\"service\":\"b\",\"token\":\"c\",\"expiresAt\":1}"))
    }

    @Test
    fun payloadTahuKedaluwarsa() {
        val p = PairingTokenStore(Pairing.MASA_BERLAKU).terbitkan(t0, uid)
        assertFalse(p.kedaluwarsa(t0.plusSeconds(599)))
        assertTrue(p.kedaluwarsa(t0.plusSeconds(600)))
        assertNotNull(PairingPayload.dariJson(p.keJson()))
    }

    @Test
    fun namaLayananAmanUntukUidPendek() {
        assertEquals("masjidlink-ab", Pairing.namaLayanan("A_b-"))
    }
}
