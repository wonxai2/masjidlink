package com.masjidlink.core.transfer

import java.io.File
import java.net.ServerSocket
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TransferTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun offer(f: File, sha: String = Protocol.sha256(f)) = FileOffer("m1", "poster.jpg", "image", f.length(), sha)

    private fun jalankan(token: String, sha: String? = null, cek: (Reply, File, File) -> Unit) = runBlocking {
        val sumber = tmp.newFile("asal.jpg").apply { writeBytes(ByteArray(200_000) { (it % 251).toByte() }) }
        val tujuan = tmp.newFolder("tv")
        val server = ServerSocket(0)
        val selesai = CompletableDeferred<Reply>()
        val job = launch { LanReceiver(tujuan, "RAHASIA123").layani(server) { _, r -> selesai.complete(r) } }
        val o = offer(sumber, sha ?: Protocol.sha256(sumber))
        val balasan = LanSender.kirim("127.0.0.1", server.localPort, token, sumber, o)
        if (balasan.ok) selesai.await()
        job.cancelAndJoin()
        assertTrue(server.isClosed)
        cek(balasan, sumber, File(tujuan, "m1.jpg"))
    }

    @Test
    fun kirimBerhasil() = jalankan("RAHASIA123") { r, asal, hasil ->
        assertTrue(r.message, r.ok)
        assertArrayEquals(asal.readBytes(), hasil.readBytes())
    }

    @Test
    fun tokenSalahDitolak() = jalankan("SALAH") { r, _, hasil ->
        assertFalse(r.ok)
        assertFalse(hasil.exists())
    }

    @Test
    fun hashSalahDitolak() = jalankan("RAHASIA123", sha = "0".repeat(64)) { r, _, hasil ->
        assertFalse(r.ok)
        assertFalse(hasil.exists())
    }

    @Test
    fun validasiPenawaran() {
        val sah = FileOffer("abc", "a.mp4", "video", 10, "a".repeat(64))
        assertNull(sah.masalah())
        assertNotNull(sah.copy(mediaId = "../x").masalah())
        assertNotNull(sah.copy(sizeBytes = Protocol.MAX_FILE_BYTES + 1).masalah())
        assertNotNull(sah.copy(type = "apk").masalah())
    }
}
