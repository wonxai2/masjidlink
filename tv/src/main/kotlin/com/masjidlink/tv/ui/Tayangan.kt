package com.masjidlink.tv.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as PlayerItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.masjidlink.core.model.Announcement
import com.masjidlink.core.model.TipeMedia
import com.masjidlink.tv.MediaSiap
import com.masjidlink.tv.TvState
import coil3.compose.AsyncImage
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Lama slide pengumuman berisi video sebelum pindah ke slide berikutnya (video diulang selama itu). */
private const val DURASI_VIDEO_DETIK = 90

private sealed interface Slide {
    val kunci: String
    val detik: Int
    data class Teks(val a: Announcement, val gambar: MediaSiap?) : Slide {
        override val kunci = "a-${a.id}"
        override val detik = if (a.videoUrl != null) DURASI_VIDEO_DETIK else 12
    }
    data class Berkas(val m: MediaSiap) : Slide {
        override val kunci = "m-${m.item.id}"
        override val detik = m.item.durationSec.coerceIn(5, 600)
    }
}

@Composable
fun Tayangan(s: TvState, aksen: Color) {
    val slides: List<Slide> = s.pengumuman.map { a -> Slide.Teks(a, s.media.firstOrNull { it.item.id == a.mediaId }) } +
        s.media.filter { m -> s.pengumuman.none { it.mediaId == m.item.id } }.map { Slide.Berkas(it) }
    var indeks by remember { mutableIntStateOf(0) }
    val slide = if (slides.isEmpty()) null else slides[indeks % slides.size]

    LaunchedEffect(slide?.kunci, indeks) {
        if (slide != null) {
            delay(slide.detik * 1000L)
            indeks++
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (slide) {
            null -> Text("Selamat datang di ${s.data.masjid?.name.orEmpty()}", color = Color.White, fontSize = 32.sp)
            is Slide.Berkas -> key(slide.kunci) { Berkas(slide.m, Modifier.fillMaxSize()) }
            is Slide.Teks -> if (slide.a.videoUrl != null) {
                val video = slide.a.videoUrl.orEmpty()
                key(video) { VideoUrl(video, Modifier.fillMaxSize(), onSelesai = { indeks++ }) }
            } else Row(Modifier.fillMaxSize().padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                val url = slide.a.imageUrl
                if (slide.gambar != null) {
                    key(slide.gambar.item.id) { Berkas(slide.gambar, Modifier.weight(1f).fillMaxHeight().padding(end = 24.dp)) }
                } else if (url != null) {
                    key(url) { GambarUrl(url, Modifier.weight(1f).fillMaxHeight().padding(end = 24.dp)) }
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(slide.a.title, color = aksen, fontSize = 34.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Text(slide.a.body, color = Color.White, fontSize = 22.sp, lineHeight = 30.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
internal fun Berkas(m: MediaSiap, modifier: Modifier, skala: ContentScale = ContentScale.Fit) {
    if (m.item.type == TipeMedia.VIDEO) Video(m.file, modifier) else Gambar(m.file, modifier, skala)
}

@Composable
private fun Gambar(file: File, modifier: Modifier, skala: ContentScale) {
    AsyncImage(
        model = file,
        contentDescription = null,
        modifier = modifier,
        contentScale = skala,
    )
}

@Composable
private fun Video(file: File, modifier: Modifier) {
    val context = LocalContext.current
    val player = remember(file.path) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(PlayerItem.fromUri(Uri.fromFile(file)))
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    AndroidView(
        factory = { PlayerView(it).apply { useController = false } },
        update = { it.player = player },
        modifier = modifier,
    )
}

@Composable
fun KodeQr(isi: String, modifier: Modifier) {
    val bitmap = remember(isi) {
        val sisi = 400
        val m = QRCodeWriter().encode(isi, BarcodeFormat.QR_CODE, sisi, sisi)
        val piksel = IntArray(sisi * sisi) { i ->
            if (m[i % sisi, i / sisi]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
        Bitmap.createBitmap(piksel, sisi, sisi, Bitmap.Config.RGB_565).asImageBitmap()
    }
    Image(BitmapPainter(bitmap, filterQuality = FilterQuality.None), "Kode QR", modifier)
}
